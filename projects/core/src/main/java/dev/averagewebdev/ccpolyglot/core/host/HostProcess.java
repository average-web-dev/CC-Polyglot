// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.host;

import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.core.computer.TimeoutState;
import dev.averagewebdev.ccpolyglot.core.kernel.Inbox;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import dev.averagewebdev.ccpolyglot.core.kernel.Signal;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
import java.util.function.Supplier;

/**
 * One process of a host machine: a virtual thread running a Node-style loop (Phase 18.2), and the kernel's
 * {@link ProcessRuntime} for its pid; the root process (pid 0) runs the init. This is the language-neutral host part:
 * the thread, the loop, parking, the permit, signals, timers and handles. Its guest (the language: a context and the
 * code in it) is a {@link Guest}, the JS binding for JavaScript; the host never touches a guest value.
 * <p>
 * The loop takes a task (the program's main code, an event for its listeners, due timers, an immediate, a settled
 * {@code /promises} operation, a signal), holds the computer's {@link dev.averagewebdev.ccpolyglot.core.kernel.CpuPermit}
 * while it runs it, and ends the process when nothing ref'd is left (Node's rule). Tasks only start while the machine's
 * gate is open ({@link HostMachine}).
 * <p>
 * Threads: the loop runs on the process's own thread; the kernel calls the {@link ProcessRuntime} methods from any
 * thread (under its lock), which only set state under the machine's lock and wake threads. Interrupting and closing
 * the context happen on helper threads, as both wait for the process's thread.
 */
public final class HostProcess implements ProcessRuntime {
    private static final Logger LOG = LoggerFactory.getLogger(HostProcess.class);

    private static final Duration INTERRUPT_WAIT = Duration.ofSeconds(2);
    private static final Duration INTERRUPT_STEP = Duration.ofMillis(100);
    static final String OUT_OF_MEMORY_MESSAGE = "Out of memory";

    enum State { NEW, IDLE, WAITING, RUNNING, PARKED, ENDED }

    /** Where a process's stdout or stderr goes. */
    public interface Sink {
        void write(String text);

        Sink NONE = text -> {
        };
    }

    /** What the loop runs. */
    sealed interface Task {
    }

    record Main() implements Task {
    }

    record Event(String name, ListValue arguments) implements Task {
    }

    record Timer(int ccId) implements Task {
    }

    record Immediate(int id) implements Task {
    }

    record Settle(HostMachine.Operation operation) implements Task {
    }

    record SignalTask(Signal signal) implements Task {
    }

    /** An event for a {@code /promises} operation's callback. */
    record Resume(HostMachine.Operation operation) implements Task {
    }

    /** Work a binding posted from another thread ({@link #post}). */
    record Posted(Runnable action) implements Task {
    }

    /** Why a parked host call stopped waiting. */
    private enum Wake { DONE, EVENT, CLOSE, SIGNAL, INTERRUPT }

    /** How many events a process inside a host call remembers for the operation it is about to park. */
    private static final int MAX_MISSED = 64;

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

    /** The process whose thread is the current one (see {@link HostMachine#callerPid}). */
    private static final ThreadLocal<HostProcess> CURRENT = new ThreadLocal<>();

    public final HostMachine machine;
    public final int pid;
    public final int ppid;
    private final String program;
    private final List<String> argv;
    private final String cwd;
    private final Map<String, String> environment;
    /** Its inbox in the kernel (child statuses, messages); read under the machine's lock, as its lock is a leaf. */
    private final Inbox inbox;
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
    /** Interrupts still on their way (under the machine's lock): code entering meanwhile would be caught by them. */
    private int interrupting;
    private boolean closing;
    private HostMachine.@Nullable Operation parked;
    /** Whether the parked call ends early for a signal the process catches (see {@link #park}). */
    private boolean parkedInterruptible;
    private final Set<String> listening = new HashSet<>();
    /** Listening to every event but the machine's internal ones ({@link #listenAll}). */
    private boolean listeningAll;
    private int pendingOperations;
    /** The exit code once the process is ending. */
    private @Nullable Integer endCode;
    private @Nullable Signal endSignal;
    /** Running its 'exit' listeners: a signal now interrupts them. */
    private boolean inExitListeners;
    /** Inside a host call (nesting depth); the events routed meanwhile, while it is not parked. */
    private int hostCalls;
    private final ArrayDeque<Object[]> missed = new ArrayDeque<>();

    private final Guest guest;
    /** The guest exists (set once on the process's thread, read by the helper that interrupts it). */
    private volatile boolean created;

    // Confined to the process's thread.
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
     * @param runtime The runtime of its language, which makes its guest.
     * @param program The program its guest runs (or a launcher of its language that runs it).
     */
    HostProcess(
        HostMachine machine, LanguageRuntime runtime, int pid, int ppid, String program, List<String> argv,
        String cwd, Map<String, String> environment, Sink out, Sink err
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
        inbox = Objects.requireNonNull(machine.kernel().inbox(pid), "the kernel has not started the process");
        guest = runtime.newGuest(this);
        thread = Thread.ofVirtual().name("cc-graal-" + machine.name() + "-" + pid).unstarted(this::run);
    }

    void start() {
        machine.heapGuard().register(thread, this);
        thread.start();
    }

    Thread thread() {
        return thread;
    }

    public boolean isRoot() {
        return pid == Kernel.ROOT;
    }

    // ── The loop ────────────────────────────────────────────────────────────────────

    /** The process running on the current thread, or {@code null} (the computer thread, the server's main thread). */
    static @Nullable HostProcess current() {
        return CURRENT.get();
    }

    private void run() {
        CURRENT.set(this);
        var code = 0;
        try {
            // Creating a context is work of the computer too: only in its slot, holding its permit.
            var open = machine.awaitLocked(() -> machine.isClosed() || closing ? HostMachine.Await.done(false)
                : machine.gateOpen() ? HostMachine.Await.done(true) : HostMachine.Await.waiting());
            if (!Boolean.TRUE.equals(open) || !acquirePermit()) {
                listenersDone = true;
                code = Signal.SIGKILL.exitCode();
                endSignal = Signal.SIGKILL;
                return;
            }
            try {
                guest.create();
                created = true;
            } finally {
                releasePermit();
            }

            var signal = machine.kernel().attach(pid, this);
            if (signal != null) {
                // Killed before it could run: its code never runs.
                listenersDone = true;
                endSignal = signal;
                code = signal.exitCode();
                return;
            }

            machine.locked(() -> tasks.addFirst(new Main()));
            Task task;
            while ((task = nextTask()) != null) runTask(task);
            code = Objects.requireNonNullElse(machine.withLock(() -> endCode), -1);
        } catch (RuntimeException | Error e) {
            LOG.error("Process {} failed", pid, e);
            if (isRoot()) machine.fail(HostMachine.INTERNAL_MESSAGE);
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
                return ending();
            }
            if (endCode != null) return ending();
            if (terminating != null) {
                endSignal = terminating;
                endCode = terminating.exitCode();
                return ending();
            }
            if (!stopped && machine.gateOpen() && !tasks.isEmpty()) {
                state = State.WAITING;
                return HostMachine.Await.done(tasks.poll());
            }
            if (!isRoot() && !stopped && tasks.isEmpty() && pendingOperations == 0 && refTimers == 0 && refHandles == 0) {
                // Node's rule: nothing ref'd is left.
                endCode = -1;
                return ending();
            }
            state = State.IDLE;
            return HostMachine.Await.waiting();
        });
    }

    /** The loop ends: the process is busy (not quiescent) until {@link HostMachine#ended} (under the lock). */
    private HostMachine.Await<Task> ending() {
        state = State.WAITING;
        return HostMachine.Await.done(null);
    }

    private void runTask(Task task) {
        if (!acquirePermit()) return;
        try {
            if (!enter()) return;
            try {
                switch (task) {
                    case Main main -> guest.runMain(program);
                    case Event event -> guest.dispatchEvent(event.name(), event.arguments());
                    case Timer timer -> fireTimers(timer.ccId());
                    case Immediate immediate -> guest.runImmediate(immediate.id());
                    case Settle settle -> {
                        machine.locked(() -> pendingOperations--);
                        guest.settle(settle.operation());
                    }
                    case SignalTask signal -> guest.signal(signal.signal());
                    case Resume resume -> machine.resumeIo(resume.operation());
                    case Posted posted -> posted.action().run();
                }
            } finally {
                leave();
            }
        } catch (RuntimeException e) {
            failed(guest.classify(e));
        } finally {
            // An uncaught error in a microtask or an unhandled rejection, reported by the runtime during the task.
            var failure = this.failure;
            if (failure != null) {
                this.failure = null;
                fail(failure);
            }
            // A task that ends the process keeps the permit for its 'exit' listeners: one hold, one watchdog budget,
            // so listeners that do not stop after the first step reach the second.
            if (machine.withLock(() -> endCode == null)) releasePermit();
        }
    }

    /** Enter the context for a task: refused once the process is ending (a signal or a kill came first). */
    private boolean enter() {
        // An interrupt meant for the code that just left would land in this code instead ('exit' listeners after the
        // watchdog's first step). Bounded, so that a helper that hangs never holds the process.
        if (!machine.awaitUntil(() -> interrupting == 0, INTERRUPT_WAIT.plus(INTERRUPT_STEP).toNanos())) {
            LOG.warn("Process {}: an interrupt did not finish in time; running on", pid);
        }
        return machine.withLock(() -> {
            if (closing || machine.isClosed() || (terminating != null && !inExitListeners)) return false;
            inContext = true;
            state = State.RUNNING;
            return true;
        });
    }

    private void leave() {
        machine.locked(() -> {
            inContext = false;
            state = State.WAITING;
        });
    }

    /** A task ended with a failure of the guest. */
    private void failed(Guest.Failure failure) {
        switch (failure.kind()) {
            case CANCELLED -> {
                // Closed: by process.exit, a signal it sent itself, or close().
                listenersDone = true;
                machine.locked(() -> {
                    if (endCode == null) endCode = Signal.SIGKILL.exitCode();
                });
            }
            case INTERRUPTED -> {
                var reason = machine.withLock(() -> {
                    var signal = terminating;
                    var watchdog = watchdogInterrupt;
                    watchdogInterrupt = false;
                    if (closing) return null;
                    if (signal != null) {
                        endSignal = signal;
                        endCode = signal.exitCode();
                        return null;
                    }
                    return watchdog ? TimeoutState.ABORT_MESSAGE : null;
                });
                if (reason != null) fail(reported(reason));
            }
            case EXHAUSTED -> {
                listenersDone = true;
                fail(reported(OUT_OF_MEMORY_MESSAGE));
            }
            case GUEST -> fail(reported(Objects.requireNonNullElse(failure.message(), "Error")));
            case INTERNAL -> fail(reported(HostMachine.INTERNAL_MESSAGE));
            case HANDLED -> {
            }
        }
    }

    /** Tell the kernel why the process fails (see {@link Kernel.ProcessWatcher#failed}). */
    private String reported(String message) {
        machine.kernel().failed(pid, message);
        return message;
    }

    /** The process failed (exit code 1), or, for the root, the computer. */
    private void fail(String message) {
        // An empty message: the runtime reported the failure itself (the ROM writes it to the program's stderr), and
        // for the root (the OS) that is all: the computer goes on.
        if (isRoot()) {
            if (!message.isEmpty()) machine.fail(message);
            return;
        }
        if (!message.isEmpty()) err.write(message + "\n");
        machine.locked(() -> {
            if (endCode == null) endCode = 1;
        });
    }

    private void finish(int code) {
        if (!isRoot()) machine.kernel().exiting(pid);
        // A kill (SIGKILL, the watchdog's hard step, the machine closing) runs nothing of the process any more.
        var listeners = machine.withLock(() -> {
            if (closing || machine.isClosed() || endSignal == Signal.SIGKILL) return false;
            inExitListeners = true;
            // The signal that ended the process is spent: only a new one ends its 'exit' listeners (they may block).
            terminating = null;
            return true;
        });
        if (created && !listenersDone && listeners && acquirePermit()) {
            try {
                if (enter()) {
                    try {
                        code = guest.runExitListeners(code);
                    } finally {
                        leave();
                    }
                }
            } catch (RuntimeException e) {
                var failure = guest.classify(e);
                if (failure.kind() == Guest.FailureKind.GUEST) err.write(failure.message() + "\n");
                if (code < 0 && failure.kind() != Guest.FailureKind.HANDLED) code = 1;
            } finally {
                releasePermit();
            }
        }
        // A signal during the 'exit' listeners ended them: the process ends as that signal does.
        var signalled = machine.withLock(() -> {
            inExitListeners = false;
            if (!listeners) return null;
            var signal = closing ? Signal.SIGKILL : terminating;
            if (signal != null) endSignal = signal;
            return signal;
        });
        if (signalled != null) code = signalled.exitCode();
        if (code < 0) code = 0;
        releasePermit();
        for (var timer : timers.values()) cancelCcTimer(timer);
        timers.clear();
        if (created) guest.close();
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
    public @Nullable Object @Nullable [] park(MethodResult result, String name) throws ScriptException {
        var operation = new HostMachine.Operation(this, result, -1);
        // A wait of the process for its own children or messages ends early when a signal it catches comes (EINTR):
        // its listeners run here, and the call returns null.
        var interruptible = result.getCallback() instanceof HostMachine.OwnWait wait && wait.interruptible();
        machine.register(operation);
        releasePermit();
        while (true) {
            var wake = Objects.requireNonNull(machine.awaitLocked(() -> {
                if (machine.isClosed() || closing) return HostMachine.Await.done(Wake.CLOSE);
                if (!stopped && machine.gateOpen()) {
                    Wake ready = terminating != null ? Wake.SIGNAL
                        : operation.done ? Wake.DONE
                        : operation.event != null ? Wake.EVENT
                        : interruptible && tasks.stream().anyMatch(SignalTask.class::isInstance) ? Wake.INTERRUPT : null;
                    if (ready != null) {
                        state = State.WAITING;
                        parked = null;
                        return HostMachine.Await.done(ready);
                    }
                }
                state = State.PARKED;
                parked = operation;
                parkedInterruptible = interruptible;
                return HostMachine.Await.waiting();
            }));
            // A late interrupt of the context must not cut the next wait short; GraalJS still delivers it.
            Thread.interrupted();
            switch (wake) {
                case EVENT -> {
                    // The operation's callback, on this thread while it holds the permit.
                    if (!acquirePermit()) continue;
                    try {
                        machine.resumeIo(operation);
                    } finally {
                        releasePermit();
                    }
                }
                case DONE -> {
                    if (!acquirePermit()) continue;
                    machine.locked(() -> state = State.RUNNING);
                    if (operation.error != null) throw operation.error;
                    return operation.values;
                }
                case CLOSE -> {
                    machine.unregister(operation);
                    exitFromInside();
                }
                case INTERRUPT -> {
                    machine.unregister(operation);
                    var signals = machine.withLock(() -> {
                        var taken = new ArrayList<Signal>();
                        for (var it = tasks.iterator(); it.hasNext(); ) {
                            if (it.next() instanceof SignalTask task) {
                                taken.add(task.signal());
                                it.remove();
                            }
                        }
                        state = State.RUNNING;
                        return taken;
                    });
                    acquirePermit();
                    for (var signal : signals) guest.signal(signal);
                    return new Object[]{ null };
                }
                case SIGNAL -> {
                    machine.unregister(operation);
                    var signal = Objects.requireNonNull(machine.withLock(() -> terminating));
                    acquirePermit();
                    machine.locked(() -> state = State.RUNNING);
                    endFromInside(signal);
                }
            }
        }
    }

    /** Park a {@code /promises} operation: its promise is settled by a task of the loop. */
    public int parkPromise(MethodResult result) {
        var id = ++nextOperation;
        var operation = new HostMachine.Operation(this, result, id);
        machine.locked(() -> pendingOperations++);
        machine.register(operation);
        return id;
    }

    /** Queue a task (under the machine's lock). */
    void queueLocked(Task task) {
        tasks.add(task);
    }

    public String cwd() {
        return cwd;
    }

    public Guest guest() {
        return guest;
    }

    public List<String> argv() {
        return argv;
    }

    public Map<String, String> environment() {
        return environment;
    }

    Inbox inbox() {
        return inbox;
    }

    @Override
    public void wake(Notice notice) {
        machine.notified(this, notice);
    }

    /** Where the process's standard output goes. */
    public Sink out() {
        return out;
    }

    /** Where the process's standard error goes. */
    public Sink err() {
        return err;
    }

    /** Send the process's standard output and error to {@code sink} ({@code internal/kernel.setOutput}). */
    public void setOutput(Sink sink) {
        out = sink;
        err = sink;
    }

    /**
     * Run {@code action} on this process's thread, as a task of its loop (from any thread): a binding calls a guest
     * function there that native code was handed (a {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptCallback}).
     * Nothing runs once the process has ended.
     */
    public void post(Runnable action) {
        queue(new Posted(action));
        machine.requestTick();
    }

    /** Queue a task (from any thread). */
    void queue(Task task) {
        machine.locked(() -> tasks.add(task));
        machine.signalAll();
    }

    /** Whether this process listens to {@code event} (under the machine's lock). */
    boolean listensTo(String event) {
        return listening.contains(event) || listeningAll && !event.startsWith(INTERNAL_EVENT_PREFIX);
    }

    /** Whether nothing of this process can run now (under the machine's lock): see {@link HostMachine#quiescent}. */
    boolean quiescent(boolean gateOpen) {
        return switch (state) {
            case ENDED -> true;
            case IDLE -> stopped || tasks.isEmpty() || !gateOpen;
            case PARKED -> !closing && (stopped || !gateOpen || !parkedReady());
            default -> false;
        };
    }

    private boolean parkedReady() {
        var parked = this.parked;
        return terminating != null || (parked != null && (parked.done || parked.event != null))
            || (parkedInterruptible && tasks.stream().anyMatch(SignalTask.class::isInstance));
    }

    /** Whether the process runs a task now, or is about to (under the machine's lock). */
    boolean running() {
        return state == State.RUNNING || state == State.WAITING;
    }

    /** Whether the process has work it would run once the gate opens (under the machine's lock). */
    boolean hasWork() {
        if (state == State.ENDED || stopped) return false;
        // A parked process runs its tasks only once its call returns: until then they are no work (a tick for them
        // would only schedule the next one, and the computer would never be idle).
        if (state == State.PARKED) return parkedReady();
        return !tasks.isEmpty();
    }

    // ── Host calls ──────────────────────────────────────────────────────────────────

    /** A host call starts: events routed until its operation is parked are kept for it ({@link #takeMissed}). */
    public void enterHostCall() {
        machine.locked(() -> hostCalls++);
    }

    public void leaveHostCall() {
        machine.locked(() -> {
            if (--hostCalls == 0) missed.clear();
        });
    }

    /** Keep an event the process might be about to wait for (under the machine's lock). */
    void recordMissed(Object[] event) {
        if (hostCalls == 0 || state == State.PARKED || state == State.ENDED) return;
        if (missed.size() >= MAX_MISSED) missed.poll();
        missed.add(event);
    }

    /** Take the first kept event matching {@code match} (under the machine's lock). */
    Object @Nullable [] takeMissed(java.util.function.Predicate<Object[]> match) {
        for (var it = missed.iterator(); it.hasNext(); ) {
            var event = it.next();
            if (match.test(event)) {
                it.remove();
                return event;
            }
        }
        return null;
    }

    String describeState() {
        return pid + " " + state + (stopped ? " (stopped)" : "") + " tasks=" + tasks.size() + " pending=" + pendingOperations;
    }

    // ── Ending itself ───────────────────────────────────────────────────────────────

    /** After a host call: a process that ended itself does not return to its code. */
    public void afterHostCall() {
        var signal = selfSignal;
        if (signal == null || Thread.currentThread() != thread) return;
        selfSignal = null;
        endFromInside(signal);
    }

    /**
     * End the process by {@code signal} from inside a host call: its 'exit' listeners run (not for SIGKILL, nor when
     * they are what is running), then nothing of it runs any more.
     */
    private void endFromInside(Signal signal) {
        var listeners = machine.withLock(() -> {
            endSignal = signal;
            endCode = signal.exitCode();
            if (signal == Signal.SIGKILL || inExitListeners || listenersDone) return false;
            inExitListeners = true;
            terminating = null;
            return true;
        });
        if (!isRoot()) machine.kernel().exiting(pid);
        try {
            if (listeners) {
                var code = guest.runExitListeners(signal.exitCode());
                machine.locked(() -> endCode = code);
            }
        } finally {
            exitFromInside();
        }
    }

    /** End the process from inside a host call: nothing of it runs any more, {@code catch} cannot stop it. */
    private void exitFromInside() {
        listenersDone = true;
        guest.cancelFromInside();
        // Cancelling returns when the context is being cancelled already (a close while a cancel unwinds): no guest
        // code runs any more, so this only has to get back out of the host call.
        throw new Ended();
    }

    /** Thrown out of a host call of a process whose context is cancelled already; passes every catch of the bridge. */
    public static final class Ended extends Error {
        private static final long serialVersionUID = 1L;

        Ended() {
            super(null, null, false, false);
        }
    }

    // ── ProcessRuntime ──────────────────────────────────────────────────────────────

    @Override
    public boolean terminate(Signal signal) {
        if (Thread.currentThread() == thread) {
            selfSignal = signal;
            return true;
        }
        if (signal == Signal.SIGKILL) return close();
        // 0: nothing to end; 1: woken (idle or parked); 2: running JS, interrupted.
        var action = machine.withLock(() -> {
            if (state == State.ENDED) return 0;
            // Ending already: only its 'exit' listeners can still be stopped.
            if (endCode != null && !inExitListeners) return 0;
            terminating = signal;
            // A signal that ends a stopped process wakes it, as on Linux: its 'exit' listeners may block.
            stopped = false;
            return inContext && state == State.RUNNING ? 2 : 1;
        });
        if (action == 0) return false;
        if (action == 2) interruptContext();
        machine.signalAll();
        return true;
    }

    @Override
    public void stop() {
        machine.locked(() -> stopped = true);
    }

    @Override
    public void resume() {
        // Continued from outside a slice, the work it held back needs a slice: a stopped process asks for none.
        var tick = machine.withLock(() -> {
            stopped = false;
            return hasWork() && !machine.gateOpen() && !machine.isClosed();
        });
        machine.signalAll();
        if (tick) machine.requestTick();
    }

    @Override
    public void signal(Signal signal) {
        // Sent from outside a slice (another computer's thread, a test), a caught signal needs one, as a continue does:
        // a process that only waits (no timer) would otherwise not see it until something else asks for a tick.
        var tick = machine.withLock(() -> {
            tasks.add(new SignalTask(signal));
            return hasWork() && !machine.gateOpen() && !machine.isClosed();
        });
        machine.signalAll();
        if (tick) machine.requestTick();
    }

    @Override
    public void interrupt() {
        var interrupt = machine.withLock(() -> {
            if (!inContext || state != State.RUNNING) return false;
            watchdogInterrupt = true;
            return true;
        });
        if (interrupt) interruptContext();
    }

    /**
     * Kill the process (SIGKILL, the watchdog's hard step, the heap guard, the machine closing): none of its code runs
     * any more, no 'exit' listener either. Running JS is interrupted; a parked host call closes the context from
     * inside; an idle loop ends. The context is only ever closed by the process's own thread (or, if an interrupt does
     * not land, by {@link #interruptContext}'s fallback).
     */
    @Override
    public boolean close() {
        if (Thread.currentThread() == thread) {
            selfSignal = Signal.SIGKILL;
            machine.locked(() -> closing = true);
            return true;
        }
        // 0: ended already; 1: woken; 2: running JS, interrupted.
        var action = machine.withLock(() -> {
            if (state == State.ENDED) return 0;
            closing = true;
            if (endCode == null || inExitListeners) {
                endCode = Signal.SIGKILL.exitCode();
                endSignal = Signal.SIGKILL;
            }
            return inContext && state == State.RUNNING ? 2 : 1;
        });
        if (action == 0) return false;
        if (action == 2) interruptContext();
        machine.signalAll();
        return true;
    }

    /**
     * Interrupt the running guest code (from a helper thread: {@link Guest#interrupt} waits for it). Repeated while the
     * process is still in a task it should leave (an interrupt can land just before the task enters GraalJS); if it does
     * not stop in {@link #INTERRUPT_WAIT}, the context is closed.
     */
    private void interruptContext() {
        if (!created) return;
        machine.locked(() -> interrupting++);
        Thread.ofVirtual().name("cc-graal-interrupt-" + pid).start(() -> {
            var deadline = System.nanoTime() + INTERRUPT_WAIT.toNanos();
            try {
                while (machine.withLock(() -> inContext && state == State.RUNNING && (closing || terminating != null || watchdogInterrupt))) {
                    if (System.nanoTime() - deadline >= 0) throw new TimeoutException();
                    guest.interrupt(INTERRUPT_STEP);
                }
            } catch (TimeoutException e) {
                LOG.warn("Process {} did not stop when interrupted; closing it", pid);
                guest.close();
            } catch (RuntimeException e) {
                LOG.debug("Interrupting process {}", pid, e);
            } finally {
                machine.locked(() -> interrupting--);
                machine.signalAll();
            }
        });
    }

    // ── Timers ──────────────────────────────────────────────────────────────────────

    public int timerStart(long ticks, boolean repeat, boolean ref, int reuse) {
        var id = reuse > 0 ? reuse : ++nextTimer;
        var timer = new JsTimer(id, ticks, repeat, ref, timerSequence++);
        startCcTimer(timer);
        timers.put(id, timer);
        if (ref) refTimers++;
        return id;
    }

    private void startCcTimer(JsTimer timer) {
        // Started and owned in one step: the timer event cannot be routed before the machine knows its owner.
        machine.locked(() -> {
            var started = machine.timers().start(timer.ticks);
            timer.ccId = started.id();
            timer.due = started.due();
            machine.ownTimer(started.id(), this);
        });
    }

    private void cancelCcTimer(JsTimer timer) {
        machine.disownTimer(timer.ccId);
        machine.timers().cancel(timer.ccId);
    }

    public boolean timerCancel(int id) {
        var timer = timers.remove(id);
        if (timer == null) return false;
        cancelCcTimer(timer);
        if (timer.ref) refTimers--;
        return true;
    }

    public boolean timerRefresh(int id) {
        var timer = timers.get(id);
        if (timer == null) return false;
        cancelCcTimer(timer);
        startCcTimer(timer);
        return true;
    }

    public void timerRef(int id, boolean ref) {
        var timer = timers.get(id);
        if (timer == null || timer.ref == ref) return;
        timer.ref = ref;
        refTimers += ref ? 1 : -1;
    }

    /** The CC timer {@code ccId} fired: run every timer of this process due by then, in due order. */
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
            guest.runTimer(timer.id);
        }
    }

    public boolean timerPending(int id) {
        return timers.containsKey(id);
    }

    // ── Host operations (called by the guest's runtime) ─────────────────────────────

    public void listen(String event, boolean on) {
        machine.locked(() -> {
            if (on) listening.add(event); else listening.remove(event);
        });
    }

    /**
     * Listen to every event (a CraftOS event loop, Phase 20), except the machine's internal ones ({@code cc:…}), which
     * the host handles itself.
     */
    public void listenAll(boolean on) {
        machine.locked(() -> listeningAll = on);
    }

    private static final String INTERNAL_EVENT_PREFIX = "cc:";

    /** Hand an event to the listeners of the other processes (plain values, copied per process). */
    public boolean othersListen(String event) {
        return machine.othersListen(this, event);
    }

    /**
     * Deliver a script-defined event to the listeners of the other processes: structured clones of the emitter's
     * arguments, made once in the value model.
     *
     * @return Whether another process listens.
     */
    public boolean emitOthers(String event, ScriptValue[] arguments) {
        return machine.emitOthers(this, event, arguments);
    }

    public int addImmediate() {
        var id = ++nextImmediate;
        machine.locked(() -> tasks.add(new Immediate(id)));
        return id;
    }

    public void clearImmediate(int id) {
        machine.locked(() -> tasks.removeIf(task -> task instanceof Immediate immediate && immediate.id() == id));
    }

    /**
     * An uncaught error or unhandled rejection during the current task: the first one ends the process.
     *
     * @param report   What failed, with the stack.
     * @param reported Whether the runtime showed it already (the ROM writes it to the program's stderr).
     */
    public void reportFailure(Supplier<String> report, boolean reported) {
        if (failure != null) return;
        var text = report.get();
        machine.kernel().failed(pid, text);
        failure = reported ? "" : text;
    }

    public int openHandle() {
        var id = ++nextHandle;
        handles.put(id, true);
        refHandles++;
        return id;
    }

    public void refHandle(int id, boolean ref) {
        var old = handles.get(id);
        if (old != null && old != ref) {
            handles.put(id, ref);
            refHandles += ref ? 1 : -1;
        }
    }

    public void closeHandle(int id) {
        var old = handles.remove(id);
        if (old != null && old) refHandles--;
    }

    public void catchSignal(String name, boolean caught) {
        var signal = Signal.ofName(name);
        if (signal != null && !isRoot()) machine.kernel().catchSignal(pid, signal, caught);
    }

    /** Write to stdout (1) or stderr (2). */
    public void write(int fd, String text) {
        (fd == 2 ? err : out).write(text);
    }

    /** Send {@code signal} to a process ({@code target} &gt; 0) or a group ({@code -target}). @return Whether it existed. */
    public boolean kill(int target, Signal signal) {
        var found = target < 0 ? machine.kernel().killGroup(pid, -target, signal) : machine.kernel().kill(target, signal);
        afterHostCall();
        return found;
    }

    /** The exit listeners ran (from the guest's own {@code process.exit}). */
    public void exiting() {
        listenersDone = true;
        if (!isRoot()) machine.kernel().exiting(pid);
    }

    /** End now with {@code code}, from inside a host call. */
    public void exitNow(int code) {
        machine.locked(() -> endCode = code);
        if (isRoot()) machine.fail("The init process called process.exit(" + code + ")");
        exitFromInside();
    }
}
