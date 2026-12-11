// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

import dev.averagewebdev.ccpolyglot.api.filesystem.MountConstants;
import dev.averagewebdev.ccpolyglot.api.scripting.ICallback;
import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.IContext;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.KernelAPI;
import dev.averagewebdev.ccpolyglot.core.apis.tty.PipeHandle;
import dev.averagewebdev.ccpolyglot.core.apis.tty.TtyHandle;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystem;
import dev.averagewebdev.ccpolyglot.core.filesystem.FileSystemException;
import dev.averagewebdev.ccpolyglot.core.kernel.ChildStatus;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.Message;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessInfo;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.kernel.Watchdog;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProvider;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageProviders;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import dev.averagewebdev.ccpolyglot.core.machine.MachineResult;
import dev.averagewebdev.ccpolyglot.core.machine.MachineTimers;
import dev.averagewebdev.ccpolyglot.core.machine.StartRequest;
import dev.averagewebdev.ccpolyglot.core.machine.Stdio;
import dev.averagewebdev.ccpolyglot.core.methods.ApiMethod;
import dev.averagewebdev.ccpolyglot.core.methods.MethodSupplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * The host of one computer (Phase 18.2, language-neutral since 19.2): every process is a {@link HostProcess} on a
 * virtual thread, whose guest the computer's main language makes ({@link LanguageRuntime#newGuest}); pid 0 runs the
 * init the firmware chose, started through the language registry ({@link Kernel#startRoot}).
 * <p>
 * <strong>The computer thread lends its slot.</strong> {@link #handleEvent} routes the event (completes the host
 * operations parked for it, queues a task in every process that listens), opens the gate and waits until every process
 * is quiescent: idle in its loop, or parked in a host call that waits for an event. When the time slice is used up
 * ({@link TimeoutState#isPaused()}) or after half of {@link TimeoutState#TIMEOUT}, it closes the gate (no new task
 * starts), asks for a {@code cc:js-tick} and returns: the next event continues. A task already running finishes on its
 * own thread, bounded by the per-process watchdog ({@link HostWatchdog}).
 * <p>
 * Lock order: the kernel's lock, then the machine's ({@link #lock}); host callbacks ({@link ICallback#resume}) run
 * without the machine's lock.
 */
public final class HostMachine implements IMachine {
    private static final Logger LOG = LoggerFactory.getLogger(HostMachine.class);

    /** The message of an error that is the host's fault (logged), not the program's. */
    public static final String INTERNAL_MESSAGE = "Internal error in native method";
    /** The tick the machine asks for when work is left. */
    static final String TICK_EVENT = "cc:js-tick";
    /**
     * An internal event of a process whose child changed state (ended, stopped, continued): the statuses wait in its
     * queue ({@code internal/kernel.reap}). Names starting with {@code cc:} cannot be emitted by scripts.
     */
    static final String CHILD_EVENT = "cc:child";
    /** An internal event of a process that got a message ({@code internal/kernel.send}). */
    static final String MESSAGE_EVENT = "cc:message";
    /** The event of a pipe that became readable ({@code PipeHandle.notifyReadable}). */
    static final String PIPE_READABLE_EVENT = "pipe_readable";
    private static final long SLICE_NANOS = TimeoutState.TIMEOUT / 2;
    /**
     * How long the computer thread waits for a running task after the gate closed. A task that runs longer goes on
     * outside the computer's slot, bounded by the watchdog: waiting for it would hold the computer thread, so the next
     * event (Ctrl+C) could not reach the kernel before the watchdog ends the process.
     */
    private static final long RUNNING_WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
    private static final long QUIET_POLL_MS = 20;
    private static final AtomicInteger IDS = new AtomicInteger();

    private final MachineEnvironment environment;
    private final Kernel kernel;
    private final Kernel.Exec init;
    /** The runtime of the main language, which the root runs; it and the other languages' by id. */
    private final LanguageRuntime runtime;
    private final Map<String, LanguageRuntime> runtimes = new ConcurrentHashMap<>();
    private final String name;
    private final Map<String, IComputerAPI> apis = new HashMap<>();
    private final Watchdog watchdog;

    private final ReentrantLock lock = new ReentrantLock();
    /** What process threads wait on: work, the gate, an operation's completion. */
    private final Condition changed = lock.newCondition();
    /** What the computer thread waits on in {@link #runSlice}: a process became quiescent, or the machine failed. */
    private final Condition quiet = lock.newCondition();

    // Guarded by the lock.
    private final Map<Integer, HostProcess> processes = new TreeMap<>();
    private final Map<Integer, Operation> timerOperations = new HashMap<>();
    private final List<Operation> ioOperations = new ArrayList<>();
    private final List<Operation> yieldOperations = new ArrayList<>();
    private final Map<Integer, HostProcess> timerOwners = new HashMap<>();
    private boolean gateOpen;
    private volatile boolean closed;
    private @Nullable String failure;
    private boolean started;
    /** How often a process thread woke from a wait (tests: an idle computer must not spin). */
    private long wakeups;
    private HostProcess.Sink rootOut;

    /** The factory of host machines: what computers run on. */
    public static final IMachine.Factory FACTORY = new IMachine.Factory() {
        @Override
        public IMachine create(MachineEnvironment environment, Kernel.Exec init) throws MachineException {
            return new HostMachine(environment, init);
        }

        @Override
        public void warmUp() {
            for (var language : LanguageProviders.installed()) language.warmUp();
        }
    };

    /**
     * @param environment The computer's environment.
     * @param init        What the root process runs ({@link Kernel#startRoot}), when the machine first runs.
     * @throws MachineException If the main language's runtime cannot be created.
     */
    public HostMachine(MachineEnvironment environment, Kernel.Exec init) throws MachineException {
        this.environment = environment;
        kernel = environment.kernel();
        this.init = init;
        name = Integer.toString(IDS.incrementAndGet());
        watchdog = new Watchdog(kernel);
        kernel.setCaller(this::callerPid);
        kernel.addWatcher(new Kernel.ProcessWatcher() {
            @Override
            public void started(ProcessInfo process) {
                emitAll(PROCESS_START_EVENT, List.of(process));
            }

            @Override
            public void exited(ProcessInfo process, int code, @Nullable Signal signal, int releasedTty) {
                emitAll(PROCESS_END_EVENT, List.of(withState(process, "running"), (long) code));
                if (releasedTty >= 0) emitAll(TTY_RELEASED_EVENT, List.of((long) releasedTty));
            }
        });
        rootOut = new LogSink(name);
        for (var api : environment.apis()) {
            var moduleName = api.getModuleName();
            if (moduleName != null) apis.put(moduleName, api);
            for (var alias : api.getNames()) apis.putIfAbsent(alias, api);
        }
        apis.put(KernelAPI.NAME, new KernelAPI(this));
        // Made here, so that a language that cannot start fails in the factory.
        var main = kernel.languages().mainLanguage();
        runtime = main.create(environment);
        runtimes.put(main.id(), runtime);
    }

    // ── IMachine ────────────────────────────────────────────────────────────────────

    @Override
    public boolean ownsThreads() {
        return true;
    }

    @Override
    public MachineResult handleEvent(@Nullable String eventName, @Nullable Object @Nullable [] arguments) {
        // The machine runs now: a tick queued before is no longer needed to wake it (and one the computer dropped
        // must not block the next request). The slice asks again if work is left.
        tickQueued.set(false);
        if (closed) {
            // Closed by the watchdog or the heap guard: the computer learns why.
            var failure = withLock(() -> this.failure);
            return failure == null ? MachineResult.OK : MachineResult.error(failure);
        }
        if (!started) {
            started = true;
            HostWatchdog.register(this);
            try {
                kernel.startRoot(init);
            } catch (ScriptException e) {
                close();
                return MachineResult.error(Objects.requireNonNullElse(e.getMessage(), "Cannot start the init process"));
            }
        } else if (eventName != null) {
            route(eventName, arguments == null ? new Object[0] : arguments);
        }
        routePending();
        return runSlice();
    }

    /**
     * Route the events the computer queued meanwhile that need no processes to run in between, so that its bounded
     * queue does not overflow while processes keep producing them (see {@link MachineEnvironment#events()}). Input of a
     * TTY and everything after it stay queued: whom it reaches depends on what the processes did before.
     */
    private void routePending() {
        for (var event = environment.events().poll(HostMachine::batchable); event != null;
             event = environment.events().poll(HostMachine::batchable)) {
            route(event.name(), event.args() == null ? new Object[0] : event.args());
        }
    }

    /** Events of the process machinery itself: lifecycle, ticks and pipes between processes (not a TTY's input). */
    private static boolean batchable(MachineEnvironment.PendingEvent event) {
        return switch (event.name()) {
            case "process_start", "process_end", TICK_EVENT, "pipe_drain" -> true;
            case "pipe_data" -> event.args() == null || event.args().length < 3 || event.args()[2] == null;
            default -> false;
        };
    }

    /** Whether a {@value TICK_EVENT} was asked for since the machine last ran. */
    private final AtomicBoolean tickQueued = new AtomicBoolean();

    /**
     * Ask the computer for a {@value TICK_EVENT}, unless one is queued already: the
     * computer's queue is bounded, and a flood of ticks would make it drop real events, such as a TTY's input, whose
     * pipe then waits forever for its acknowledgement.
     */
    void requestTick() {
        if (tickQueued.compareAndSet(false, true)) environment.scheduleTick().run();
    }

    private void route(String event, @Nullable Object[] arguments) {
        kernel.routeInput(event, arguments);
        var full = new Object[arguments.length + 1];
        full[0] = event;
        System.arraycopy(arguments, 0, full, 1, arguments.length);
        var refused = refusedInput(event, arguments);

        var io = new ArrayList<Operation>();
        lock.lock();
        try {
            for (var operation : yieldOperations) complete(operation, null);
            yieldOperations.clear();
            if ("timer".equals(event) && arguments.length >= 1 && arguments[0] instanceof Number number) {
                var operation = timerOperations.remove(number.intValue());
                if (operation != null) complete(operation, null);
                var owner = timerOwners.remove(number.intValue());
                if (owner != null) owner.queueLocked(new HostProcess.Timer(number.intValue()));
            }
            takeIo(event, io);
            for (var operation : io) deliver(operation, full);
            ListValue values = null;
            for (var process : processes.values()) {
                // A process between starting an operation and parking it would miss the event that completes it.
                process.recordMissed(full);
                if (!TICK_EVENT.equals(event) && process.listensTo(event) && !refused.contains(process.pid)) {
                    // Converted once, for the first listener; every listener shares the immutable value.
                    if (values == null && (values = eventValues(event, java.util.Arrays.asList(arguments))) == null) break;
                    process.queueLocked(new HostProcess.Event(event, values));
                }
            }
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * The processes that must not get a TTY's input ({@code pipe_data} of a TTY's stdin): those outside its foreground
     * group now. Decided when the input arrives: a process blocked in the kernel (a shell waiting for its
     * foreground job) handles its queue later, when it may be in the foreground again.
     */
    private Set<Integer> refusedInput(String event, @Nullable Object[] arguments) {
        if (!"pipe_data".equals(event) || arguments.length < 3 || !(arguments[2] instanceof Number tty)) return Set.of();
        var refused = new HashSet<Integer>();
        for (var process : kernel.processes()) {
            if (!kernel.acceptsInput(tty.intValue(), process.pid())) refused.add(process.pid());
        }
        return refused;
    }

    /**
     * The arguments of a native event as one neutral value, shared by every process listening to it; {@code null}
     * (logged) if they cannot be converted, and the event is then dropped.
     */
    private static @Nullable ListValue eventValues(String event, List<@Nullable Object> arguments) {
        try {
            return (ListValue) ScriptValue.from(arguments);
        } catch (ScriptException e) {
            LOG.warn("Dropping event {}: its arguments cannot be converted ({})", event, e.getMessage());
            return null;
        }
    }

    /** Take the IO operations waiting for {@code event} (under the lock). */
    private void takeIo(String event, List<Operation> out) {
        for (Iterator<Operation> it = ioOperations.iterator(); it.hasNext(); ) {
            var operation = it.next();
            var filter = filterOf(operation.result);
            if (filter == null || filter.equals(event)) {
                out.add(operation);
                it.remove();
            }
        }
    }

    private static @Nullable String filterOf(MethodResult result) {
        var values = result.getResult();
        return values != null && values.length > 0 && values[0] instanceof String filter ? filter : null;
    }

    /**
     * Hand an IO operation its event (under the lock). The operation's callback runs on its process's thread, holding
     * the permit, so it never runs next to the process's own calls into the same API object: a parked call runs it in
     * {@link HostProcess#park}, a {@code /promises} call in a task of the loop.
     */
    private void deliver(Operation operation, Object[] event) {
        operation.event = event;
        if (operation.id >= 0) operation.process.queueLocked(new HostProcess.Resume(operation));
        changed.signalAll();
    }

    /** Run an IO operation's callback with its event (on the process's thread, without the lock): park it again or complete it. */
    void resumeIo(Operation operation) {
        var event = withLock(() -> {
            var taken = operation.event;
            operation.event = null;
            return taken;
        });
        if (event == null) return;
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
            locked(() -> fail(operation, new ScriptException(NativeError.INTERNAL)));
        }
    }

    /**
     * Run processes until every one is quiescent or the slice is used up. Then the gate closes, and the computer thread
     * still waits briefly for a task that is running, so that a task overrunning the slice a little is still accounted
     * to it.
     */
    private MachineResult runSlice() {
        boolean tick;
        lock.lock();
        try {
            gateOpen = true;
            changed.signalAll();
            var deadline = System.nanoTime() + SLICE_NANOS;
            var busy = false;
            // Wait before looking at the clock, so that every slice lets the processes run a little (a computer that
            // is paused from the start still makes progress).
            while (failure == null && !closed && !quiescent()) {
                if (!awaitQuiet()) break;
                if (quiescent()) break;
                // Events wait: end the slice, the next one routes them all.
                if (environment.events().next(HostMachine::batchable)) break;
                if (environment.timeout().isPaused() || System.nanoTime() - deadline >= 0) {
                    busy = true;
                    break;
                }
            }
            gateOpen = false;
            var limit = System.nanoTime() + RUNNING_WAIT_NANOS;
            while (failure == null && !closed && anyRunning() && System.nanoTime() - limit < 0) {
                if (!awaitQuiet()) break;
            }
            tick = busy || !yieldOperations.isEmpty() || processes.values().stream().anyMatch(HostProcess::hasWork);
        } finally {
            lock.unlock();
        }

        var failure = withLock(() -> this.failure);
        if (failure != null) {
            close();
            return MachineResult.error(failure);
        }
        if (tick && !closed) requestTick();
        return MachineResult.OK;
    }

    private boolean quiescent() {
        for (var process : processes.values()) {
            if (!process.quiescent(gateOpen)) return false;
        }
        return true;
    }

    private boolean anyRunning() {
        for (var process : processes.values()) {
            if (process.running()) return true;
        }
        return false;
    }

    /** Wait (under the lock) for a process to become quiescent; polls, as a task ending is not always signalled. */
    @SuppressWarnings("WaitNotInLoop") // the callers loop
    private boolean awaitQuiet() {
        try {
            quiet.await(QUIET_POLL_MS, TimeUnit.MILLISECONDS);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public void printExecutionState(StringBuilder out) {
        lock.lock();
        try {
            out.append("Machine ").append(name).append(closed ? " (closed)" : "").append('\n');
            for (var process : processes.values()) out.append("  ").append(process.describeState()).append('\n');
        } finally {
            lock.unlock();
        }
    }

    /**
     * Close the machine: every process ends without running more of its code. Does not wait for them (the watchdog and
     * the heap guard call this for every computer from one thread).
     */
    @Override
    public void close() {
        List<HostProcess> all;
        lock.lock();
        try {
            if (closed) return;
            closed = true;
            all = new ArrayList<>(processes.values());
            changed.signalAll();
            quiet.signalAll();
        } finally {
            lock.unlock();
        }
        HostWatchdog.unregister(this);
        for (var process : all) process.close();
    }

    // ── Operations ──────────────────────────────────────────────────────────────────

    /** A host operation in flight: a blocking call ({@code id} -1) or a {@code /promises} call. */
    public static final class Operation {
        final HostProcess process;
        final int id;
        MethodResult result;
        boolean done;
        /** The event for its callback, waiting to be run on the process's thread ({@link #resumeIo}). */
        @Nullable Object @Nullable [] event;
        @Nullable Object @Nullable [] values;
        @Nullable ScriptException error;

        Operation(HostProcess process, MethodResult result, int id) {
            this.process = process;
            this.result = result;
            this.id = id;
        }

        /** The id of a {@code /promises} call, which the guest's promise is settled by. */
        public int id() {
            return id;
        }

        /** What it completed with, once done. */
        public @Nullable Object @Nullable [] values() {
            return values;
        }

        /** What it failed with, once done. */
        public @Nullable ScriptException error() {
            return error;
        }
    }

    /**
     * Park an operation in the bucket its result names: the timer, the event filter, or the next tick. An event that
     * arrived since its process started the operation completes it at once.
     */
    void register(Operation operation) {
        lock.lock();
        try {
            if (closed) return;
            var result = operation.result;
            switch (Objects.requireNonNull(result.getDestination())) {
                case TIMER -> {
                    var values = result.getResult();
                    var id = values != null && values.length > 0 && values[0] instanceof Number n ? n.intValue() : -1;
                    if (operation.process.takeMissed(event -> "timer".equals(event[0]) && event.length >= 2
                        && event[1] instanceof Number n && n.intValue() == id) != null) {
                        complete(operation, null);
                    } else {
                        timerOperations.put(id, operation);
                    }
                }
                case YIELD -> {
                    yieldOperations.add(operation);
                }
                case IO -> {
                    var filter = filterOf(result);
                    Object[] missed;
                    MethodResult ready;
                    if (result.getCallback() instanceof OwnWait wait && (ready = wait.readyLocked()) != null) {
                        // What it waits for (a child's status, a message) is there already.
                        complete(operation, ready.getResult());
                    } else if ((missed = operation.process.takeMissed(event -> filter == null || filter.equals(event[0]))) != null) {
                        deliver(operation, missed);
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
        if (operation.id >= 0) operation.process.queueLocked(new HostProcess.Settle(operation));
        changed.signalAll();
    }

    // ── Processes ───────────────────────────────────────────────────────────────────

    /** The exit status {@code waitpid} returns. */
    public record ExitStatus(int code, @Nullable String signal) {
    }

    /**
     * A process ended: the kernel learns how (and tells its parent), then it leaves the table. It counts as running
     * until the end, so {@link #handleEvent} does not return before its parent got the news.
     */
    void ended(HostProcess process, int code, @Nullable Signal signal) {
        if (!process.isRoot()) kernel.exited(process.pid, code, signal);
        locked(() -> {
            processes.remove(process.pid);
            timerOperations.values().removeIf(operation -> operation.process == process);
            ioOperations.removeIf(operation -> operation.process == process);
            yieldOperations.removeIf(operation -> operation.process == process);
            timerOwners.values().removeIf(owner -> owner == process);
            process.state = HostProcess.State.ENDED;
            changed.signalAll();
            quiet.signalAll();
        });
        if (process.isRoot() && !closed) fail("The init process ended");
    }

    private static ProcessInfo withState(ProcessInfo info, String state) {
        return new ProcessInfo(info.pid(), info.ppid(), info.pgid(), info.sid(),
            info.argv(), info.cwd(), info.tty(), info.startTime(), state, info.service());
    }

    /**
     * The kernel put something into {@code process}'s inbox (its lock is held): wake the waits of {@code process} for
     * it, and its listener, with a tick if the gate is closed.
     */
    void notified(HostProcess process, ProcessRuntime.Notice notice) {
        var kind = notice == ProcessRuntime.Notice.MESSAGE ? OwnWait.Kind.MESSAGE : OwnWait.Kind.CHILD;
        var event = notice == ProcessRuntime.Notice.MESSAGE ? MESSAGE_EVENT : CHILD_EVENT;
        if (withLock(() -> process.state != HostProcess.State.ENDED && wake(process, kind, event))) requestTick();
    }

    /** Wake {@code process}'s waits of {@code kind} and queue {@code event} for its listener (under the lock). */
    private boolean wake(HostProcess process, OwnWait.Kind kind, String event) {
        var woken = false;
        for (var it = ioOperations.iterator(); it.hasNext(); ) {
            var operation = it.next();
            // A child's status is also what a waitpid (EXIT) waits for.
            if (operation.process == process && operation.result.getCallback() instanceof OwnWait wait
                && (wait.kind == kind || kind == OwnWait.Kind.CHILD && wait.kind == OwnWait.Kind.EXIT)) {
                it.remove();
                deliver(operation, new Object[]{ event });
                woken = true;
            }
        }
        if (process.listensTo(event)) {
            process.queueLocked(new HostProcess.Event(event, ListValue.EMPTY));
            woken = true;
        }
        changed.signalAll();
        return woken && !gateOpen && !closed;
    }

    /**
     * A host call of {@code process} waiting for its own children or mailbox: {@link Kind#CHILD} returns the statuses
     * it had not reaped (also, with {@code pipes}, an empty list once one of those pipes is readable), {@link Kind#EXIT}
     * the exit status of {@code pid} ({@code waitpid}), {@link Kind#MESSAGE} the next message.
     */
    final class OwnWait implements ICallback {
        enum Kind { CHILD, EXIT, MESSAGE }

        final HostProcess process;
        final Kind kind;
        private final int pid;
        private final java.util.Set<Integer> pipes;

        OwnWait(HostProcess process, Kind kind, int pid, java.util.Set<Integer> pipes) {
            this.process = process;
            this.kind = kind;
            this.pid = pid;
            this.pipes = pipes;
        }

        /** Whether a caught signal may interrupt the wait (EINTR): not for {@code waitpid}. */
        boolean interruptible() {
            return kind != Kind.EXIT;
        }

        MethodResult park() {
            var event = kind == Kind.MESSAGE ? MESSAGE_EVENT : CHILD_EVENT;
            return MethodResult.pullEventRaw(pipes.isEmpty() ? event : null, this);
        }

        /** The result if what it waits for is there (under the lock), else {@code null}. */
        @Nullable MethodResult readyLocked() {
            var inbox = process.inbox();
            switch (kind) {
                case CHILD -> {
                    var taken = inbox.takeStatuses();
                    return taken.isEmpty() ? null : MethodResult.of(taken);
                }
                case EXIT -> {
                    var status = inbox.takeExit(pid);
                    return status == null ? null : MethodResult.of(new ExitStatus(status.code(), status.signal()));
                }
                case MESSAGE -> {
                    var message = inbox.poll();
                    return message == null ? null : MethodResult.of(message);
                }
            }
            return null;
        }

        @Override
        public MethodResult resume(@Nullable Object[] args) {
            var ready = withLock(this::readyLocked);
            if (ready != null) return ready;
            if (args.length >= 2 && PIPE_READABLE_EVENT.equals(args[0]) && args[1] instanceof Number id && pipes.contains(id.intValue())) {
                return MethodResult.of(List.of());
            }
            if (kind == Kind.EXIT && kernel.lookup(pid) == null) return MethodResult.of((Object) null);
            return park();
        }
    }

    @Override
    public LanguageRuntime runtime(LanguageProvider language) throws MachineException {
        var found = runtimes.get(language.id());
        if (found != null) return found;
        synchronized (runtimes) {
            found = runtimes.get(language.id());
            if (found == null) runtimes.put(language.id(), found = language.create(environment));
            return found;
        }
    }

    @Override
    public @Nullable String firstLine(String path) {
        var fileSystem = fileSystem();
        return fileSystem == null ? null : fileSystem.firstLine(path, FIRST_LINE_LIMIT);
    }


    /** The host machine running the processes of {@code kernel}'s computer (for the runtimes on it). */
    public static HostMachine of(Kernel kernel) {
        if (kernel.machine() instanceof HostMachine machine) return machine;
        throw new IllegalStateException("The computer does not run on a host machine");
    }

    /**
     * Start the process the kernel started for {@code request} ({@link Kernel#start(int, Kernel.Exec)}) on this machine:
     * a thread of its own and a guest of {@code language}, which runs {@code main} (the program, or a launcher of the
     * language that runs it).
     */
    public ProcessRuntime start(StartRequest request, LanguageRuntime language, String main) {
        var pid = request.pid();
        var created = Objects.requireNonNull(kernel.process(pid), "the kernel has not started the process");
        var root = pid == Kernel.ROOT;
        var process = new HostProcess(this, language, pid, created.ppid(), main, request.argv(), request.cwd(),
            request.environment(), root ? rootSink() : sink(pid, request.stdout(), false),
            root ? rootSink() : sink(pid, request.stderr(), true));
        // Started from outside a slice (by a runtime off the host, or a test), it needs a slice to run in. The root is
        // started by handleEvent, whose slice follows at once.
        var outside = withLock(() -> {
            processes.put(pid, process);
            return !root && !gateOpen && !closed;
        });
        process.start();
        if (outside) requestTick();
        return process;
    }

    /** Where the runtime itself writes a process's output or errors (its program has streams of its own). */
    private HostProcess.Sink sink(int pid, Stdio stream, boolean error) {
        return switch (stream) {
            case Stdio.Tty tty -> kernel.stream(pid, tty) instanceof TtyHandle handle
                ? sink(error ? handle.getStderr() : handle.getStdout()) : HostProcess.Sink.NONE;
            case Stdio.Pipe pipe -> kernel.stream(pid, pipe) instanceof PipeHandle handle ? sink(handle) : HostProcess.Sink.NONE;
            case Stdio.File file when file.mode() != Stdio.FileMode.READ -> text -> append(file.path(), text);
            default -> HostProcess.Sink.NONE;
        };
    }

    /** A full pipe would block: the text is dropped instead (the programs' own streams have back-pressure). */
    private static HostProcess.Sink sink(PipeHandle pipe) {
        return pipe::write;
    }

    private void append(String path, String text) {
        var fileSystem = fileSystem();
        if (fileSystem == null) return;
        try (var file = fileSystem.openForWrite(path, MountConstants.APPEND_OPTIONS)) {
            file.get().write(ByteBuffer.wrap(text.getBytes(StandardCharsets.UTF_8)));
        } catch (FileSystemException | IOException e) {
            LOG.debug("Writing to {} failed", path, e);
        }
    }

    /** The events the machine emits itself, to every process listening. */
    static final String PROCESS_START_EVENT = "process_start";
    static final String PROCESS_END_EVENT = "process_end";
    static final String TTY_RELEASED_EVENT = "tty_released";

    /** Queue {@code event} for every process listening to it. */
    private void emitAll(String event, List<@Nullable Object> arguments) {
        var tick = withLock(() -> {
            var any = false;
            ListValue values = null;
            for (var process : processes.values()) {
                if (process.state == HostProcess.State.ENDED || !process.listensTo(event)) continue;
                if (values == null && (values = eventValues(event, arguments)) == null) break;
                process.queueLocked(new HostProcess.Event(event, values));
                any = true;
            }
            if (any) changed.signalAll();
            return any && !gateOpen && !closed;
        });
        if (tick) requestTick();
    }

    // ── Children and messages (internal/kernel) ─────────────────────────────────────

    /** The statuses of {@code process}'s children it has not reaped yet; they are taken. */
    public List<ChildStatus> reap(HostProcess process) {
        return process.inbox().takeStatuses();
    }

    /**
     * Wait until a child of {@code process} changes state (the statuses, taken), or, with {@code pipes}, one of those
     * pipes became readable (an empty list); {@code null} when a signal the process catches interrupted the wait.
     */
    public MethodResult waitChild(HostProcess process, java.util.Set<Integer> pipes) {
        var wait = new OwnWait(process, OwnWait.Kind.CHILD, -1, pipes);
        var ready = withLock(wait::readyLocked);
        return ready != null ? ready : wait.park();
    }

    /** Send {@code data} to the process {@code pid}'s inbox. */
    public void send(HostProcess from, int pid, ScriptValue data) throws ScriptException {
        switch (kernel.send(from.pid, pid, data)) {
            case SENT -> {
            }
            case NO_PROCESS -> throw new ScriptException("send ESRCH: no such process", Map.of("code", "ESRCH"));
            case FULL -> throw new ScriptException("send EAGAIN: the mailbox is full", Map.of("code", "EAGAIN"));
        }
    }

    /** The next message of {@code process}, without waiting; {@code null} if there is none. */
    public @Nullable Message tryReceive(HostProcess process) {
        return process.inbox().poll();
    }

    /** Wait for the next message of {@code process} ({@code null} when a caught signal interrupted the wait). */
    public MethodResult receive(HostProcess process) {
        var wait = new OwnWait(process, OwnWait.Kind.MESSAGE, -1, java.util.Set.of());
        var ready = withLock(wait::readyLocked);
        return ready != null ? ready : wait.park();
    }

    /** Whether a process other than {@code from} listens to {@code event}. */
    boolean othersListen(HostProcess from, String event) {
        return withLock(() -> {
            for (var process : processes.values()) {
                if (process != from && process.listensTo(event)) return true;
            }
            return false;
        });
    }

    /** {@code system.emit} to the listeners of other processes: they share the arguments, one immutable value. */
    boolean emitOthers(HostProcess from, String event, ScriptValue[] arguments) {
        var values = ListValue.of(arguments);
        return withLock(() -> {
            var any = false;
            for (var process : processes.values()) {
                if (process == from || !process.listensTo(event)) continue;
                process.queueLocked(new HostProcess.Event(event, values));
                any = true;
            }
            if (any) changed.signalAll();
            return any;
        });
    }

    void ownTimer(int ccId, HostProcess process) {
        locked(() -> timerOwners.put(ccId, process));
    }

    void disownTimer(int ccId) {
        locked(() -> timerOwners.remove(ccId));
    }

    /**
     * The computer cannot go on (the root failed): {@link #handleEvent} reports {@code message} and closes. A tick is
     * asked for, so that happens also when it failed between events.
     */
    void fail(String message) {
        var first = withLock(() -> {
            var isFirst = failure == null;
            if (isFirst) failure = message;
            changed.signalAll();
            quiet.signalAll();
            return isFirst;
        });
        if (first) requestTick();
    }

    // ── Kernel operations ───────────────────────────────────────────────────────────

    /** {@code waitpid(pid)} of {@code caller}: only its own children ({@code ECHILD} otherwise). */
    public MethodResult waitpid(HostProcess caller, int pid) throws ScriptException {
        var wait = new OwnWait(caller, OwnWait.Kind.EXIT, pid, java.util.Set.of());
        var ready = withLock(wait::readyLocked);
        if (ready != null) return ready;
        var child = kernel.lookup(pid);
        if (child == null || child.ppid() != caller.pid) throw new ScriptException("waitpid ECHILD", Map.of("code", "ECHILD"));
        return wait.park();
    }

    /** Send the root's output to {@code sink} (init's console). */
    public void setRootOutput(HostProcess.Sink sink) {
        locked(() -> rootOut = sink);
    }

    private HostProcess.Sink rootSink() {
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
                // The process may have become quiescent: that wakes the computer thread only, never other processes
                // (which would wake each other for ever).
                quiet.signalAll();
                changed.awaitUninterruptibly();
                wakeups++;
            }
        } finally {
            lock.unlock();
        }
    }

    /** Wait under the lock until {@code ready} holds, at most {@code nanos}. @return Whether it holds. */
    boolean awaitUntil(BooleanSupplier ready, long nanos) {
        lock.lock();
        try {
            var remaining = nanos;
            while (!ready.getAsBoolean()) {
                if (remaining <= 0) return false;
                quiet.signalAll();
                try {
                    remaining = changed.awaitNanos(remaining);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return ready.getAsBoolean();
                }
                wakeups++;
            }
            return true;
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
                quiet.signalAll();
                try {
                    changed.await();
                    wakeups++;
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
        locked(() -> {
            changed.signalAll();
            quiet.signalAll();
        });
    }

    // ── Accessors ───────────────────────────────────────────────────────────────────

    public String name() {
        return name;
    }

    public Kernel kernel() {
        return kernel;
    }

    /**
     * The process calling a native function: the one whose thread this is. Other threads (the computer thread, the
     * server's main thread) run the host's own code, which counts as the root.
     */
    /** The process calling a native method of this machine ({@link Kernel#caller()}). */
    public HostProcess caller() {
        var process = process(kernel.caller());
        if (process == null) throw new IllegalStateException("No process of machine " + name + " is calling");
        return process;
    }

    private int callerPid() {
        var process = HostProcess.current();
        return process != null && process.machine == this ? process.pid : Kernel.ROOT;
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

    public IContext context() {
        return environment.context();
    }

    public MethodSupplier<ApiMethod> methods() {
        return environment.apiMethods();
    }

    public @Nullable FileSystem fileSystem() {
        return environment.fileSystem();
    }

    public @Nullable IComputerAPI api(String name) {
        return apis.get(name);
    }

    /** The names of the native modules this computer has. */
    public java.util.Set<String> apiNames() {
        return java.util.Set.copyOf(apis.keySet());
    }

    boolean isClosed() {
        return closed;
    }

    long wakeups() {
        return withLock(() -> wakeups);
    }

    /** Whether the gate is open (under the lock). */
    boolean gateOpen() {
        return gateOpen;
    }

    @Nullable HostProcess process(int pid) {
        return withLock(() -> processes.get(pid));
    }

    List<HostProcess> processes() {
        return withLock(() -> List.copyOf(processes.values()));
    }

    /** What the root process writes, until init gives it a console: the log. */
    private static final class LogSink implements HostProcess.Sink {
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
                    LOG.info("Computer {}: {}", machine, line);
                    line.setLength(0);
                } else if (line.length() < 4096) {
                    line.append(c);
                }
            }
        }
    }
}
