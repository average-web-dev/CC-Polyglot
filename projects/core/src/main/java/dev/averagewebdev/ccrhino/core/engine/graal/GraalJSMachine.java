// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.IContext;
import dev.averagewebdev.ccrhino.api.scripting.ICallback;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.computer.TimeoutState;
import dev.averagewebdev.ccrhino.core.engine.IMachine;
import dev.averagewebdev.ccrhino.core.engine.MachineEnvironment;
import dev.averagewebdev.ccrhino.core.engine.MachineResult;
import dev.averagewebdev.ccrhino.core.engine.MachineTimers;
import dev.averagewebdev.ccrhino.core.filesystem.FileSystem;
import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.kernel.Watchdog;
import dev.averagewebdev.ccrhino.core.methods.ApiMethod;
import dev.averagewebdev.ccrhino.core.methods.MethodSupplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * The GraalJS host of one computer (Phase 18.2): every process is a {@link GraalProcess}, a context of its own (from
 * the shared {@link GraalEngine}) on a virtual thread; pid 0 runs the bios.
 * <p>
 * <strong>The computer thread lends its slot.</strong> {@link #handleEvent} routes the event (completes the host
 * operations parked for it, queues a task in every process that listens), opens the gate and waits until every process
 * is quiescent: idle in its loop, or parked in a host call that waits for an event. When the time slice is used up
 * ({@link TimeoutState#isPaused()}) or after half of {@link TimeoutState#TIMEOUT}, it closes the gate (no new task
 * starts), asks for a {@code cc:js-tick} and returns: the next event continues. A task already running finishes on its
 * own thread, bounded by the per-process watchdog ({@link GraalWatchdog}).
 * <p>
 * Lock order: the kernel's lock, then the machine's ({@link #lock}); host callbacks ({@link ICallback#resume}) run
 * without the machine's lock.
 */
public final class GraalJSMachine implements IMachine {
    private static final Logger LOG = LoggerFactory.getLogger(GraalJSMachine.class);

    static final String PROMISES_SUFFIX = "/promises";
    static final String BABEL_HELPERS = "babel-helpers";
    static final String KERNEL_MODULE = "internal/kernel";
    /** The tick the machine asks for when work is left ({@code JSEventEmitter.SELF_TICK_EVENT}). */
    static final String TICK_EVENT = "cc:js-tick";
    /** An internal event: a process ended (pid, code, signal); {@code waitpid} waits for it. */
    static final String EXIT_EVENT = "cc:graal_exit";
    private static final String BIOS_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/graal/bios.js";
    private static final long SLICE_NANOS = TimeoutState.TIMEOUT / 2;
    private static final AtomicInteger IDS = new AtomicInteger();

    private final MachineEnvironment environment;
    private final Kernel kernel;
    private final String bios;
    private final String name;
    private final Map<String, IComputerAPI> apis = new HashMap<>();
    private final Watchdog watchdog;

    private final ReentrantLock lock = new ReentrantLock();
    private final Condition changed = lock.newCondition();

    // Guarded by the lock.
    private final Map<Integer, GraalProcess> processes = new TreeMap<>();
    private final Map<Integer, Operation> timerOperations = new HashMap<>();
    private final List<Operation> ioOperations = new ArrayList<>();
    private final List<Operation> yieldOperations = new ArrayList<>();
    private final Map<Integer, GraalProcess> timerOwners = new HashMap<>();
    private final Map<Integer, ExitStatus> exited = new HashMap<>();
    private boolean gateOpen;
    private volatile boolean closed;
    private @Nullable String failure;
    private boolean started;
    private GraalProcess.Sink rootOut;

    public GraalJSMachine(MachineEnvironment environment, InputStream bios) throws IOException {
        this(environment, new String(bios.readAllBytes(), StandardCharsets.UTF_8));
    }

    private GraalJSMachine(MachineEnvironment environment, String bios) {
        this.environment = environment;
        kernel = environment.kernel();
        this.bios = bios;
        name = Integer.toString(IDS.incrementAndGet());
        watchdog = new Watchdog(kernel);
        rootOut = new LogSink(name);
        for (var api : environment.apis()) {
            var moduleName = api.getModuleName();
            if (moduleName != null) apis.put(moduleName, api);
            for (var alias : api.getNames()) apis.putIfAbsent(alias, api);
        }
        // Fail early (in the factory) if GraalJS cannot start.
        GraalEngine.engine();
    }

    /** A machine that boots the GraalJS bios (the ROM's bios needs Rhino until Phase 18.5). */
    public static GraalJSMachine withOwnBios(MachineEnvironment environment) {
        return new GraalJSMachine(environment, GraalProcess.loadSource(BIOS_RESOURCE, "bios.js").getCharacters().toString());
    }

    // ── IMachine ────────────────────────────────────────────────────────────────────

    @Override
    public boolean ownsThreads() {
        return true;
    }

    @Override
    public MachineResult handleEvent(@Nullable String eventName, @Nullable Object @Nullable [] arguments) {
        if (closed) return MachineResult.OK;
        if (!started) {
            started = true;
            GraalWatchdog.register(this);
            var root = new GraalProcess(this, Kernel.ROOT, Kernel.ROOT, null, List.of("bios"), "/", Map.of(), rootSink(), rootSink());
            locked(() -> processes.put(Kernel.ROOT, root));
            root.start();
        } else if (eventName != null) {
            route(eventName, arguments == null ? new Object[0] : arguments);
        }
        return runSlice();
    }

    private void route(String event, @Nullable Object[] arguments) {
        kernel.routeInput(event, arguments);
        var full = new Object[arguments.length + 1];
        full[0] = event;
        System.arraycopy(arguments, 0, full, 1, arguments.length);

        var io = new ArrayList<Operation>();
        lock.lock();
        try {
            for (var operation : yieldOperations) complete(operation, null);
            yieldOperations.clear();
            if ("timer".equals(event) && arguments.length >= 1 && arguments[0] instanceof Number number) {
                var operation = timerOperations.remove(number.intValue());
                if (operation != null) complete(operation, null);
                var owner = timerOwners.remove(number.intValue());
                if (owner != null) owner.queueLocked(new GraalProcess.Timer(number.intValue()));
            }
            takeIo(event, io);
            if (!TICK_EVENT.equals(event)) {
                for (var process : processes.values()) {
                    if (process.listensTo(event)) process.queueLocked(new GraalProcess.Event(event, java.util.Arrays.asList(arguments)));
                }
            }
            changed.signalAll();
        } finally {
            lock.unlock();
        }
        for (var operation : io) resumeIo(operation, full);
    }

    /** Take the IO operations waiting for {@code event} (under the lock). */
    private void takeIo(String event, List<Operation> out) {
        for (Iterator<Operation> it = ioOperations.iterator(); it.hasNext(); ) {
            var operation = it.next();
            var filter = filterOf(operation.result);
            if (filter == null ? !EXIT_EVENT.equals(event) : filter.equals(event)) {
                out.add(operation);
                it.remove();
            }
        }
    }

    private static @Nullable String filterOf(MethodResult result) {
        var values = result.getResult();
        return values != null && values.length > 0 && values[0] instanceof String filter ? filter : null;
    }

    /** Run an IO operation's callback with the event (without the lock), then park or complete it. */
    private void resumeIo(Operation operation, Object[] event) {
        var callback = operation.result.getCallback();
        try {
            var next = callback == null ? MethodResult.of() : callback.resume(event);
            if (next.getDestination() != null) {
                operation.result = next;
                register(operation);
            } else {
                locked(() -> complete(operation, next.getResult()));
            }
        } catch (ScriptException e) {
            locked(() -> fail(operation, e));
        } catch (RuntimeException e) {
            LOG.error("Unexpected exception in native callback", e);
            locked(() -> fail(operation, new ScriptException(GraalBridge.INTERNAL_ERROR_MESSAGE)));
        }
    }

    /** Run processes until every one is quiescent or the slice is used up. */
    private MachineResult runSlice() {
        boolean tick;
        lock.lock();
        try {
            gateOpen = true;
            changed.signalAll();
            var deadline = System.nanoTime() + SLICE_NANOS;
            var busy = false;
            while (failure == null && !closed && !quiescent()) {
                if (environment.timeout().isPaused() || System.nanoTime() - deadline >= 0) {
                    busy = true;
                    break;
                }
                try {
                    changed.await(5, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            gateOpen = false;
            tick = busy || !yieldOperations.isEmpty() || processes.values().stream().anyMatch(GraalProcess::hasWork);
        } finally {
            lock.unlock();
        }

        var failure = withLock(() -> this.failure);
        if (failure != null) {
            close();
            return MachineResult.error(failure);
        }
        if (tick && !closed) environment.scheduleTick().run();
        return MachineResult.OK;
    }

    private boolean quiescent() {
        for (var process : processes.values()) {
            if (!process.quiescent(gateOpen)) return false;
        }
        return true;
    }

    @Override
    public void printExecutionState(StringBuilder out) {
        lock.lock();
        try {
            out.append("GraalJS machine ").append(name).append(closed ? " (closed)" : "").append('\n');
            for (var process : processes.values()) out.append("  ").append(process.describeState()).append('\n');
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void close() {
        List<GraalProcess> all;
        lock.lock();
        try {
            if (closed) return;
            closed = true;
            all = new ArrayList<>(processes.values());
            changed.signalAll();
        } finally {
            lock.unlock();
        }
        GraalWatchdog.unregister(this);
        for (var process : all) process.closeNow();
    }

    // ── Operations ──────────────────────────────────────────────────────────────────

    /** A host operation in flight: a blocking call ({@code id} -1) or a {@code /promises} call. */
    static final class Operation {
        final GraalProcess process;
        final int id;
        MethodResult result;
        boolean done;
        @Nullable Object @Nullable [] values;
        @Nullable ScriptException error;

        Operation(GraalProcess process, MethodResult result, int id) {
            this.process = process;
            this.result = result;
            this.id = id;
        }
    }

    /** Park an operation in the bucket its result names: the timer, the event filter, or the next tick. */
    void register(Operation operation) {
        lock.lock();
        try {
            if (closed) return;
            var result = operation.result;
            switch (Objects.requireNonNull(result.getDestination())) {
                case TIMER -> {
                    var values = result.getResult();
                    var id = values != null && values.length > 0 && values[0] instanceof Number n ? n.intValue() : -1;
                    timerOperations.put(id, operation);
                }
                case YIELD -> {
                    yieldOperations.add(operation);
                }
                case IO -> {
                    // A waitpid for a process that ended already.
                    if (result.getCallback() instanceof WaitCallback wait && exited.containsKey(wait.pid)) {
                        complete(operation, new Object[]{ exited.remove(wait.pid) });
                    } else {
                        ioOperations.add(operation);
                    }
                }
            }
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    void unregister(Operation operation) {
        locked(() -> {
            timerOperations.values().remove(operation);
            ioOperations.remove(operation);
            yieldOperations.remove(operation);
        });
    }

    /** Complete an operation (under the lock): wake its blocked caller, or settle its promise. */
    private void complete(Operation operation, @Nullable Object @Nullable [] values) {
        operation.values = values;
        finish(operation);
    }

    private void fail(Operation operation, ScriptException error) {
        operation.error = error;
        finish(operation);
    }

    private void finish(Operation operation) {
        operation.done = true;
        if (operation.id >= 0) operation.process.queueLocked(new GraalProcess.Settle(operation));
        changed.signalAll();
    }

    // ── Processes ───────────────────────────────────────────────────────────────────

    /** The exit status {@code waitpid} returns. */
    public record ExitStatus(int code, @Nullable String signal) {
    }

    /**
     * A process ended: its {@code waitpid} callers are woken, then it leaves the kernel and the table. It counts as
     * running until the end, so {@link #handleEvent} does not return before its parent got the news.
     */
    void ended(GraalProcess process, int code, dev.averagewebdev.ccrhino.core.kernel.@Nullable Signal signal) {
        var status = new ExitStatus(code, signal == null ? null : signal.name());
        var waiting = new ArrayList<Operation>();
        if (!process.isRoot()) {
            locked(() -> {
                exited.put(process.pid, status);
                takeIo(EXIT_EVENT, waiting);
            });
            kernel.exit(process.pid);
            for (var operation : waiting) resumeIo(operation, new Object[]{ EXIT_EVENT, process.pid });
        }
        locked(() -> {
            processes.remove(process.pid);
            timerOperations.values().removeIf(operation -> operation.process == process);
            ioOperations.removeIf(operation -> operation.process == process);
            yieldOperations.removeIf(operation -> operation.process == process);
            timerOwners.values().removeIf(owner -> owner == process);
            process.state = GraalProcess.State.ENDED;
            changed.signalAll();
        });
        if (process.isRoot() && !closed) fail("The bios ended");
    }

    /** {@code waitpid}'s callback: done once {@link #pid} ended. */
    private final class WaitCallback implements ICallback {
        final int pid;

        WaitCallback(int pid) {
            this.pid = pid;
        }

        @Override
        public MethodResult resume(@Nullable Object[] args) {
            if (args.length >= 2 && args[1] instanceof Integer ended && ended == pid) {
                var status = withLock(() -> exited.remove(pid));
                return MethodResult.of(status);
            }
            return MethodResult.pullEventRaw(EXIT_EVENT, this);
        }
    }

    /** Start {@code program} as a new process, a child of {@code parent}. */
    int spawn(GraalProcess parent, String program, List<String> argv, String cwd, Map<String, String> environment,
              boolean newSession, boolean group, @Nullable Integer pgid,
              GraalProcess.Sink out, GraalProcess.Sink err) {
        var pid = kernel.spawn(parent.pid, new Kernel.Spawn(argv, cwd, newSession, null, group, pgid, null));
        kernel.start(pid);
        var process = new GraalProcess(this, pid, parent.pid, program, argv, cwd, environment, out, err);
        locked(() -> processes.put(pid, process));
        process.start();
        return pid;
    }

    /** {@code system.emit} to the listeners of other processes: each gets the converted arguments as an event. */
    boolean emitOthers(GraalProcess from, String event, @Nullable Object[] arguments) {
        return withLock(() -> {
            var any = false;
            for (var process : processes.values()) {
                if (process == from || !process.listensTo(event)) continue;
                process.queueLocked(new GraalProcess.Event(event, java.util.Arrays.asList(arguments)));
                any = true;
            }
            if (any) changed.signalAll();
            return any;
        });
    }

    void ownTimer(int ccId, GraalProcess process) {
        locked(() -> timerOwners.put(ccId, process));
    }

    void disownTimer(int ccId) {
        locked(() -> timerOwners.remove(ccId));
    }

    /** The computer cannot go on (the root failed): {@link #handleEvent} reports {@code message} and closes. */
    void fail(String message) {
        locked(() -> {
            if (failure == null) failure = message;
            changed.signalAll();
        });
    }

    // ── The kernel module (internal/kernel) ─────────────────────────────────────────

    /** The engine's own native modules besides the computer's APIs. */
    @Nullable Map<String, ApiMethod> engineModule(String module, GraalProcess process) {
        if (!KERNEL_MODULE.equals(module)) return null;
        return GraalKernelModule.build(this, process);
    }

    boolean isNativeModule(String id) {
        var base = id.endsWith(PROMISES_SUFFIX) ? id.substring(0, id.length() - PROMISES_SUFFIX.length()) : id;
        return apis.containsKey(base) || KERNEL_MODULE.equals(base) || BABEL_HELPERS.equals(id);
    }

    MethodResult waitpid(int pid) throws ScriptException {
        var status = withLock(() -> exited.remove(pid));
        if (status != null) return MethodResult.of(status);
        if (kernel.lookup(pid) == null) throw new ScriptException("waitpid ECHILD", Map.of("code", "ECHILD"));
        return MethodResult.pullEventRaw(EXIT_EVENT, new WaitCallback(pid));
    }

    /** Send the root's output to {@code sink} (the GraalJS bios's console). */
    void setRootOutput(GraalProcess.Sink sink) {
        locked(() -> rootOut = sink);
    }

    private GraalProcess.Sink rootSink() {
        return text -> withLock(() -> rootOut).write(text);
    }

    // ── Locking ─────────────────────────────────────────────────────────────────────

    /** One step of a wait under the lock: done with a value, or wait for a change. */
    record Await<T>(boolean done, @Nullable T value) {
        static <T> Await<T> done(@Nullable T value) {
            return new Await<>(true, value);
        }

        static <T> Await<T> waiting() {
            return new Await<>(false, null);
        }
    }

    /** Repeat {@code step} under the lock, waiting for a change in between, until it is done. */
    <T> @Nullable T awaitLocked(Supplier<Await<T>> step) {
        lock.lock();
        try {
            while (true) {
                var result = step.get();
                if (result.done()) return result.value();
                changed.signalAll();
                changed.awaitUninterruptibly();
            }
        } finally {
            lock.unlock();
        }
    }

    /** {@link #awaitLocked}, but an interrupt ends the wait. @return Whether {@code step} finished. */
    boolean awaitInterruptibly(Supplier<Await<?>> step) {
        lock.lock();
        try {
            while (true) {
                if (step.get().done()) return true;
                changed.signalAll();
                try {
                    changed.await();
                } catch (InterruptedException e) {
                    return false;
                }
            }
        } finally {
            lock.unlock();
        }
    }

    <T> T withLock(Supplier<T> action) {
        lock.lock();
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    void locked(Runnable action) {
        lock.lock();
        try {
            action.run();
        } finally {
            lock.unlock();
        }
    }

    void signalAll() {
        locked(changed::signalAll);
    }

    // ── Accessors ───────────────────────────────────────────────────────────────────

    String name() {
        return name;
    }

    String bios() {
        return bios;
    }

    Kernel kernel() {
        return kernel;
    }

    Watchdog watchdog() {
        return watchdog;
    }

    HeapGuard heapGuard() {
        return HeapGuard.instance();
    }

    MachineTimers timers() {
        return environment.timers();
    }

    IContext context() {
        return environment.context();
    }

    MethodSupplier<ApiMethod> methods() {
        return environment.apiMethods();
    }

    @Nullable FileSystem fileSystem() {
        return environment.fileSystem();
    }

    @Nullable IComputerAPI api(String name) {
        return apis.get(name);
    }

    boolean isClosed() {
        return closed;
    }

    /** Whether the gate is open (under the lock). */
    boolean gateOpen() {
        return gateOpen;
    }

    @Nullable GraalProcess process(int pid) {
        return withLock(() -> processes.get(pid));
    }

    List<GraalProcess> processes() {
        return withLock(() -> List.copyOf(processes.values()));
    }

    /** What the root process writes, until the bios gives it a console: the log. */
    private static final class LogSink implements GraalProcess.Sink {
        private final String machine;
        private final StringBuilder line = new StringBuilder();

        LogSink(String machine) {
            this.machine = machine;
        }

        @Override
        public synchronized void write(String text) {
            for (var i = 0; i < text.length(); i++) {
                var c = text.charAt(i);
                if (c == '\n') {
                    LOG.info("GraalJS computer {}: {}", machine, line);
                    line.setLength(0);
                } else if (line.length() < 4096) {
                    line.append(c);
                }
            }
        }
    }
}
