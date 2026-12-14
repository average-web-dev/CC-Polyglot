// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.api.scripting.Events;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.host.Guest;
import dev.averagewebdev.ccpolyglot.core.host.HostMachine;
import dev.averagewebdev.ccpolyglot.core.host.HostProcess;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.machine.ResourceLimits;
import dev.averagewebdev.ccpolyglot.core.methods.IndexShift;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaState;
import org.squiddev.cobalt.LuaString;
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
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.LockSupport;

/**
 * The Lua binding of a process: its Cobalt {@link LuaState} (Lua 5.2 with CC's libraries: Cobalt's {@code debug},
 * which reaches nothing outside the state, and {@code bit32}; no {@code io}, {@code os} or host access), the runtime's
 * environment ({@code runtime.lua}) and the natives ({@link LuaBridge}). The thread, loop,
 * parking, permit, signals and timers are the host's ({@link HostProcess}), as for JavaScript.
 * <p>
 * Every task of the loop calls an entry point of {@code runtime.lua} (the main chunk, an event, a timer, an
 * immediate, a settled operation, a caught signal), which runs the script's code as a top-level task of
 * {@code internal/async} (20.L, Q22): a coroutine that yields only to wait for something the loop delivers. A
 * blocking native call parks the process. The process ends as a JS one does, once nothing ref'd is left.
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
    private static final String EXTENSION = ".lua";

    private final HostProcess process;
    private final LuaRuntime runtime;
    private @Nullable LuaState state;
    private @Nullable LuaBridge bridge;
    /** The entry points {@code runtime.lua} returned. */
    private @Nullable LuaTable entries;
    /** Running Lua code (or a native call from it): what {@link #interrupt} waits for. */
    private volatile boolean inLua;
    /** Why Lua code must stop at its next check, or {@code null}. */
    private volatile @Nullable StopReason stopping;
    private volatile boolean closed;
    /** Signals that came while Lua code ran (a wait the signal cut short): run once it returns. */
    private final ArrayDeque<Signal> signals = new ArrayDeque<>();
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
        bridge = new LuaBridge(process, state);
        try {
            // debug (traceback, getinfo) and bit32 are not among Cobalt's standard libraries.
            CoreLibraries.debugGlobals(state);
            Bit32Lib.add(state);
            var result = enter(() -> LuaThread.runMain(state, load(runtimeSource(), "=runtime.lua", state.globals()), host()));
            if (!(result.first() instanceof LuaTable table)) throw new IllegalStateException("runtime.lua returned no entry points");
            entries = table;
        } catch (LuaError e) {
            throw new IllegalStateException("The Lua runtime failed to start: " + e.getMessage(), e);
        }
    }

    /** What {@code runtime.lua} gets from the host: local to it, never a global. */
    private LuaTable host() throws LuaError {
        var bridge = requireBridge();
        var host = new LuaTable();
        host.rawset("write", LibFunction.create((s, fd, text) -> {
            write(fd.checkInteger(), LuaValues.text(text.checkLuaString()));
            return Constants.NIL;
        }));
        host.rawset("exiting", LibFunction.create(s -> {
            process.exiting();
            return Constants.NIL;
        }));
        host.rawset("exitNow", LibFunction.create((s, code) -> {
            process.exitNow(code.checkInteger());
            return Constants.NIL;
        }));
        host.rawset("uncaught", LibFunction.create((s, message) -> {
            var text = LuaValues.text(message.checkLuaString());
            process.reportFailure(() -> text, false);
            return Constants.NIL;
        }));
        host.rawset("native", LibFunction.create((s, name) -> {
            var module = bridge.module(name.checkString());
            return module == null ? Constants.NIL : module;
        }));
        host.rawset("jsonDecode", LibFunction.createV((s, args) -> LuaJson.decode(args.arg(1), args.arg(2), args.arg(3))));
        host.rawset("jsonEncode", LibFunction.createV((s, args) -> LuaJson.encode(args)));
        host.rawset("natives", LibFunction.create(s -> {
            var names = new ArrayList<>(process.machine.apiNames());
            java.util.Collections.sort(names);
            return list(names);
        }));
        host.rawset("info", LibFunction.create(s -> {
            var info = new LuaTable();
            info.rawset("pid", ValueFactory.valueOf(process.pid));
            info.rawset("ppid", ValueFactory.valueOf(process.ppid));
            info.rawset("cwd", LuaValues.utf8(process.cwd()));
            info.rawset("argv", list(process.argv()));
            var env = new LuaTable();
            for (var entry : process.environment().entrySet()) env.rawset(LuaValues.utf8(entry.getKey()), LuaValues.utf8(entry.getValue()));
            info.rawset("env", env);
            return info;
        }));
        host.rawset("maxString", ValueFactory.valueOf(ResourceLimits.fromConfig().maxStringLength()));
        host.rawset("epoch", LibFunction.create(s -> ValueFactory.valueOf((double) System.currentTimeMillis())));
        host.rawset("clock", LibFunction.create(s -> ValueFactory.valueOf((System.nanoTime() - started) / 1e9)));
        host.rawset("date", LibFunction.create((s, format, time) -> LuaDates.date(LuaValues.text(format),
            time.isNil() ? System.currentTimeMillis() / 1000 : time.checkLong())));
        host.rawset("timeOf", LibFunction.createV((s, args) -> ValueFactory.valueOf(LuaDates.time(args))));

        // The loop (internal/loop): timers, immediates, keep-alive handles.
        host.rawset("timerStart", LibFunction.createV((s, args) -> ValueFactory.valueOf(process.timerStart(
            args.arg(1).checkLong(), args.arg(2).toBoolean(), args.arg(3).toBoolean(), args.arg(4).checkInteger()))));
        host.rawset("timerCancel", LibFunction.create((s, id) -> ValueFactory.valueOf(process.timerCancel(id.checkInteger()))));
        host.rawset("timerRefresh", LibFunction.create((s, id) -> ValueFactory.valueOf(process.timerRefresh(id.checkInteger()))));
        host.rawset("timerRef", LibFunction.create((s, id, ref) -> {
            process.timerRef(id.checkInteger(), ref.toBoolean());
            return Constants.NIL;
        }));
        host.rawset("timerPending", LibFunction.create((s, id) -> ValueFactory.valueOf(process.timerPending(id.checkInteger()))));
        host.rawset("immediate", LibFunction.create(s -> ValueFactory.valueOf(process.addImmediate())));
        host.rawset("clearImmediate", LibFunction.create((s, id) -> {
            process.clearImmediate(id.checkInteger());
            return Constants.NIL;
        }));
        host.rawset("handle", LibFunction.create(s -> ValueFactory.valueOf(process.openHandle())));
        host.rawset("handleRef", LibFunction.create((s, id, ref) -> {
            process.refHandle(id.checkInteger(), ref.toBoolean());
            return Constants.NIL;
        }));
        host.rawset("handleClose", LibFunction.create((s, id) -> {
            process.closeHandle(id.checkInteger());
            return Constants.NIL;
        }));
        host.rawset("callAsync", LibFunction.createV((s, args) -> bridge.callAsync(args)));

        // Events (internal/events) and signals.
        host.rawset("listen", LibFunction.create((s, event, on) -> {
            process.listen(event.checkString(), on.toBoolean());
            return Constants.NIL;
        }));
        host.rawset("listenAll", LibFunction.create((s, on) -> {
            process.listenAll(on.toBoolean());
            return Constants.NIL;
        }));
        host.rawset("isNativeEvent", LibFunction.create((s, event) -> ValueFactory.valueOf(Events.isNative(event.checkString()))));
        host.rawset("emitOthers", LibFunction.createV((s, args) -> {
            var event = args.arg(1).checkString();
            // Copies only for another process: an emit within one process costs no conversion.
            if (!process.othersListen(event)) return Constants.FALSE;
            var converted = new ScriptValue[Math.max(0, args.count() - 1)];
            try {
                for (var i = 0; i < converted.length; i++) converted[i] = bridge.values().toValue(args.arg(i + 2));
            } catch (ScriptException e) {
                throw new LuaError(bridge.errorObject(e.getError(), "emit"));
            }
            return ValueFactory.valueOf(process.emitOthers(event, converted));
        }));
        host.rawset("catchSignal", LibFunction.create((s, name, caught) -> {
            process.catchSignal(name.checkString(), caught.toBoolean());
            return Constants.NIL;
        }));
        host.rawset("kill", LibFunction.create((s, pid, name) -> {
            var signal = name.isNumber() ? Signal.ofNumber(name.checkInteger()) : Signal.ofName(name.checkString());
            if (signal == null) {
                throw new LuaError(bridge.errorObject(ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE, "ERR_UNKNOWN_SIGNAL",
                    "Unknown signal: " + LuaValues.text(name)), "kill"));
            }
            if (!process.kill(pid.checkInteger(), signal)) {
                throw new LuaError(bridge.errorObject(ScriptError.of(ScriptError.Kind.NOT_FOUND, "ESRCH", "kill ESRCH"), "kill"));
            }
            return Constants.TRUE;
        }));

        // Modules (Q28).
        host.rawset("find", LibFunction.create((s, name, dir, paths) -> {
            var found = findModule(name.checkString(), dir.checkString(), paths.checkTable());
            return found == null ? Constants.NIL : LuaValues.utf8(found);
        }));
        host.rawset("loadFile", LibFunction.create((s, path) -> {
            var file = path.checkString();
            byte[] source;
            try {
                source = read(file);
            } catch (Failed e) {
                throw new LuaError(e.getMessage());
            }
            try {
                return load(source, "@" + file, Objects.requireNonNull(state).globals());
            } catch (CompileException e) {
                throw new LuaError(e.getMessage());
            }
        }));
        return host;
    }

    private static LuaTable list(List<String> items) {
        var list = new LuaTable(items.size(), 0);
        for (var i = 0; i < items.size(); i++) list.rawset(i + 1, LuaValues.utf8(items.get(i)));
        return list;
    }

    @Override
    public void runMain(@Nullable String program) {
        if (program == null) throw new IllegalStateException("Lua cannot run the machine's bios (19.6)");
        var state = Objects.requireNonNull(this.state);
        var path = "/" + FileSystem.sanitizePath(program, false);
        var args = process.argv();
        // A job's argv is [shell, program, ...args]; the script gets the rest, as Lua's `...` and `arg` (arg[0]: itself).
        var arguments = new LuaValue[Math.max(0, args.size() - 2) + 1];
        for (var i = 1; i < arguments.length; i++) arguments[i] = LuaValues.utf8(args.get(i + 1));
        var arg = new LuaTable(arguments.length, 1);
        arg.rawset(0, LuaValues.utf8(program));
        for (var i = 1; i < arguments.length; i++) arg.rawset(i, arguments[i]);
        state.globals().rawset("arg", arg);
        arguments[0] = enter(() -> load(read(path), "@" + path, state.globals()));
        call("main", ValueFactory.varargsOf(arguments));
    }

    @Override
    public int indexBase() {
        return LuaBridge.INDEX_BASE;
    }

    @Override
    public void dispatchEvent(String name, ListValue arguments) {
        arguments = IndexShift.event(name, arguments, LuaBridge.INDEX_BASE);
        var values = new LuaValue[arguments.size() + 1];
        values[0] = LuaValues.utf8(name);
        try {
            for (var i = 0; i < arguments.size(); i++) values[i + 1] = requireBridge().values().toLua(arguments.get(i));
        } catch (LuaError e) {
            LOG.warn("Lua process {} dropped the event {}: {}", process.pid, name, e.getMessage());
            return;
        }
        call("event", ValueFactory.varargsOf(values));
    }

    @Override
    public void runTimer(int id) {
        call("timer", ValueFactory.valueOf(id));
    }

    @Override
    public void runImmediate(int id) {
        call("immediate", ValueFactory.valueOf(id));
    }

    @Override
    public void signal(Signal signal) {
        // A wait the signal cut short (HostProcess.park) runs inside Lua code: its listeners run once that returns.
        if (inLua) {
            signals.add(signal);
            return;
        }
        call("signal", ValueFactory.varargsOf(ValueFactory.valueOf(signal.name()), ValueFactory.valueOf(signal.number())));
    }

    @Override
    public void settle(HostMachine.Operation operation) {
        var id = ValueFactory.valueOf(operation.id());
        Varargs outcome;
        try {
            outcome = requireBridge().settled(operation.error(), operation.values(), "native call");
        } catch (LuaError e) {
            outcome = ValueFactory.varargsOf(Constants.FALSE, e.getValue());
        }
        call("settle", ValueFactory.varargsOf(id, outcome));
    }

    @Override
    public int runExitListeners(int code) {
        var result = enter(() -> LuaThread.runMain(Objects.requireNonNull(state), entry("exit"), ValueFactory.valueOf(code)));
        return result.first().isNumber() ? result.first().toInteger() : code;
    }

    /** Run an entry point of {@code runtime.lua}, then the signals that came meanwhile. */
    private void call(String name, Varargs args) {
        var state = Objects.requireNonNull(this.state);
        var function = entry(name);
        enter(() -> LuaThread.runMain(state, function, args));
        while (!signals.isEmpty()) {
            var signal = signals.poll();
            enter(() -> LuaThread.runMain(state, entry("signal"),
                ValueFactory.varargsOf(ValueFactory.valueOf(signal.name()), ValueFactory.valueOf(signal.number()))));
        }
    }

    private LuaFunction entry(String name) {
        try {
            return (LuaFunction) Objects.requireNonNull(entries).rawget(name);
        } catch (ClassCastException e) {
            throw new IllegalStateException("runtime.lua has no entry point " + name, e);
        }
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

    /**
     * The file a Lua module name names (Q28): relative to {@code dir} ({@code ./x}, {@code ../x}), absolute, or on
     * {@code paths}; as itself when it ends in {@code .lua}, else as {@code name.lua} or {@code name/init.lua}. The
     * absolute path, or {@code null}.
     */
    private @Nullable String findModule(String name, String dir, LuaTable paths) throws LuaError {
        var fileSystem = process.machine.fileSystem();
        if (fileSystem == null || name.isEmpty()) return null;
        var bases = new ArrayList<String>();
        if (name.equals(".") || name.equals("..") || name.startsWith("./") || name.startsWith("../")) {
            bases.add(dir + "/" + name);
        } else if (name.startsWith("/")) {
            bases.add(name);
        } else {
            for (var i = 1; i <= paths.length(); i++) {
                if (paths.rawget(i) instanceof LuaString path) bases.add(LuaValues.text(path) + "/" + name);
            }
        }
        for (var base : bases) {
            var candidates = base.endsWith(EXTENSION) ? List.of(base) : List.of(base + EXTENSION, base + "/init" + EXTENSION);
            for (var candidate : candidates) {
                var path = FileSystem.sanitizePath(candidate, false);
                try {
                    if (fileSystem.exists(path) && !fileSystem.isDir(path)) return "/" + path;
                } catch (FileSystemException e) {
                    // Not a module there.
                }
            }
        }
        return null;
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
