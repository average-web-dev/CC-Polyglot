// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.host.Guest;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.machine.ResourceLimits;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaTable;
import org.squiddev.cobalt.LuaThread;
import org.squiddev.cobalt.LuaValue;
import org.squiddev.cobalt.ValueFactory;
import org.squiddev.cobalt.Varargs;
import org.squiddev.cobalt.compiler.CompileException;
import org.squiddev.cobalt.compiler.LoadState;
import org.squiddev.cobalt.function.LibFunction;
import org.squiddev.cobalt.function.LuaFunction;
import org.squiddev.cobalt.interrupt.InterruptAction;
import org.squiddev.cobalt.lib.Bit32Lib;
import org.squiddev.cobalt.lib.CoreLibraries;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;

/**
 * The Lua binding of a process: its Cobalt {@link LuaState} (Lua 5.2 with CC's libraries: Cobalt's {@code debug},
 * which reaches nothing outside the state, and {@code bit32}; no {@code io}, {@code os} or host access), the runtime's
 * environment ({@code runtime.lua}) and the natives ({@link LuaBridge}). The thread, loop,
 * parking, permit, signals and timers are the host's ({@link HostProcess}), as for JavaScript.
 * <p>
 * The script runs as a coroutine (the core of 20.4): when it yields ({@code os.pullEvent}, a blocking native call),
 * the task ends and the process waits, kept alive by a handle, listening to what it waits for. Native events, timers,
 * caught signals and settled operations are queued and resume it when it waits for them.
 * <p>
 * Stopping Lua code: {@link #interrupt} and {@link #close} set Cobalt's interrupt flag; its handler, run by the
 * interpreter at its next check, throws {@link Stop}, an {@link Error} that {@code pcall} does not catch, so a script
 * cannot hold on to it. The guest's entry points turn it (and the host's {@link HostProcess.Ended}) back into the
 * failures {@link #classify} reports.
 */
final class LuaGuest implements Guest {
    private static final Logger LOG = LoggerFactory.getLogger(LuaGuest.class);
    private static final String RUNTIME_RESOURCE = "/dev/averagewebdev/ccpolyglot/lang/lua/runtime.lua";
    private static volatile byte @Nullable [] runtimeSource;

    private final HostProcess process;
    private final LuaRuntime runtime;
    private @Nullable LuaState state;
    private @Nullable LuaBridge bridge;
    /** Running Lua code (or a native call from it): what {@link #interrupt} waits for. */
    private volatile boolean inLua;
    /** Why Lua code must stop at its next check, or {@code null}. */
    private volatile @Nullable StopReason stopping;
    private volatile boolean closed;
    /** The script's coroutine, once it started. */
    private @Nullable LuaThread main;
    /** Running the script's coroutine: events wait in {@link #queue}. */
    private boolean running;
    /** The event the suspended script waits for, or {@code null} for any. */
    private @Nullable String filter;
    /** The keep-alive handle while the script waits, or 0. */
    private int handle;
    private final ArrayDeque<Varargs> queue = new ArrayDeque<>();
    private final long started = System.nanoTime();

    private enum StopReason { INTERRUPT, CANCEL }

    LuaGuest(HostProcess process, LuaRuntime runtime) {
        this.process = process;
        this.runtime = runtime;
    }

    // ── Guest ────────────────────────────────────────────────────────────────

    @Override
    public void create() {
        var state = this.state = LuaState.builder()
            .interruptHandler(this::interrupted)
            .errorReporter((error, message) -> LOG.error("Lua process {}: {}", process.pid, message.get(), error))
            .build();
        var bridge = this.bridge = new LuaBridge(process);
        try {
            // CC's libraries: debug (CraftOS's error reports, traceback) and bit32 are not among Cobalt's standard ones.
            CoreLibraries.debugGlobals(state);
            Bit32Lib.add(state);
            var host = new LuaTable();
            host.rawset("write", LibFunction.create((s, fd, text) -> {
                write(fd.checkInteger(), LuaValues.text(text.checkLuaString()));
                return Constants.NIL;
            }));
            host.rawset("exit", LibFunction.create((s, code) -> {
                exit(code.optInteger(0));
                return Constants.NIL;
            }));
            host.rawset("native", LibFunction.create((s, name) -> {
                var module = bridge.module(name.checkString());
                return module == null ? Constants.NIL : module;
            }));
            host.rawset("natives", LibFunction.create(s -> {
                var names = new ArrayList<>(process.machine.apiNames());
                java.util.Collections.sort(names);
                var list = new LuaTable(names.size(), 0);
                for (var i = 0; i < names.size(); i++) list.rawset(i + 1, LuaValues.utf8(names.get(i)));
                return list;
            }));
            host.rawset("pid", ValueFactory.valueOf(process.pid));
            host.rawset("startTimer", LibFunction.create((s, ticks) -> ValueFactory.valueOf(process.timerStart(ticks.checkLong(), false, true, 0))));
            host.rawset("cancelTimer", LibFunction.create((s, id) -> {
                process.timerCancel(id.checkInteger());
                return Constants.NIL;
            }));
            // An event for this process only (os.queueEvent): queued after what is already waiting, as in CC.
            host.rawset("queue", LibFunction.createV((s, args) -> {
                var event = new LuaValue[args.count()];
                for (var i = 0; i < event.length; i++) event[i] = args.arg(i + 1);
                queue.add(ValueFactory.varargsOf(event));
                return Constants.NONE;
            }));
            host.rawset("maxString", ValueFactory.valueOf(ResourceLimits.fromConfig().maxStringLength()));
            host.rawset("epoch", LibFunction.create(s -> ValueFactory.valueOf((double) System.currentTimeMillis())));
            host.rawset("clock", LibFunction.create(s -> ValueFactory.valueOf((System.nanoTime() - started) / 1e9)));
            host.rawset("date", LibFunction.create((s, format, time) -> LuaDates.date(LuaValues.text(format),
                time.isNil() ? System.currentTimeMillis() / 1000 : time.checkLong())));
            host.rawset("timeOf", LibFunction.createV((s, args) -> ValueFactory.valueOf(LuaDates.time(args))));
            enter(() -> LuaThread.runMain(state, load(runtimeSource(), "=runtime.lua", state.globals()), host));
        } catch (LuaError e) {
            throw new IllegalStateException("The Lua runtime failed to start: " + e.getMessage(), e);
        }
    }

    @Override
    public void runMain(@Nullable String program) {
        if (program == null) throw new IllegalStateException("Lua cannot run the machine's bios (19.6)");
        var state = Objects.requireNonNull(this.state);
        var args = process.argv();
        // A job's argv is [shell, program, ...args]; the script gets the rest, as Lua's `...` and `arg` (arg[0]: itself).
        var arguments = new LuaValue[Math.max(0, args.size() - 2)];
        for (var i = 0; i < arguments.length; i++) arguments[i] = LuaValues.utf8(args.get(i + 2));
        var arg = new LuaTable(arguments.length, 1);
        arg.rawset(0, LuaValues.utf8(program));
        for (var i = 0; i < arguments.length; i++) arg.rawset(i + 1, arguments[i]);
        state.globals().rawset("arg", arg);

        var main = this.main = new LuaThread(state, enter(() -> load(read(program), "@" + program, state.globals())));
        // As in CraftOS, every native event reaches the script, queued while it runs (design question Q3 of Phase 20).
        process.listenAll(true);
        resume(main, ValueFactory.varargsOf(arguments));
        pump();
    }

    @Override
    public void dispatchEvent(String name, ListValue arguments) {
        var values = new LuaValue[arguments.size() + 1];
        values[0] = LuaValues.utf8(name);
        try {
            for (var i = 0; i < arguments.size(); i++) values[i + 1] = requireBridge().values().toLua(arguments.get(i));
        } catch (LuaError e) {
            LOG.warn("Lua process {} dropped the event {}: {}", process.pid, name, e.getMessage());
            return;
        }
        deliver(ValueFactory.varargsOf(values));
    }

    @Override
    public void runTimer(int id) {
        deliver(ValueFactory.varargsOf(ValueFactory.valueOf("timer"), ValueFactory.valueOf(id)));
    }

    @Override
    public void runImmediate(int id) {
    }

    @Override
    public void signal(Signal signal) {
        deliver(ValueFactory.varargsOf(ValueFactory.valueOf("signal"), ValueFactory.valueOf(signal.name())));
    }

    @Override
    public void settle(HostMachine.Operation operation) {
        try {
            deliver(requireBridge().settled(operation.id(), operation.error(), operation.values(), "native call"));
        } catch (LuaError e) {
            deliver(ValueFactory.varargsOf(ValueFactory.valueOf(LuaBridge.SETTLE_EVENT), ValueFactory.valueOf(operation.id()),
                Constants.FALSE, e.getValue()));
        }
    }

    @Override
    public int runExitListeners(int code) {
        return code;
    }

    @Override
    public Failure classify(RuntimeException e) {
        return switch (e) {
            case Failed failed -> new Failure(FailureKind.GUEST, failed.getMessage());
            case Cancelled ignored -> new Failure(FailureKind.CANCELLED, null);
            case Interrupted ignored -> new Failure(FailureKind.INTERRUPTED, null);
            case Exhausted ignored -> new Failure(FailureKind.EXHAUSTED, null);
            default -> {
                LOG.error("Unexpected exception in Lua process {}", process.pid, e);
                yield new Failure(FailureKind.INTERNAL, null);
            }
        };
    }

    @Override
    public void interrupt(Duration wait) throws TimeoutException {
        stop(StopReason.INTERRUPT);
        var deadline = System.nanoTime() + wait.toNanos();
        while (inLua) {
            if (System.nanoTime() - deadline >= 0) throw new TimeoutException();
            LockSupport.parkNanos(Duration.ofMillis(1).toNanos());
        }
    }

    @Override
    public void cancelFromInside() {
        closed = true;
    }

    @Override
    public void close() {
        closed = true;
        if (inLua) stop(StopReason.CANCEL);
    }

    private void stop(StopReason reason) {
        var state = this.state;
        if (state == null) return;
        if (stopping != StopReason.CANCEL) stopping = reason;
        state.interrupt();
    }

    /** Cobalt's interrupt handler, on the process's thread at the interpreter's next check. */
    private InterruptAction interrupted() {
        if (stopping != null) throw new Stop();
        return InterruptAction.CONTINUE;
    }

    // ── Running Lua ─────────────────────────────────────────────────────────────────

    /** Queue an event for the script and run it if it waits for it. */
    private void deliver(Varargs event) {
        if (main == null || main.getStatus() == LuaThread.Status.DEAD) return;
        queue.add(event);
        pump();
    }

    /** Resume the waiting script with the queued events it waits for; the others are dropped, as in CraftOS. */
    private void pump() {
        var main = this.main;
        while (main != null && !running && main.getStatus() == LuaThread.Status.SUSPENDED && !queue.isEmpty()) {
            var event = queue.poll();
            if (filter != null && !filter.equals(LuaValues.text(event.first()))) continue;
            resume(main, event);
        }
    }

    /** Run the script until it yields (then wait for what it asks for) or ends (then the process ends with it). */
    private void resume(LuaThread main, Varargs arguments) {
        Varargs result;
        running = true;
        try {
            result = enter(() -> LuaThread.run(main, arguments));
        } finally {
            running = false;
        }
        if (main.getStatus() == LuaThread.Status.DEAD) {
            finished(result.first());
        } else {
            waitFor(result.first().isString() ? LuaValues.text(result.first()) : null);
        }
    }

    private void waitFor(@Nullable String event) {
        filter = event;
        if (handle == 0) handle = process.openHandle();
    }

    /** The script ended: a number it returned is the exit code ({@code craftos -s} passes it on). */
    private void finished(LuaValue returned) {
        process.listenAll(false);
        queue.clear();
        if (handle != 0) process.closeHandle(handle);
        handle = 0;
        var code = returned.isNumber() ? returned.toInteger() : 0;
        try {
            exit(code);
        } catch (HostProcess.Ended e) {
            throw new Cancelled();
        }
    }

    @FunctionalInterface
    private interface LuaCall<T> {
        T run() throws LuaError, CompileException;
    }

    /** Run Lua code: its failures as the {@link RuntimeException}s {@link #classify} knows. */
    private <T> T enter(LuaCall<T> call) {
        if (closed) throw new Cancelled();
        stopping = null;
        inLua = true;
        try {
            return call.run();
        } catch (LuaError e) {
            throw new Failed(LuaBridge.errorText(e.getValue(), e.getMessage()));
        } catch (CompileException e) {
            throw new Failed(e.getMessage());
        } catch (Stop e) {
            throw stopping == StopReason.CANCEL || closed ? new Cancelled() : new Interrupted();
        } catch (HostProcess.Ended e) {
            throw new Cancelled();
        } catch (StackOverflowError | OutOfMemoryError e) {
            throw new Exhausted();
        } finally {
            inLua = false;
        }
    }

    /**
     * Write to stdout (1) or stderr (2). A pipe nobody reads any more ends the process with SIGPIPE; a full one drops
     * the text, as the host does (back-pressure comes with the CraftOS streams).
     */
    private void write(int fd, String text) {
        var kernel = process.machine.kernel();
        var info = kernel.lookup(process.pid);
        var stream = info == null ? null : kernel.stream(process.pid, fd == 2 ? info.stderr() : info.stdout());
        if (fd != 2 && stream instanceof PipeHandle pipe && pipe.isEnded()) {
            process.kill(process.pid, Signal.SIGPIPE);
            return;
        }
        process.write(fd, text);
    }

    /** End the process with {@code code}, from inside Lua code (a native call, or the end of the script). */
    private void exit(int code) {
        process.exiting();
        process.exitNow(code);
    }

    private LuaFunction load(byte[] source, String name, LuaTable env) throws LuaError, CompileException {
        return LoadState.load(Objects.requireNonNull(state), new ByteArrayInputStream(source), name, env);
    }

    private byte[] read(String program) {
        var fileSystem = process.machine.fileSystem();
        if (fileSystem == null) throw new Failed("lua: cannot open " + program);
        try (var file = fileSystem.openForRead(FileSystem.sanitizePath(program, false))) {
            return Channels.newInputStream(file.get()).readAllBytes();
        } catch (FileSystemException | IOException e) {
            throw new Failed("lua: cannot open " + program);
        }
    }

    private static byte[] runtimeSource() {
        var source = runtimeSource;
        if (source != null) return source;
        try (var stream = LuaGuest.class.getResourceAsStream(RUNTIME_RESOURCE)) {
            return runtimeSource = Objects.requireNonNull(stream, "Missing resource " + RUNTIME_RESOURCE).readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    LuaRuntime runtime() {
        return runtime;
    }

    private LuaBridge requireBridge() {
        return Objects.requireNonNull(bridge);
    }

    // ── Failures ────────────────────────────────────────────────────────────────────

    /** Thrown by the interrupt handler: passes {@code pcall} (an {@link Error}, not a {@link LuaError}). */
    private static final class Stop extends Error {
        private static final long serialVersionUID = 1L;

        Stop() {
            super(null, null, false, false);
        }
    }

    private static final class Failed extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Failed(@Nullable String message) {
            super(Objects.requireNonNullElse(message, "error"), null, false, false);
        }
    }

    private static final class Cancelled extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Cancelled() {
            super(null, null, false, false);
        }
    }

    private static final class Interrupted extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Interrupted() {
            super(null, null, false, false);
        }
    }

    private static final class Exhausted extends RuntimeException {
        private static final long serialVersionUID = 1L;

        Exhausted() {
            super(null, null, false, false);
        }
    }
}
