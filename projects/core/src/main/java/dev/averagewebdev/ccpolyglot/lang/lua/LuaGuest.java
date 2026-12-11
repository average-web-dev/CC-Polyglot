// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.host.Guest;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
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
import org.squiddev.cobalt.lib.CoreLibraries;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;

/**
 * The Lua binding of a process: its Cobalt {@link LuaState} (Lua 5.2 without {@code io}, {@code os}, {@code debug} or
 * host access), the runtime's environment ({@code runtime.lua}) and the natives ({@link LuaBridge}). The thread, loop,
 * parking, permit, signals and timers are the host's ({@link HostProcess}), as for JavaScript.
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
            CoreLibraries.standardGlobals(state);
            var host = new LuaTable();
            host.rawset("write", LibFunction.create((s, fd, text) -> {
                process.write(fd.checkInteger(), text.checkLuaString().toString());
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
            host.rawset("pid", ValueFactory.valueOf(process.pid));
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
        for (var i = 0; i < arguments.length; i++) arguments[i] = ValueFactory.valueOf(args.get(i + 2));
        var arg = new LuaTable(arguments.length, 1);
        arg.rawset(0, ValueFactory.valueOf(program));
        for (var i = 0; i < arguments.length; i++) arg.rawset(i + 1, arguments[i]);
        state.globals().rawset("arg", arg);

        var result = enter(() -> {
            var main = load(read(program), "@" + program, state.globals());
            return LuaThread.runMain(state, main, ValueFactory.varargsOf(arguments));
        });
        // A script that returns a number exits with it, as `craftos -s` will.
        var code = result.first();
        if (code.isNumber() && code.toInteger() != 0) {
            try {
                exit(code.toInteger());
            } catch (HostProcess.Ended e) {
                throw new Cancelled();
            }
        }
    }

    @Override
    public void dispatchEvent(String name, ListValue arguments) {
        // Events reach Lua with the CraftOS event loop (20.4); the runtime listens to none before that.
    }

    @Override
    public void runTimer(int id) {
    }

    @Override
    public void runImmediate(int id) {
    }

    @Override
    public void signal(Signal signal) {
        // Caught signals come with the CraftOS event loop (Ctrl+C → terminate, 20.6); until then none is caught.
    }

    @Override
    public void settle(HostMachine.Operation operation) {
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

    @FunctionalInterface
    private interface LuaCall {
        Varargs run() throws LuaError, CompileException;
    }

    /** Run Lua code: its failures as the {@link RuntimeException}s {@link #classify} knows. */
    private Varargs enter(LuaCall call) {
        if (closed) throw new Cancelled();
        stopping = null;
        inLua = true;
        try {
            return call.run();
        } catch (LuaError e) {
            throw new Failed(e.getMessage());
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
