// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.IComputerAPI;
import dev.averagewebdev.ccrhino.api.scripting.IContext;
import dev.averagewebdev.ccrhino.api.scripting.ICallback;
import dev.averagewebdev.ccrhino.api.scripting.MethodResult;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.CoreConfig;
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
    /**
     * An internal event of a process whose child changed state (ended, stopped, continued): the statuses wait in its
     * queue ({@code internal/kernel.reap}). Names starting with {@code cc:} cannot be emitted by scripts.
     */
    static final String CHILD_EVENT = "cc:child";
    /** An internal event of a process that got a message ({@code internal/kernel.send}). */
    static final String MESSAGE_EVENT = "cc:message";
    /** The event of a pipe that became readable ({@code PipeHandle.notifyReadable}). */
    static final String PIPE_READABLE_EVENT = "pipe_readable";
    private static final String BIOS_RESOURCE = "/dev/averagewebdev/ccrhino/core/engine/graal/bios.js";
    private static final long SLICE_NANOS = TimeoutState.TIMEOUT / 2;
    /**
     * How long the computer thread waits for a running task after the gate closed. A task that runs longer goes on
     * outside the computer's slot, bounded by the watchdog: waiting for it would hold the computer thread, so the next
     * event (Ctrl+C) could not reach the kernel before the watchdog ends the process.
     */
    private static final long RUNNING_WAIT_NANOS = TimeUnit.MILLISECONDS.toNanos(250);
    private static final long QUIET_POLL_MS = 20;
    /** How many child statuses wait for their parent at most; the oldest is dropped. */
    private static final int MAX_STATUSES = 256;
    /** How many messages a process's mailbox holds at most; a send beyond that fails with {@code EAGAIN}. */
    private static final int MAX_MESSAGES = 256;
    private static final AtomicInteger IDS = new AtomicInteger();

    private final MachineEnvironment environment;
    private final Kernel kernel;
    private final String bios;
    private final String name;
    private final Map<String, IComputerAPI> apis = new HashMap<>();
    private final Watchdog watchdog;

    private final ReentrantLock lock = new ReentrantLock();
    /** What process threads wait on: work, the gate, an operation's completion. */
    private final Condition changed = lock.newCondition();
    /** What the computer thread waits on in {@link #runSlice}: a process became quiescent, or the machine failed. */
    private final Condition quiet = lock.newCondition();

    // Guarded by the lock.
    private final Map<Integer, GraalProcess> processes = new TreeMap<>();
    private final Map<Integer, Operation> timerOperations = new HashMap<>();
    private final List<Operation> ioOperations = new ArrayList<>();
    private final List<Operation> yieldOperations = new ArrayList<>();
    private final Map<Integer, GraalProcess> timerOwners = new HashMap<>();
    /** The child statuses each process has not reaped yet, by parent pid (oldest first, bounded). */
    private final Map<Integer, ArrayDeque<ChildStatus>> statuses = new HashMap<>();
    /** The messages each process has not received yet, by pid. */
    private final Map<Integer, ArrayDeque<Message>> mailboxes = new HashMap<>();
    private boolean gateOpen;
    private volatile boolean closed;
    private @Nullable String failure;
    private boolean started;
    /** How often a process thread woke from a wait (tests: an idle computer must not spin). */
    private long wakeups;
    private GraalProcess.Sink rootOut;

    public GraalJSMachine(MachineEnvironment environment, InputStream bios) throws IOException {
        this(environment, new String(bios.readAllBytes(), StandardCharsets.UTF_8));
    }

    GraalJSMachine(MachineEnvironment environment, String bios) {
        this.environment = environment;
        kernel = environment.kernel();
        this.bios = bios;
        name = Integer.toString(IDS.incrementAndGet());
        watchdog = new Watchdog(kernel);
        kernel.setCaller(this::callerPid);
        kernel.onStateChange(this::stateChanged);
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
    /** Create the shared engine and run a throwaway context on it ({@link GraalJSLoader#warmUpInBackground}). */
    public static void warmUp() {
        GraalEngine.warmUp();
    }

    public static GraalJSMachine withOwnBios(MachineEnvironment environment) {
        // The mod's own bios talks to the native modules itself; it is no file of the computer.
        return new GraalJSMachine(environment, GraalJSBinding.loadText(BIOS_RESOURCE));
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
            GraalWatchdog.register(this);
            var root = new GraalProcess(this, Kernel.ROOT, Kernel.ROOT, null, List.of("bios"), "/", Map.of(), rootSink(), rootSink());
            locked(() -> processes.put(Kernel.ROOT, root));
            root.start();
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
        for (var event = environment.events().poll(GraalJSMachine::batchable); event != null;
             event = environment.events().poll(GraalJSMachine::batchable)) {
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
     * Ask the computer for a {@value TICK_EVENT}, unless one is queued already (as Rhino's machine does): the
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
                if (owner != null) owner.queueLocked(new GraalProcess.Timer(number.intValue()));
            }
            takeIo(event, io);
            for (var operation : io) deliver(operation, full);
            for (var process : processes.values()) {
                // A process between starting an operation and parking it would miss the event that completes it.
                process.recordMissed(full);
                if (!TICK_EVENT.equals(event) && process.listensTo(event) && !refused.contains(process.pid)) {
                    process.queueLocked(new GraalProcess.Event(event, java.util.Arrays.asList(arguments)));
                }
            }
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * The processes that must not get a TTY's input ({@code pipe_data} of a TTY's stdin): those outside its foreground
     * group now. Decided when the input arrives, as on Rhino: a process blocked in the kernel (a shell waiting for its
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
     * {@link GraalProcess#park}, a {@code /promises} call in a task of the loop.
     */
    private void deliver(Operation operation, Object[] event) {
        operation.event = event;
        if (operation.id >= 0) operation.process.queueLocked(new GraalProcess.Resume(operation));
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
            locked(() -> fail(operation, new ScriptException(NativeError.INTERNAL_MESSAGE)));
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
                if (environment.events().next(GraalJSMachine::batchable)) break;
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
            tick = busy || !yieldOperations.isEmpty() || processes.values().stream().anyMatch(GraalProcess::hasWork);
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
            out.append("GraalJS machine ").append(name).append(closed ? " (closed)" : "").append('\n');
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
        List<GraalProcess> all;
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
        GraalWatchdog.unregister(this);
        for (var process : all) process.close();
    }

    // ── Operations ──────────────────────────────────────────────────────────────────

    /** A host operation in flight: a blocking call ({@code id} -1) or a {@code /promises} call. */
    static final class Operation {
        final GraalProcess process;
        final int id;
        MethodResult result;
        boolean done;
        /** The event for its callback, waiting to be run on the process's thread ({@link #resumeIo}). */
        @Nullable Object @Nullable [] event;
        @Nullable Object @Nullable [] values;
        @Nullable ScriptException error;

        Operation(GraalProcess process, MethodResult result, int id) {
            this.process = process;
            this.result = result;
            this.id = id;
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
        if (operation.id >= 0) operation.process.queueLocked(new GraalProcess.Settle(operation));
        changed.signalAll();
    }

    // ── Processes ───────────────────────────────────────────────────────────────────

    /** The exit status {@code waitpid} returns. */
    public record ExitStatus(int code, @Nullable String signal) {
    }

    /**
     * A change of a child's state, for its parent ({@code internal/kernel.reap}, {@code waitChild}).
     *
     * @param pid    The child.
     * @param state  {@code exited}, {@code stopped} or {@code continued}.
     * @param code   The exit code ({@code exited}; 128 + n for signal n).
     * @param signal The signal that ended it ({@code exited}), or {@code null}.
     */
    public record ChildStatus(int pid, String state, int code, @Nullable String signal) {
    }

    /** A message of {@code internal/kernel.send}: who sent it, and a copy of what. */
    public record Message(int from, @Nullable Object data) {
    }

    /**
     * A process ended: its parent gets its status (and is woken), then it leaves the kernel and the table, and what it
     * started and left running is killed (as on Rhino, where a program's children die with its thread). It counts as
     * running until the end, so {@link #handleEvent} does not return before its parent got the news.
     */
    void ended(GraalProcess process, int code, dev.averagewebdev.ccrhino.core.kernel.@Nullable Signal signal) {
        if (!process.isRoot()) {
            var kernelProcess = kernel.lookup(process.pid);
            var info = kernelProcess == null ? null : kernelProcess.info();
            var status = new ChildStatus(process.pid, "exited", code, signal == null ? null : signal.name());
            var woken = withLock(() -> {
                statuses.remove(process.pid);
                mailboxes.remove(process.pid);
                return addStatus(process.ppid, status);
            });
            // A process may end outside the computer's slot (killed from outside, or its slice ended): its parent
            // runs on the next tick.
            if (woken) requestTick();
            var released = kernel.exit(process.pid);
            if (info != null) {
                emitAll(PROCESS_END_EVENT, List.of(withState(info, "running"), (long) code));
            }
            if (released >= 0) emitAll(TTY_RELEASED_EVENT, List.of((long) released));
        }
        locked(() -> {
            processes.remove(process.pid);
            timerOperations.values().removeIf(operation -> operation.process == process);
            ioOperations.removeIf(operation -> operation.process == process);
            yieldOperations.removeIf(operation -> operation.process == process);
            timerOwners.values().removeIf(owner -> owner == process);
            process.state = GraalProcess.State.ENDED;
            changed.signalAll();
            quiet.signalAll();
        });
        if (process.isRoot() && !closed) fail("The bios ended");
    }

    private static dev.averagewebdev.ccrhino.core.kernel.ProcessInfo withState(dev.averagewebdev.ccrhino.core.kernel.ProcessInfo info, String state) {
        return new dev.averagewebdev.ccrhino.core.kernel.ProcessInfo(info.pid(), info.ppid(), info.pgid(), info.sid(),
            info.argv(), info.cwd(), info.tty(), info.startTime(), state, info.service());
    }

    /** The kernel stopped or continued {@code pid} (its lock is held): its parent learns of it. */
    private void stateChanged(int pid) {
        var kernelProcess = kernel.lookup(pid);
        if (kernelProcess == null) return;
        var status = new ChildStatus(pid, kernelProcess.stopped() ? "stopped" : "continued", 0, null);
        if (withLock(() -> addStatus(kernelProcess.ppid(), status))) requestTick();
    }

    /**
     * Queue {@code status} for the process {@code ppid} and wake it (under the lock): its waits for a child, and its
     * {@value CHILD_EVENT} listener. @return Whether it needs a tick to run (the gate is closed).
     */
    private boolean addStatus(int ppid, ChildStatus status) {
        var parent = processes.get(ppid);
        if (parent == null || parent.state == GraalProcess.State.ENDED) return false;
        var queue = statuses.computeIfAbsent(ppid, p -> new ArrayDeque<>());
        if (queue.size() >= MAX_STATUSES) queue.poll();
        queue.add(status);
        return wake(parent, OwnWait.Kind.CHILD, CHILD_EVENT);
    }

    /** Wake {@code process}'s waits of {@code kind} and queue {@code event} for its listener (under the lock). */
    private boolean wake(GraalProcess process, OwnWait.Kind kind, String event) {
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
            process.queueLocked(new GraalProcess.Event(event, List.of()));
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

        final GraalProcess process;
        final Kind kind;
        private final int pid;
        private final java.util.Set<Integer> pipes;

        OwnWait(GraalProcess process, Kind kind, int pid, java.util.Set<Integer> pipes) {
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
            switch (kind) {
                case CHILD -> {
                    var queue = statuses.get(process.pid);
                    if (queue == null || queue.isEmpty()) return null;
                    var taken = new ArrayList<>(queue);
                    queue.clear();
                    return MethodResult.of(taken);
                }
                case EXIT -> {
                    var queue = statuses.get(process.pid);
                    if (queue == null) return null;
                    for (var it = queue.iterator(); it.hasNext(); ) {
                        var status = it.next();
                        if (status.pid() == pid && status.state().equals("exited")) {
                            it.remove();
                            return MethodResult.of(new ExitStatus(status.code(), status.signal()));
                        }
                    }
                    return null;
                }
                case MESSAGE -> {
                    var box = mailboxes.get(process.pid);
                    var message = box == null ? null : box.poll();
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

    /**
     * {@code spawn({ argv, cwd, session?, group?, pgid?, background? })} of {@code parent}: a child created in the
     * kernel, not started yet ({@link #start}).
     */
    dev.averagewebdev.ccrhino.core.kernel.ProcessInfo create(GraalProcess parent, Kernel.Spawn request) {
        var pid = kernel.spawn(parent.pid, request);
        return Objects.requireNonNull(kernel.lookup(pid)).info();
    }

    /**
     * Start the created process {@code pid}, which runs {@code program} (the runtime imports it). {@code data} is what
     * it reads with {@code internal/kernel.startData()}.
     */
    void start(GraalProcess caller, int pid, String program, Map<String, String> environment, @Nullable Object data,
               GraalProcess.Sink out, GraalProcess.Sink err) throws ScriptException {
        var created = kernel.lookup(pid);
        if (created == null || kernel.process(pid) != null) {
            throw new ScriptException("start ESRCH: no such process waiting to start", Map.of("code", "ESRCH"));
        }
        if (!kernel.mayControl(caller.pid, pid)) {
            throw new ScriptException("EPERM: operation not permitted, internal/kernel.start", Map.of("code", "EPERM"));
        }
        if (withLock(() -> processes.size()) >= CoreConfig.maxProcesses) {
            kernel.exit(pid);
            throw new ScriptException("spawn EAGAIN: too many processes", Map.of("code", "EAGAIN"));
        }
        kernel.start(pid);
        var process = new GraalProcess(this, pid, created.ppid(), program, created.argv(), created.cwd(), environment, out, err, data);
        locked(() -> processes.put(pid, process));
        process.start();
        var info = Objects.requireNonNull(kernel.lookup(pid)).info();
        emitAll(PROCESS_START_EVENT, List.of(info));
    }

    /** Start {@code program} as a new process, a child of {@code parent} (create and start in one). */
    int spawn(GraalProcess parent, String program, List<String> argv, String cwd, Map<String, String> environment,
              boolean newSession, boolean group, @Nullable Integer pgid,
              GraalProcess.Sink out, GraalProcess.Sink err) throws ScriptException {
        if (withLock(() -> processes.size()) >= CoreConfig.maxProcesses) {
            throw new ScriptException("spawn EAGAIN: too many processes", Map.of("code", "EAGAIN"));
        }
        var pid = kernel.spawn(parent.pid, new Kernel.Spawn(argv, cwd, newSession, null, group, pgid, null));
        start(parent, pid, program, environment, null, out, err);
        return pid;
    }

    /** The events the machine emits itself, to every process listening (the ROM's on Rhino). */
    static final String PROCESS_START_EVENT = "process_start";
    static final String PROCESS_END_EVENT = "process_end";
    static final String TTY_RELEASED_EVENT = "tty_released";

    /** Queue {@code event} for every process listening to it. */
    private void emitAll(String event, List<@Nullable Object> arguments) {
        var tick = withLock(() -> {
            var any = false;
            for (var process : processes.values()) {
                if (process.state == GraalProcess.State.ENDED || !process.listensTo(event)) continue;
                process.queueLocked(new GraalProcess.Event(event, arguments));
                any = true;
            }
            if (any) changed.signalAll();
            return any && !gateOpen && !closed;
        });
        if (tick) requestTick();
    }

    // ── Children and messages (internal/kernel) ─────────────────────────────────────

    /** The statuses of {@code process}'s children it has not reaped yet; they are taken. */
    List<ChildStatus> reap(GraalProcess process) {
        return withLock(() -> {
            var queue = statuses.get(process.pid);
            if (queue == null || queue.isEmpty()) return List.of();
            var taken = new ArrayList<>(queue);
            queue.clear();
            return taken;
        });
    }

    /**
     * Wait until a child of {@code process} changes state (the statuses, taken), or, with {@code pipes}, one of those
     * pipes became readable (an empty list); {@code null} when a signal the process catches interrupted the wait.
     */
    MethodResult waitChild(GraalProcess process, java.util.Set<Integer> pipes) {
        var wait = new OwnWait(process, OwnWait.Kind.CHILD, -1, pipes);
        var ready = withLock(wait::readyLocked);
        return ready != null ? ready : wait.park();
    }

    /** Send {@code data} (a plain copy) to the process {@code pid}'s mailbox. */
    void send(GraalProcess from, int pid, @Nullable Object data) throws ScriptException {
        var error = withLock(() -> {
            var target = processes.get(pid);
            if (target == null || target.state == GraalProcess.State.ENDED) return "ESRCH";
            var box = mailboxes.computeIfAbsent(pid, p -> new ArrayDeque<>());
            if (box.size() >= MAX_MESSAGES) return "EAGAIN";
            box.add(new Message(from.pid, data));
            return wake(target, OwnWait.Kind.MESSAGE, MESSAGE_EVENT) ? "tick" : null;
        });
        if ("tick".equals(error)) {
            requestTick();
        } else if (error != null) {
            throw new ScriptException("send " + error + (error.equals("ESRCH") ? ": no such process" : ": the mailbox is full"),
                Map.of("code", error));
        }
    }

    /** The next message of {@code process}, without waiting; {@code null} if there is none. */
    @Nullable Message tryReceive(GraalProcess process) {
        return withLock(() -> {
            var box = mailboxes.get(process.pid);
            return box == null ? null : box.poll();
        });
    }

    /** Wait for the next message of {@code process} ({@code null} when a caught signal interrupted the wait). */
    MethodResult receive(GraalProcess process) {
        var wait = new OwnWait(process, OwnWait.Kind.MESSAGE, -1, java.util.Set.of());
        var ready = withLock(wait::readyLocked);
        return ready != null ? ready : wait.park();
    }

    /** {@code system.emit} to the listeners of other processes: each gets the converted arguments as an event. */
    /** Whether a process other than {@code from} listens to {@code event}. */
    boolean othersListen(GraalProcess from, String event) {
        return withLock(() -> {
            for (var process : processes.values()) {
                if (process != from && process.listensTo(event)) return true;
            }
            return false;
        });
    }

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

    // ── The kernel module (internal/kernel) ─────────────────────────────────────────

    /** The engine's own native modules besides the computer's APIs. */
    @Nullable Map<String, ApiMethod> engineModule(String module, GraalProcess process) {
        if (!KERNEL_MODULE.equals(module)) return null;
        return GraalKernelModule.build(this, process);
    }

    /**
     * The ES module faces of native modules by id: their exports are the same in every process of the computer, and
     * finding them needs the module object (Phase 18.6c).
     */
    final Map<String, String> nativeFaces = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * What the module loader learnt about the computer's own files (not the ROM's: {@link RomCache}), by path and
     * content, for every process: whether a file is an ES module, the face of a CommonJS one. A process that starts a
     * program would otherwise parse it again (Phase 18.6c). The most recently used {@value #FILE_FACTS} are kept.
     */
    final Map<String, Object> fileFacts = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Object> eldest) {
            return size() > FILE_FACTS;
        }
    });
    private static final int FILE_FACTS = 256;

    boolean isNativeModule(String id) {
        var base = id.endsWith(PROMISES_SUFFIX) ? id.substring(0, id.length() - PROMISES_SUFFIX.length()) : id;
        return apis.containsKey(base) || KERNEL_MODULE.equals(base) || BABEL_HELPERS.equals(id);
    }

    /** {@code waitpid(pid)} of {@code caller}: only its own children ({@code ECHILD} otherwise). */
    MethodResult waitpid(GraalProcess caller, int pid) throws ScriptException {
        var wait = new OwnWait(caller, OwnWait.Kind.EXIT, pid, java.util.Set.of());
        var ready = withLock(wait::readyLocked);
        if (ready != null) return ready;
        var child = kernel.lookup(pid);
        if (child == null || child.ppid() != caller.pid) throw new ScriptException("waitpid ECHILD", Map.of("code", "ECHILD"));
        return wait.park();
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

    String name() {
        return name;
    }

    /** The guest (the language binding) of a new process. */
    GuestRuntime newGuest(GraalProcess process) {
        return new GraalJSBinding(process);
    }

    String bios() {
        return bios;
    }

    Kernel kernel() {
        return kernel;
    }

    /**
     * The process calling a native function: the one whose thread this is. Other threads (the computer thread, the
     * server's main thread) run the host's own code, which counts as the root.
     */
    private int callerPid() {
        var process = GraalProcess.current();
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

    long wakeups() {
        return withLock(() -> wakeups);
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
