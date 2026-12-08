// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.Events;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystemException;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccrhino.core.kernel.Signal;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyExecutable;
import org.graalvm.polyglot.proxy.ProxyObject;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.channels.Channels;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeoutException;

/**
 * One GraalJS process: a context of its own on a virtual thread, running a Node-style loop (Phase 18.2). It is the
 * kernel's {@link ProcessRuntime} for its pid; the root process (pid 0) runs the bios.
 * <p>
 * The loop takes a task (the program's main code, an event for its listeners, due timers, an immediate, a settled
 * {@code /promises} operation, a signal), holds the computer's {@link dev.averagewebdev.ccrhino.core.kernel.CpuPermit}
 * while it runs it, and ends the process when nothing ref'd is left (Node's rule). Tasks only start while the machine's
 * gate is open ({@link GraalJSMachine}).
 * <p>
 * Threads: the loop runs on the process's own thread; the kernel calls the {@link ProcessRuntime} methods from any
 * thread (under its lock), which only set state under the machine's lock and wake threads. Interrupting and closing
 * the context happen on helper threads, as both wait for the process's thread.
 */
final class GraalProcess implements ProcessRuntime {
    private static final Logger LOG = LoggerFactory.getLogger(GraalProcess.class);

    private static final String RUNTIME_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/graal/runtime.js";
    private static final String BABEL_HELPERS_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/babel-helpers.js";
    private static final Duration INTERRUPT_WAIT = Duration.ofSeconds(2);
    static final String OUT_OF_MEMORY_MESSAGE = "Out of memory";

    private static volatile @Nullable Source runtimeSource;
    private static volatile @Nullable Source babelHelpersSource;

    enum State { NEW, IDLE, WAITING, RUNNING, PARKED, ENDED }

    /** Where a process's stdout or stderr goes. */
    interface Sink {
        void write(String text);

        Sink NONE = text -> {
        };
    }

    /** What the loop runs. */
    sealed interface Task {
    }

    record Main() implements Task {
    }

    record Event(String name, List<@Nullable Object> arguments) implements Task {
    }

    record Timer(int ccId) implements Task {
    }

    record Immediate(int id) implements Task {
    }

    record Settle(GraalJSMachine.Operation operation) implements Task {
    }

    record SignalTask(Signal signal) implements Task {
    }

    /** A timer of {@code setTimeout} &amp; co. */
    private static final class JsTimer {
        final int id;
        final long ticks;
        final boolean repeat;
        final long sequence;
        boolean ref;
        int ccId;
        long due;

        JsTimer(int id, long ticks, boolean repeat, boolean ref, long sequence) {
            this.id = id;
            this.ticks = ticks;
            this.repeat = repeat;
            this.ref = ref;
            this.sequence = sequence;
        }
    }

    final GraalJSMachine machine;
    final int pid;
    final int ppid;
    private final @Nullable String program;
    private final List<String> argv;
    private final String cwd;
    private final Map<String, String> environment;
    Sink out;
    Sink err;
    private final Thread thread;

    // Guarded by the machine's lock.
    private final ArrayDeque<Task> tasks = new ArrayDeque<>();
    State state = State.NEW;
    private boolean stopped;
    /** Inside a call into the context (an interrupt reaches it there). */
    private boolean inContext;
    private @Nullable Signal terminating;
    private boolean watchdogInterrupt;
    private boolean closing;
    private GraalJSMachine.@Nullable Operation parked;
    private final Set<String> listening = new HashSet<>();
    private int pendingOperations;
    /** The exit code once the process is ending. */
    private @Nullable Integer endCode;
    private @Nullable Signal endSignal;

    // Confined to the process's thread.
    private @Nullable Context context;
    private @Nullable GraalBridge bridge;
    private boolean holdsPermit;
    private boolean listenersDone;
    private @Nullable String failure;
    private @Nullable Signal selfSignal;
    private final Map<Integer, JsTimer> timers = new HashMap<>();
    private final Map<Integer, Boolean> handles = new HashMap<>();
    private int refTimers;
    private int refHandles;
    private int nextTimer;
    private int nextHandle;
    private int nextImmediate;
    private int nextOperation;
    private long timerSequence;

    /**
     * @param program The program's path, or {@code null} for the root process (the machine's bios).
     */
    GraalProcess(
        GraalJSMachine machine, int pid, int ppid, @Nullable String program, List<String> argv, String cwd,
        Map<String, String> environment, Sink out, Sink err
    ) {
        this.machine = machine;
        this.pid = pid;
        this.ppid = ppid;
        this.program = program;
        this.argv = List.copyOf(argv);
        this.cwd = cwd;
        this.environment = Map.copyOf(environment);
        this.out = out;
        this.err = err;
        thread = Thread.ofVirtual().name("cc-graal-" + machine.name() + "-" + pid).unstarted(this::run);
    }

    void start() {
        machine.heapGuard().register(thread, this);
        thread.start();
    }

    Thread thread() {
        return thread;
    }

    boolean isRoot() {
        return pid == Kernel.ROOT;
    }

    // ── The loop ────────────────────────────────────────────────────────────────────

    private void run() {
        var code = 0;
        try {
            var context = this.context = GraalEngine.newContext(new GraalEngine.LogStream("process " + pid));
            var runtime = context.eval(runtimeSource()).execute(host());
            bridge = new GraalBridge(this, runtime);

            if (!isRoot()) {
                var signal = machine.kernel().attach(pid, this);
                if (signal != null) {
                    // Killed before it could run: its code never runs.
                    listenersDone = true;
                    endSignal = signal;
                    code = signal.exitCode();
                    return;
                }
            }

            machine.locked(() -> tasks.addFirst(new Main()));
            Task task;
            while ((task = nextTask()) != null) runTask(task);
            code = Objects.requireNonNullElse(machine.withLock(() -> endCode), -1);
        } catch (RuntimeException | Error e) {
            LOG.error("GraalJS process {} failed", pid, e);
            if (isRoot()) machine.fail(GraalBridge.INTERNAL_ERROR_MESSAGE);
            listenersDone = true;
            code = 1;
        } finally {
            finish(code);
        }
    }

    /** The next task to run, or {@code null} when the process ends. Waits for work, the open gate and continuing. */
    private @Nullable Task nextTask() {
        return machine.awaitLocked(() -> {
            if (machine.isClosed() || closing) {
                if (endCode == null) endCode = Signal.SIGKILL.exitCode();
                return GraalJSMachine.Await.done(null);
            }
            if (endCode != null) return GraalJSMachine.Await.done(null);
            if (terminating != null) {
                endSignal = terminating;
                endCode = terminating.exitCode();
                return GraalJSMachine.Await.done(null);
            }
            if (!stopped && machine.gateOpen() && !tasks.isEmpty()) {
                state = State.WAITING;
                return GraalJSMachine.Await.done(tasks.poll());
            }
            if (!isRoot() && !stopped && tasks.isEmpty() && pendingOperations == 0 && refTimers == 0 && refHandles == 0) {
                // Node's rule: nothing ref'd is left.
                endCode = -1;
                return GraalJSMachine.Await.done(null);
            }
            state = State.IDLE;
            return GraalJSMachine.Await.waiting();
        });
    }

    private void runTask(Task task) {
        if (!acquirePermit()) return;
        try {
            if (machine.withLock(() -> terminating != null || closing)) return;
            var bridge = Objects.requireNonNull(this.bridge);
            var runtime = bridge.runtime;
            enter();
            try {
                switch (task) {
                    case Main main -> {
                        if (program == null) {
                            Objects.requireNonNull(context).eval(Source.newBuilder("js", machine.bios(), "bios.js").buildLiteral());
                        } else {
                            runtime.invokeMember("main", program);
                        }
                    }
                    case Event event -> runtime.invokeMember("event", event.name(), bridge.values.toJs(event.arguments(), false));
                    case Timer timer -> fireTimers(timer.ccId());
                    case Immediate immediate -> runtime.invokeMember("immediate", immediate.id());
                    case Settle settle -> settle(settle.operation());
                    case SignalTask signal -> runtime.invokeMember("signal", signal.signal().name(), signal.signal().number());
                }
            } finally {
                leave();
            }
        } catch (PolyglotException e) {
            failed(e);
        } finally {
            releasePermit();
        }
        // An uncaught error in a microtask or an unhandled rejection, reported by the runtime during the task.
        var failure = this.failure;
        if (failure != null) {
            this.failure = null;
            fail(failure);
        }
    }

    private void enter() {
        machine.locked(() -> {
            inContext = true;
            state = State.RUNNING;
        });
    }

    private void leave() {
        machine.locked(() -> {
            inContext = false;
            state = State.WAITING;
        });
    }

    /** A task ended with an exception from GraalJS. */
    private void failed(PolyglotException e) {
        if (e.isCancelled()) {
            // Closed: by process.exit, a signal it sent itself, or close().
            listenersDone = true;
            machine.locked(() -> {
                if (endCode == null) endCode = Signal.SIGKILL.exitCode();
            });
            return;
        }
        if (e.isInterrupted()) {
            var reason = machine.withLock(() -> {
                var signal = terminating;
                var watchdog = watchdogInterrupt;
                watchdogInterrupt = false;
                if (signal != null) {
                    endSignal = signal;
                    endCode = signal.exitCode();
                    return null;
                }
                return watchdog ? TimeoutState.ABORT_MESSAGE : null;
            });
            if (reason != null) fail(reason);
            return;
        }
        if (e.isResourceExhausted()) {
            listenersDone = true;
            fail(OUT_OF_MEMORY_MESSAGE);
            return;
        }
        if (e.isGuestException()) {
            fail(describe(e));
            return;
        }
        LOG.error("Unexpected exception in GraalJS process {}", pid, e);
        fail(GraalBridge.INTERNAL_ERROR_MESSAGE);
    }

    private String describe(PolyglotException e) {
        var guest = e.getGuestObject();
        var bridge = this.bridge;
        if (guest != null && bridge != null) {
            try {
                return bridge.runtime.invokeMember("describe", guest).asString();
            } catch (PolyglotException ignored) {
                // The context is unusable (an interrupt, a cancel): fall back to GraalJS's message.
            }
        }
        return Objects.requireNonNullElse(e.getMessage(), "Error");
    }

    /** The process failed (exit code 1), or, for the root, the computer. */
    private void fail(String message) {
        if (isRoot()) {
            machine.fail(message);
            return;
        }
        err.write(message + "\n");
        machine.locked(() -> {
            if (endCode == null) endCode = 1;
        });
    }

    private void finish(int code) {
        if (!isRoot()) machine.kernel().exiting(pid);
        var context = this.context;
        if (context != null && !listenersDone && !machine.isClosed()) {
            var bridge = this.bridge;
            if (bridge != null && acquirePermit()) {
                try {
                    enter();
                    try {
                        code = bridge.runtime.invokeMember("exit", code).asInt();
                    } finally {
                        leave();
                    }
                } catch (PolyglotException e) {
                    if (!e.isCancelled() && !e.isInterrupted() && e.isGuestException()) err.write(describe(e) + "\n");
                    if (code < 0) code = 1;
                } finally {
                    releasePermit();
                }
            }
        }
        if (code < 0) code = 0;
        for (var timer : timers.values()) cancelCcTimer(timer);
        timers.clear();
        if (context != null) {
            try {
                context.close(true);
            } catch (RuntimeException e) {
                LOG.debug("Closing the context of GraalJS process {}", pid, e);
            }
        }
        machine.heapGuard().unregister(thread);
        machine.ended(this, code, endSignal);
    }

    // ── The permit ──────────────────────────────────────────────────────────────────

    private boolean acquirePermit() {
        if (holdsPermit) return true;
        try {
            machine.kernel().permit().acquire(pid);
            holdsPermit = true;
            return true;
        } catch (InterruptedException e) {
            return false;
        }
    }

    private void releasePermit() {
        if (!holdsPermit) return;
        holdsPermit = false;
        machine.kernel().permit().release(pid);
    }

    // ── Parking ─────────────────────────────────────────────────────────────────────

    /**
     * Park the thread in a blocking host call until the machine completes {@code result}'s operation: the permit is
     * given up meanwhile.
     *
     * @return The operation's result.
     * @throws ScriptException If the operation failed.
     */
    @Nullable Object @Nullable [] park(MethodResult result, String name) throws ScriptException {
        var operation = new GraalJSMachine.Operation(this, result, -1);
        machine.register(operation);
        releasePermit();
        var interrupted = false;
        try {
            interrupted = !machine.awaitInterruptibly(() -> {
                if (machine.isClosed() || closing) return GraalJSMachine.Await.done(null);
                if (operation.done && machine.gateOpen() && !stopped) {
                    state = State.WAITING;
                    parked = null;
                    return GraalJSMachine.Await.done(null);
                }
                state = State.PARKED;
                parked = operation;
                return GraalJSMachine.Await.waiting();
            });
        } finally {
            machine.locked(() -> {
                parked = null;
                if (state == State.PARKED) state = State.WAITING;
            });
            if (!operation.done) machine.unregister(operation);
        }
        if (interrupted || !operation.done || !acquirePermit()) {
            // An interrupt or a cancel of the context: GraalJS throws it as soon as we return.
            throw new ScriptException("Interrupted");
        }
        machine.locked(() -> state = State.RUNNING);
        if (operation.error != null) throw operation.error;
        return operation.values;
    }

    /** Park a {@code /promises} operation: its promise is settled by a task of the loop. */
    int parkPromise(MethodResult result) {
        var id = ++nextOperation;
        var operation = new GraalJSMachine.Operation(this, result, id);
        machine.locked(() -> pendingOperations++);
        machine.register(operation);
        return id;
    }

    private void settle(GraalJSMachine.Operation operation) {
        machine.locked(() -> pendingOperations--);
        var bridge = Objects.requireNonNull(this.bridge);
        Value value;
        boolean ok;
        if (operation.error != null) {
            ok = false;
            value = bridge.errorValue(operation.error);
        } else {
            ok = true;
            value = bridge.values.toJsResult(operation.values, true);
        }
        bridge.runtime.invokeMember("settle", operation.id, ok, value);
    }

    /** Queue a task (under the machine's lock). */
    void queueLocked(Task task) {
        tasks.add(task);
    }

    String cwd() {
        return cwd;
    }

    @Nullable GraalBridge bridge() {
        return bridge;
    }

    Map<String, String> environment() {
        return environment;
    }

    /** Queue a task (from any thread). */
    void queue(Task task) {
        machine.locked(() -> tasks.add(task));
        machine.signalAll();
    }

    /** Whether this process listens to {@code event} (under the machine's lock). */
    boolean listensTo(String event) {
        return listening.contains(event);
    }

    /** Whether nothing of this process can run now (under the machine's lock): see {@link GraalJSMachine#quiescent}. */
    boolean quiescent(boolean gateOpen) {
        return switch (state) {
            case ENDED -> true;
            case IDLE -> stopped || tasks.isEmpty() || !gateOpen;
            case PARKED -> stopped || parked == null || !parked.done;
            default -> false;
        };
    }

    /** Whether the process has work it would run once the gate opens (under the machine's lock). */
    boolean hasWork() {
        return state != State.ENDED && !stopped && (!tasks.isEmpty() || (parked != null && parked.done));
    }

    String describeState() {
        return pid + " " + state + (stopped ? " (stopped)" : "") + " tasks=" + tasks.size() + " pending=" + pendingOperations;
    }

    // ── Ending itself ───────────────────────────────────────────────────────────────

    /** After a host call: a process that ended itself does not return to its code. */
    void afterHostCall() {
        var signal = selfSignal;
        if (signal == null || Thread.currentThread() != thread) return;
        selfSignal = null;
        machine.locked(() -> {
            endSignal = signal;
            endCode = signal.exitCode();
        });
        machine.kernel().exiting(pid);
        try {
            var code = Objects.requireNonNull(bridge).runtime.invokeMember("exit", signal.exitCode()).asInt();
            machine.locked(() -> endCode = code);
        } finally {
            exitFromInside();
        }
    }

    /** End the process from inside a host call: nothing of it runs any more, {@code catch} cannot stop it. */
    private void exitFromInside() {
        listenersDone = true;
        Objects.requireNonNull(context).close(true);
        throw new IllegalStateException("The context of process " + pid + " was not cancelled");
    }

    // ── ProcessRuntime ──────────────────────────────────────────────────────────────

    @Override
    public boolean terminate(Signal signal) {
        if (Thread.currentThread() == thread) {
            selfSignal = signal;
            return true;
        }
        var interrupt = machine.withLock(() -> {
            if (state == State.ENDED || endCode != null) return false;
            terminating = signal;
            return inContext;
        });
        if (interrupt) interruptContext();
        machine.signalAll();
        return true;
    }

    @Override
    public void stop() {
        machine.locked(() -> stopped = true);
    }

    @Override
    public void resume() {
        machine.locked(() -> stopped = false);
        machine.signalAll();
    }

    @Override
    public void signal(Signal signal) {
        queue(new SignalTask(signal));
    }

    @Override
    public void interrupt() {
        var interrupt = machine.withLock(() -> {
            if (!inContext || state == State.ENDED) return false;
            watchdogInterrupt = true;
            return true;
        });
        if (interrupt) interruptContext();
    }

    @Override
    public boolean close() {
        var context = machine.withLock(() -> {
            if (state == State.ENDED) return null;
            closing = true;
            if (endCode == null) {
                endCode = Signal.SIGKILL.exitCode();
                endSignal = Signal.SIGKILL;
            }
            return this.context;
        });
        machine.signalAll();
        if (context == null) return false;
        Thread.ofVirtual().name("cc-graal-close-" + pid).start(() -> closeContext(context));
        return true;
    }

    /** Close the context at once (the machine is closing; any thread but the process's own). */
    void closeNow() {
        var context = machine.withLock(() -> {
            closing = true;
            return this.context;
        });
        if (context != null) closeContext(context);
    }

    private void closeContext(Context context) {
        try {
            context.close(true);
        } catch (RuntimeException e) {
            LOG.debug("Closing the context of GraalJS process {}", pid, e);
        }
    }

    private void interruptContext() {
        var context = this.context;
        if (context == null) return;
        Thread.ofVirtual().name("cc-graal-interrupt-" + pid).start(() -> {
            try {
                context.interrupt(INTERRUPT_WAIT);
            } catch (TimeoutException e) {
                LOG.warn("GraalJS process {} did not stop when interrupted; closing it", pid);
                closeContext(context);
            } catch (RuntimeException e) {
                LOG.debug("Interrupting GraalJS process {}", pid, e);
            }
        });
    }

    // ── Timers ──────────────────────────────────────────────────────────────────────

    private int timerStart(long ticks, boolean repeat, boolean ref, int reuse) {
        var id = reuse > 0 ? reuse : ++nextTimer;
        var timer = new JsTimer(id, ticks, repeat, ref, timerSequence++);
        startCcTimer(timer);
        timers.put(id, timer);
        if (ref) refTimers++;
        return id;
    }

    private void startCcTimer(JsTimer timer) {
        var started = machine.timers().start(timer.ticks);
        timer.ccId = started.id();
        timer.due = started.due();
        machine.ownTimer(started.id(), this);
    }

    private void cancelCcTimer(JsTimer timer) {
        machine.disownTimer(timer.ccId);
        machine.timers().cancel(timer.ccId);
    }

    private boolean timerCancel(int id) {
        var timer = timers.remove(id);
        if (timer == null) return false;
        cancelCcTimer(timer);
        if (timer.ref) refTimers--;
        return true;
    }

    private boolean timerRefresh(int id) {
        var timer = timers.get(id);
        if (timer == null) return false;
        cancelCcTimer(timer);
        startCcTimer(timer);
        return true;
    }

    private void timerRef(int id, boolean ref) {
        var timer = timers.get(id);
        if (timer == null || timer.ref == ref) return;
        timer.ref = ref;
        refTimers += ref ? 1 : -1;
    }

    /** The CC timer {@code ccId} fired: run every timer of this process due by then, in due order (as on Rhino). */
    private void fireTimers(int ccId) {
        JsTimer fired = null;
        for (var timer : timers.values()) {
            if (timer.ccId == ccId) {
                fired = timer;
                break;
            }
        }
        if (fired == null) return;
        var due = new ArrayList<JsTimer>();
        for (var timer : timers.values()) if (timer.due <= fired.due) due.add(timer);
        due.sort(Comparator.<JsTimer>comparingLong(t -> t.due).thenComparingLong(t -> t.sequence));
        var runtime = Objects.requireNonNull(bridge).runtime;
        for (var timer : due) {
            // Cancelled or refreshed by an earlier callback.
            if (timers.get(timer.id) != timer || timer.due > fired.due) continue;
            cancelCcTimer(timer);
            if (timer.repeat) {
                startCcTimer(timer);
            } else {
                timers.remove(timer.id);
                if (timer.ref) refTimers--;
            }
            runtime.invokeMember("timer", timer.id);
        }
    }

    // ── Modules ─────────────────────────────────────────────────────────────────────

    private Value resolve(String id, String dir, Value paths) {
        var bridge = Objects.requireNonNull(this.bridge);
        var result = new HashMap<String, Object>();
        if (machine.isNativeModule(id)) {
            result.put("native", id);
            return bridge.values.toJs(result, false);
        }
        var resolved = resolvePath(id, dir, paths);
        if (!exists(resolved)) throw moduleNotFound(id);
        var directory = FileSystem.getDirectory(resolved);
        result.put("path", "/" + resolved);
        result.put("dir", "/" + directory);
        return bridge.values.toJs(result, false);
    }

    private String resolvePath(String id, String dir, Value paths) {
        var core = romCoreModule(id);
        if (core != null) return addJsExtension(normalize(core));
        if (id.startsWith("./") || id.startsWith("../")) return addJsExtension(normalize(dir.isEmpty() ? id : dir + "/" + id));
        if (id.startsWith("/")) return addJsExtension(normalize(id));
        for (long i = 0; i < paths.getArraySize(); i++) {
            var candidate = addJsExtension(normalize(paths.getArrayElement(i).asString() + "/" + id));
            if (exists(candidate)) return candidate;
        }
        return addJsExtension(normalize(id));
    }

    private static final Set<String> ROM_CORE_MODULES = Set.of(
        "console", "process", "util", "readline", "readline/promises", "timers", "timers/promises", "tty", "term",
        "dgram", "dns", "dns/promises", "rednet", "rednet/promises", "gps", "gps/promises",
        "child_process", "config", "os", "events", "path", "geometry", "color", "image",
        "system", "system/promises", "peripheral", "peripheral/promises", "fs", "fs/promises",
        "redstone", "redstone/promises", "rs", "rs/promises", "screen", "screen/promises",
        "parallel", "parallel/promises", "async", "service", "service/promises",
        "turtle", "turtle/promises", "pocket", "pocket/promises", "commands", "commands/promises",
        "audio", "audio/promises", "audio/dfpwm"
    );

    private static @Nullable String romCoreModule(String id) {
        var name = id.startsWith("node:") ? id.substring("node:".length()) : id;
        return ROM_CORE_MODULES.contains(name) ? "/rom/lib/" + name : null;
    }

    private static String addJsExtension(String path) {
        return FileSystem.getName(path).contains(".") ? path : path + ".js";
    }

    private static String normalize(String path) {
        return FileSystem.sanitizePath(path, false);
    }

    private boolean exists(String path) {
        var fileSystem = machine.fileSystem();
        if (fileSystem == null) return false;
        try {
            return fileSystem.exists(path);
        } catch (FileSystemException e) {
            return false;
        }
    }

    private RuntimeException moduleNotFound(String id) {
        return Objects.requireNonNull(bridge).error("Error", "MODULE_NOT_FOUND: " + id, Map.of("code", "MODULE_NOT_FOUND"));
    }

    private Value compile(String path) {
        var fileSystem = machine.fileSystem();
        if (fileSystem == null) throw moduleNotFound(path);
        String source;
        try (var wrapper = fileSystem.openForRead(normalize(path))) {
            source = new String(Channels.newInputStream(wrapper.get()).readAllBytes(), StandardCharsets.UTF_8);
        } catch (FileSystemException | IOException e) {
            throw moduleNotFound(path);
        }
        // The header is on the first source line, so line numbers in errors match the file.
        var wrapped = "(function (module, exports, require, __filename, __dirname) {" + source + "\n})";
        return Objects.requireNonNull(context).eval(Source.newBuilder("js", wrapped, path).buildLiteral());
    }

    private @Nullable Value babelHelpers;

    private Value nativeModule(String name) {
        var bridge = Objects.requireNonNull(this.bridge);
        if (GraalJSMachine.BABEL_HELPERS.equals(name)) {
            // One frozen object per process, as on Rhino (JSRequire), so programs cannot patch what the ROM uses.
            var helpers = babelHelpers;
            if (helpers == null) {
                helpers = bridge.runtime.getMember("freeze").execute(Objects.requireNonNull(context).eval(babelHelpersSource()));
                babelHelpers = helpers;
            }
            return helpers;
        }
        var module = bridge.module(name);
        if (module == null) throw moduleNotFound(name);
        return module;
    }

    private static Source runtimeSource() {
        var source = runtimeSource;
        if (source == null) runtimeSource = source = loadSource(RUNTIME_RESOURCE, "cc-rhino-runtime.js");
        return source;
    }

    private static Source babelHelpersSource() {
        var source = babelHelpersSource;
        if (source == null) babelHelpersSource = source = loadSource(BABEL_HELPERS_RESOURCE, GraalJSMachine.BABEL_HELPERS + ".js");
        return source;
    }

    static Source loadSource(String resource, String name) {
        try (var stream = GraalProcess.class.getResourceAsStream(resource)) {
            var text = new String(Objects.requireNonNull(stream, "Missing resource " + resource).readAllBytes(), StandardCharsets.UTF_8);
            return Source.newBuilder("js", text, name).buildLiteral();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ── The host functions of runtime.js ────────────────────────────────────────────

    private ProxyObject host() {
        var host = new HashMap<String, Object>();
        host.put("info", fn(args -> info()));
        host.put("listen", fn(args -> {
            var event = args[0].asString();
            var on = args[1].asBoolean();
            machine.locked(() -> {
                if (on) listening.add(event); else listening.remove(event);
            });
            return null;
        }));
        host.put("isNativeEvent", fn(args -> Events.isNative(args[0].asString())));
        host.put("emitOthers", fn(args -> {
            var values = Objects.requireNonNull(bridge).values;
            var list = args[1];
            var converted = new Object[(int) list.getArraySize()];
            try {
                for (var i = 0; i < converted.length; i++) converted[i] = values.toJavaForClone(list.getArrayElement(i));
            } catch (ScriptException e) {
                throw Objects.requireNonNull(bridge).scriptError(e);
            }
            return machine.emitOthers(this, args[0].asString(), converted);
        }));
        host.put("immediate", fn(args -> {
            var id = ++nextImmediate;
            machine.locked(() -> tasks.add(new Immediate(id)));
            return id;
        }));
        host.put("clearImmediate", fn(args -> {
            var id = args[0].asInt();
            machine.locked(() -> tasks.removeIf(task -> task instanceof Immediate immediate && immediate.id() == id));
            return null;
        }));
        host.put("uncaught", fn(args -> {
            if (failure == null) failure = Objects.requireNonNull(bridge).runtime.invokeMember("describe", args[0]).asString();
            return null;
        }));
        host.put("unhandled", fn(args -> {
            if (failure == null) {
                failure = "Unhandled promise rejection: " + Objects.requireNonNull(bridge).runtime.invokeMember("describe", args[0]).asString();
            }
            return null;
        }));
        host.put("timerStart", fn(args -> timerStart(args[0].asLong(), args[1].asBoolean(), args[2].asBoolean(), args[3].asInt())));
        host.put("timerCancel", fn(args -> timerCancel(args[0].asInt())));
        host.put("timerRefresh", fn(args -> timerRefresh(args[0].asInt())));
        host.put("timerRef", fn(args -> {
            timerRef(args[0].asInt(), args[1].asBoolean());
            return null;
        }));
        host.put("timerPending", fn(args -> timers.containsKey(args[0].asInt())));
        host.put("handle", fn(args -> {
            var id = ++nextHandle;
            handles.put(id, true);
            refHandles++;
            return id;
        }));
        host.put("handleRef", fn(args -> {
            var id = args[0].asInt();
            var ref = args[1].asBoolean();
            var old = handles.get(id);
            if (old != null && old != ref) {
                handles.put(id, ref);
                refHandles += ref ? 1 : -1;
            }
            return null;
        }));
        host.put("handleClose", fn(args -> {
            var old = handles.remove(args[0].asInt());
            if (old != null && old) refHandles--;
            return null;
        }));
        host.put("resolve", fn(args -> resolve(args[0].asString(), args[1].asString(), args[2])));
        host.put("compile", fn(args -> compile(args[0].asString())));
        host.put("native", fn(args -> nativeModule(args[0].asString())));
        host.put("catchSignal", fn(args -> {
            var signal = Signal.ofName(args[0].asString());
            if (signal != null && !isRoot()) machine.kernel().catchSignal(pid, signal, args[1].asBoolean());
            return null;
        }));
        host.put("write", fn(args -> {
            (args[0].asInt() == 2 ? err : out).write(args[1].asString());
            return null;
        }));
        host.put("kill", fn(args -> {
            var signal = args[1].isNumber() ? Signal.ofNumber(args[1].asInt()) : Signal.ofName(args[1].asString());
            if (signal == null) {
                throw Objects.requireNonNull(bridge).error("TypeError", "Unknown signal: " + args[1], Map.of("code", "ERR_UNKNOWN_SIGNAL"));
            }
            var target = args[0].asInt();
            var found = target < 0 ? machine.kernel().killGroup(pid, -target, signal) : machine.kernel().kill(target, signal);
            afterHostCall();
            if (!found) throw Objects.requireNonNull(bridge).error("Error", "kill ESRCH", Map.of("code", "ESRCH"));
            return true;
        }));
        host.put("exiting", fn(args -> {
            listenersDone = true;
            if (!isRoot()) machine.kernel().exiting(pid);
            return null;
        }));
        host.put("exitNow", fn(args -> {
            var code = args[0].asInt();
            machine.locked(() -> endCode = code);
            if (isRoot()) {
                machine.fail("The bios called process.exit(" + code + ")");
            }
            exitFromInside();
            return null;
        }));
        return ProxyObject.fromMap(host);
    }

    private String info() {
        var json = new StringBuilder("{");
        json.append("\"pid\":").append(pid).append(",\"ppid\":").append(ppid);
        json.append(",\"cwd\":");
        Json.string(json, cwd);
        json.append(",\"argv\":[");
        for (var i = 0; i < argv.size(); i++) {
            if (i > 0) json.append(',');
            Json.string(json, argv.get(i));
        }
        json.append("],\"env\":{");
        var first = true;
        for (var entry : environment.entrySet()) {
            if (!first) json.append(',');
            first = false;
            Json.string(json, entry.getKey());
            json.append(':');
            Json.string(json, entry.getValue());
        }
        return json.append("}}").toString();
    }

    @FunctionalInterface
    private interface HostFunction {
        @Nullable Object apply(Value[] arguments);
    }

    /** A host function of the runtime: a JS error it throws keeps its class; anything else is an internal error. */
    private ProxyExecutable fn(HostFunction function) {
        return arguments -> {
            try {
                return function.apply(arguments);
            } catch (PolyglotException e) {
                throw e;
            } catch (RuntimeException e) {
                if (e.getClass().getName().startsWith("org.graalvm.") || e.getClass().getName().startsWith("com.oracle.")) throw e;
                LOG.error("Unexpected exception in the GraalJS runtime of process {}", pid, e);
                throw Objects.requireNonNull(bridge).error("Error", GraalBridge.INTERNAL_ERROR_MESSAGE, Map.of());
            }
        };
    }

    /** Minimal JSON string encoding. */
    static final class Json {
        private Json() {
        }

        static void string(StringBuilder out, String value) {
            out.append('"');
            for (var i = 0; i < value.length(); i++) {
                var c = value.charAt(i);
                switch (c) {
                    case '"' -> out.append("\\\"");
                    case '\\' -> out.append("\\\\");
                    case '\n' -> out.append("\\n");
                    case '\r' -> out.append("\\r");
                    case '\t' -> out.append("\\t");
                    default -> {
                        if (c < 0x20) {
                            out.append(String.format("\\u%04x", (int) c));
                        } else {
                            out.append(c);
                        }
                    }
                }
            }
            out.append('"');
        }
    }
}
