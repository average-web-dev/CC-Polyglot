// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.machine.ExecFormatException;
import dev.averagewebdev.ccpolyglot.core.machine.IMachine;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRegistry;
import dev.averagewebdev.ccpolyglot.core.machine.LanguageRuntime;
import dev.averagewebdev.ccpolyglot.core.machine.MachineException;
import dev.averagewebdev.ccpolyglot.core.machine.MachineResult;
import dev.averagewebdev.ccpolyglot.core.machine.ResourceLimits;
import dev.averagewebdev.ccpolyglot.core.machine.StartRequest;
import dev.averagewebdev.ccpolyglot.core.machine.Stdio;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.IntSupplier;
import java.util.regex.Pattern;

/**
 * The kernel of one computer (Phase 18.1): it owns the process model — the process table, sessions and process
 * groups, the controlling TTYs and their foreground group, signals and their default actions, Ctrl+C / Ctrl+Z — and
 * decides; the language runtimes deliver through each process's {@link ProcessRuntime}.
 * <p>
 * The executor drives the kernel ({@link #handleEvent}, {@link #close}), which wraps the
 * {@linkplain IMachine host} of the computer. The host reaches the kernel through
 * {@link dev.averagewebdev.ccpolyglot.core.machine.MachineEnvironment#kernel()}; programs through a native API of their
 * runtime.
 * <p>
 * A machine may run every process on the thread that runs the computer, inside its execution, so a runtime can act at
 * once; or give each process a thread of its own ({@link IMachine#ownsThreads()}). Then the processes call the kernel
 * from their own threads, the computer thread routes input and the watchdog reads the table from a thread of its own:
 * every method that reads or changes
 * the process model is {@code synchronized} (the kernel's lock). The lock is taken before any lock of the machine, and a
 * {@link ProcessRuntime} only records what to do and wakes threads, so it never waits under it.
 */
public final class Kernel {
    private static final Logger LOG = LoggerFactory.getLogger(Kernel.class);

    /** The root process: the init of the OS. It cannot be signalled. */
    public static final int ROOT = 0;

    /** The event of Ctrl+C / the terminate button (its argument: the TTY id; 0 = the visible console). */
    public static final String TERMINATE_EVENT = "terminate";
    /** The event of Ctrl+Z (its argument: the TTY id). */
    public static final String SUSPEND_EVENT = "tty_suspend";

    /** The session and foreground process group of a TTY that is some session's controlling terminal. */
    private static final class TtyControl {
        final int session;
        int foreground;

        TtyControl(int session, int foreground) {
            this.session = session;
            this.foreground = foreground;
        }
    }

    /**
     * How a new process is placed (see {@link #spawn}).
     *
     * @param argv       Its command line.
     * @param cwd        Its working directory.
     * @param newSession Start a new session with {@code tty} as its controlling terminal (setsid). The process leads
     *                   the session and a group of its own, which becomes the TTY's foreground group. If a running
     *                   session controls {@code tty} already, the process joins that session as a background group.
     * @param tty        The controlling terminal of the new session ({@code null}: none, e.g. a service).
     * @param group      Put it into a process group of its own (a shell does for each command).
     * @param pgid       Put it into this existing process group (the later commands of a pipeline), or {@code null}.
     * @param background Started in the background ({@code cmd &}), or {@code null} to inherit the parent's.
     */
    public record Spawn(
        List<String> argv, String cwd, boolean newSession, @Nullable Integer tty, boolean group, @Nullable Integer pgid,
        @Nullable Boolean background
    ) {
    }

    /**
     * What a created process runs (see {@link #start(int, Exec)}).
     *
     * @param program     The program's absolute path; the {@linkplain #languages() registry} picks its runtime.
     * @param argv        Its command line, or {@code null} to keep the one it was {@linkplain #spawn created} with.
     * @param cwd         Its working directory, or {@code null} to keep it.
     * @param environment Its environment variables.
     * @param stdin       What it reads its input from.
     * @param stdout      Where its output goes.
     * @param stderr      Where its errors go.
     * @param data        What its parent hands it beyond that, opaque to the kernel (only a runtime of the parent's
     *                    language reads it); {@link Absent} if nothing.
     * @param streams     The native objects behind the TTYs and pipes among the streams (a runtime's handles), by
     *                    descriptor: the kernel keeps them while a process uses them ({@link #stream}).
     */
    public record Exec(
        String program, @Nullable List<String> argv, @Nullable String cwd, Map<String, String> environment,
        Stdio stdin, Stdio stdout, Stdio stderr, ScriptValue data, Map<Stdio, Object> streams
    ) {
        public Exec {
            environment = Map.copyOf(environment);
            streams = Map.copyOf(streams);
        }

        /** The same, running {@code program} instead. */
        public Exec withProgram(String program) {
            return new Exec(program, argv, cwd, environment, stdin, stdout, stderr, data, streams);
        }

        /** Run {@code program} with the streams of nothing ({@link Stdio.None}), and no data. */
        public static Exec of(String program) {
            var none = new Stdio.None();
            return new Exec(program, null, null, Map.of(), none, none, none, Absent.INSTANCE, Map.of());
        }
    }

    private final IntSupplier visibleTty;
    private final KernelProcess root;
    /** The running processes (the root included), in pid order. */
    private final TreeMap<Integer, KernelProcess> table = new TreeMap<>();
    /** Processes created but not started yet. */
    private final Map<Integer, KernelProcess> created = new HashMap<>();
    private final Map<Integer, TtyControl> control = new HashMap<>();
    /** How many running processes have each TTY as their controlling terminal. */
    private final Map<Integer, Integer> users = new HashMap<>();
    private final CpuPermit permit = new CpuPermit();
    private int nextPid = 1;
    private boolean signalsHandled;
    private long bootEnded = -1;
    /** Processes sent SIGTERM by {@link #terminate}: pid → when ({@link System#nanoTime()}) they get SIGKILL. */
    private final Map<Integer, Long> killDeadlines = new TreeMap<>();
    private final List<ProcessWatcher> watchers = new CopyOnWriteArrayList<>();
    private @Nullable IMachine machine;
    private IntSupplier caller = () -> ROOT;
    private @Nullable LanguageRegistry languages;
    /** The native objects behind the streams of the processes (TTY and pipe handles), while one uses them. */
    private final Map<Stdio, Object> streams = new HashMap<>();

    /** A kernel without a screen (tests): TTY 0 means no TTY. */
    public Kernel() {
        this(() -> 0);
    }

    /**
     * @param visibleTty The id of the TTY of the visible console, which Ctrl+C on the terminate button (TTY 0) means.
     */
    public Kernel(IntSupplier visibleTty) {
        this.visibleTty = visibleTty;
        root = new KernelProcess(ROOT, ROOT, ROOT, ROOT, null, List.of("bash"), "/", false, System.currentTimeMillis());
        root.markStarted();
        table.put(ROOT, root);
    }

    // ── The machine ────────────────────────────────────────────────────────────────

    /** Host the computer's processes on {@code machine}: the kernel passes events on to it from now on. */
    public void boot(IMachine machine) {
        this.machine = machine;
    }

    /** The machine hosting the computer's processes ({@link #boot}), or {@code null} before it booted. */
    public @Nullable IMachine machine() {
        return machine;
    }

    /** Deliver an event (or, with {@code null}, start the machine). The machine routes input through {@link #routeInput}. */
    public MachineResult handleEvent(@Nullable String event, @Nullable Object @Nullable [] arguments) {
        var machine = this.machine;
        if (machine == null) return MachineResult.GENERIC_ERROR;
        // A machine whose processes have threads of their own takes the permit per process.
        if (machine.ownsThreads()) return machine.handleEvent(event, arguments);
        // Otherwise one thread runs the whole computer for each event, as the root process (see CpuPermit).
        if (!permit.tryAcquire(ROOT)) return MachineResult.error("The computer is already running");
        try {
            return machine.handleEvent(event, arguments);
        } finally {
            permit.release(ROOT);
        }
    }

    public void printExecutionState(StringBuilder out) {
        synchronized (this) {
            for (var entry : control.entrySet()) {
                out.append("TTY ").append(entry.getKey()).append(": session ").append(entry.getValue().session)
                    .append(", foreground ").append(entry.getValue().foreground).append('\n');
            }
            for (var process : table.values()) {
                out.append("process ").append(process.pid()).append(" pgid ").append(process.pgid())
                    .append(" tty ").append(process.tty()).append(' ').append(process.argv()).append('\n');
            }
        }
        var machine = this.machine;
        if (machine != null) machine.printExecutionState(out);
    }

    /** Close the machine, ending every process. May be called from another thread (an abort). */
    public void close() {
        var machine = this.machine;
        if (machine != null) machine.close();
        for (var watcher : watchers) watcher.closed();
    }

    /**
     * Java code that holds something for a process (a framebuffer, #91) and gives it back when the process stops or
     * ends. Called with the kernel's lock held: a watcher must not call back into the kernel.
     */
    public interface ProcessWatcher {
        /** {@code process} started: it is in the table now. */
        default void started(ProcessInfo process) {
        }

        /** {@code pid} was stopped (job control) or continues. */
        default void stopped(int pid, boolean stopped) {
        }

        /** {@code pid} ended. */
        default void ended(int pid) {
        }

        /**
         * {@code process} ended with {@code code}, as its runtime {@linkplain #exited reported} (after
         * {@link #ended}).
         *
         * @param signal      The signal that ended it, or {@code null}.
         * @param releasedTty The TTY no running process uses any more because of this, or -1.
         */
        default void exited(ProcessInfo process, int code, @Nullable Signal signal, int releasedTty) {
        }

        /**
         * {@code process} failed: an uncaught error (with its stack, as far as the language has one), or the watchdog,
         * the heap guard or the runtime ended it. Reported in addition to what the program's stderr shows, before it
         * {@linkplain #exited exits}.
         */
        default void failed(ProcessInfo process, String report) {
        }

        /** The kernel closed: every process ended. */
        default void closed() {
        }
    }

    public void addWatcher(ProcessWatcher watcher) {
        watchers.add(watcher);
    }

    public void removeWatcher(ProcessWatcher watcher) {
        watchers.remove(watcher);
    }

    /**
     * The computer's languages: which runtime runs a program (D7), and the explicit registrations of this computer.
     * Made on first use from the {@linkplain LanguageRegistry#installed() installed} languages.
     */
    public synchronized LanguageRegistry languages() {
        var languages = this.languages;
        if (languages == null) this.languages = languages = LanguageRegistry.installed();
        return languages;
    }

    public CpuPermit permit() {
        return permit;
    }

    // ── Rights ─────────────────────────────────────────────────────────────────────

    /**
     * How the machine tells which process is calling (the pid of the running code). Native functions every program can
     * reach check the caller's rights with it ({@link #mayControl}, {@link #mayControlTty}): the {@code internal/*}
     * modules are no boundary (#78 was dropped in Phase 18.3).
     */
    public void setCaller(IntSupplier caller) {
        this.caller = caller;
    }

    /**
     * The process whose code is running now: the one a {@link #callAs} on this thread names, else the machine's answer
     * ({@link #ROOT} when it does not say).
     */
    public int caller() {
        var pid = calling.get();
        return pid != null ? pid : caller.getAsInt();
    }

    /**
     * Run {@code action} (a native call) on this thread on behalf of {@code pid}: {@link #caller()} answers {@code pid}
     * meanwhile. A runtime whose processes do not run on the computer's machine must make every native call of a
     * process through this, or the call would be checked with the rights the machine assumes for unknown threads.
     */
    public <T, E extends Exception> T callAs(int pid, CheckedSupplier<T, E> action) throws E {
        var previous = calling.get();
        calling.set(pid);
        try {
            return action.get();
        } finally {
            if (previous == null) calling.remove(); else calling.set(previous);
        }
    }

    /** What {@link #callAs} runs. */
    @FunctionalInterface
    public interface CheckedSupplier<T, E extends Exception> {
        T get() throws E;
    }

    // Per kernel: a call on behalf of a process of one computer says nothing about another.
    private final ThreadLocal<Integer> calling = new ThreadLocal<>();

    /**
     * Whether {@code caller} may change the process {@code pid} (start, attach, end it, set its fields): it is the
     * root, the process itself, or one of its ancestors (as a parent waits for and reaps its children). An unknown
     * {@code pid} is no one's: changing it does nothing.
     */
    public synchronized boolean mayControl(int caller, int pid) {
        if (caller == ROOT || caller == pid) return true;
        var process = lookup(pid);
        if (process == null) return true;
        // The parent may have ended (its own pid is not in the table any more): its supervisor still reaps the child.
        for (var depth = 0; process != null && process.pid() != ROOT && depth < table.size() + created.size(); depth++) {
            if (process.ppid() == caller) return true;
            process = lookup(process.ppid());
        }
        return false;
    }

    /**
     * Whether {@code caller} may make {@code pgid} the foreground group of {@code tty} (tcsetpgrp): it is the root, a
     * member of the session that controls the TTY, or an ancestor of that session's leader (which set the session up);
     * and the group belongs to that session.
     */
    public synchronized boolean mayControlTty(int caller, int tty, int pgid) {
        var state = control.get(tty);
        if (state == null || caller == ROOT) return true;
        var process = lookup(caller);
        var member = process != null && process.sid() == state.session;
        if (!member && !mayControl(caller, state.session)) return false;
        for (var other : table.values()) if (other.pgid() == pgid && other.sid() != state.session) return false;
        for (var other : created.values()) if (other.pgid() == pgid && other.sid() != state.session) return false;
        return true;
    }

    // ── The process table ──────────────────────────────────────────────────────────

    /** Create a process (not started yet) as a child of {@code parentPid}: by default in its group, session and TTY. */
    public synchronized int spawn(int parentPid, Spawn request) {
        return spawn(parentPid, request, null);
    }

    /**
     * {@link #spawn(int, Spawn)}, with the native object behind the new session's TTY ({@link Spawn#tty()}), which its
     * processes get from {@link #stream}.
     */
    public synchronized int spawn(int parentPid, Spawn request, @Nullable Object ttyStream) {
        if (request.newSession() && request.tty() != null && ttyStream != null) {
            streams.putIfAbsent(new Stdio.Tty(request.tty()), ttyStream);
        }
        var parent = table.getOrDefault(parentPid, root);
        var pid = nextPid++;
        var tty = parent.tty();
        var sid = parent.sid();
        var pgid = parent.pgid();
        if (request.newSession()) {
            tty = request.tty();
            var owner = tty == null ? null : control.get(tty);
            if (owner != null && table.containsKey(owner.session)) {
                sid = owner.session;
                pgid = pid;
            } else {
                sid = pgid = pid;
                if (tty != null) control.put(tty, new TtyControl(pid, pid));
            }
        } else if (request.pgid() != null) {
            pgid = request.pgid();
        } else if (request.group()) {
            pgid = pid;
        }
        var background = request.background() != null ? request.background() : parent.background();
        var process = new KernelProcess(pid, parent.pid(), pgid, sid, tty, request.argv(), request.cwd(), background,
            System.currentTimeMillis());
        created.put(pid, process);
        return pid;
    }

    /**
     * Start the created process {@code pid}: the {@linkplain #languages() registry} picks the runtime of
     * {@link Exec#program()} (from its path and first line, which the {@linkplain IMachine#firstLine machine} reads),
     * the process enters the table, and the runtime {@linkplain LanguageRuntime#start starts} it. A process that cannot
     * start is discarded (or, when its runtime failed, ends with {@value #FAILED_START}).
     *
     * @return Its runtime.
     * @throws ScriptException {@code ESRCH} when no process {@code pid} waits to start, {@code ENOEXEC} when the
     *                         program is in no language that can run it, {@code EAGAIN} when the computer runs as many
     *                         processes as it may, or the runtime's failure.
     */
    public ProcessRuntime start(int pid, Exec exec) throws ScriptException {
        var machine = this.machine;
        if (machine == null) throw new IllegalStateException("The kernel has not booted");
        synchronized (this) {
            if (!created.containsKey(pid)) throw noProcess();
        }
        // Computer paths may lack the leading slash; a runtime gets the program's absolute path.
        var program = "/" + LEADING_SLASHES.matcher(exec.program()).replaceFirst("");

        LanguageRuntime runtime;
        try {
            runtime = machine.runtime(languages().resolve(program, machine.firstLine(program)));
        } catch (ExecFormatException e) {
            exit(pid);
            throw ScriptError.of(ScriptError.Kind.UNSUPPORTED, "ENOEXEC", Objects.requireNonNull(e.getMessage()))
                .withField("path", new Text(e.path())).exception();
        } catch (MachineException e) {
            exit(pid);
            throw ScriptError.of(ScriptError.Kind.STATE, Objects.requireNonNull(e.getMessage())).exception();
        }

        var limits = ResourceLimits.fromConfig();
        KernelProcess process;
        synchronized (this) {
            process = created.get(pid);
            if (process == null) throw noProcess();
            if (table.size() >= limits.maxProcesses()) {
                exit(pid);
                throw ScriptError.of(ScriptError.Kind.LIMIT, "EAGAIN", "spawn EAGAIN: too many processes").exception();
            }
            if (exec.argv() != null) process.setArgv(exec.argv());
            if (exec.cwd() != null) process.setCwd(exec.cwd());
            process.setExec(exec);
            for (var stream : exec.streams().entrySet()) streams.putIfAbsent(stream.getKey(), stream.getValue());
            start(pid);
        }

        var request = new StartRequest(
            pid, program, process.argv(), process.cwd(), exec.environment(),
            exec.stdin(), exec.stdout(), exec.stderr(), exec.data(), limits
        );
        try {
            return runtime.start(request);
        } catch (MachineException | RuntimeException e) {
            exited(pid, FAILED_START, null);
            if (e instanceof RuntimeException) LOG.error("Starting process {} failed", pid, e);
            throw ScriptError.of(ScriptError.Kind.STATE, e instanceof MachineException ? Objects.requireNonNull(e.getMessage())
                : "The process could not be started").exception();
        }
    }

    /**
     * Start the root process (pid 0) with the init the firmware chose: the {@linkplain #languages() registry} picks its
     * runtime as for {@link #start(int, Exec)}. The machine calls this once, when it first runs.
     *
     * @return Its runtime.
     * @throws ScriptException {@code ENOEXEC} when the init is in no language that can run it, or the runtime's failure.
     */
    public ProcessRuntime startRoot(Exec exec) throws ScriptException {
        var machine = this.machine;
        if (machine == null) throw new IllegalStateException("The kernel has not booted");
        var program = "/" + LEADING_SLASHES.matcher(exec.program()).replaceFirst("");

        LanguageRuntime runtime;
        try {
            runtime = machine.runtime(languages().resolve(program, machine.firstLine(program)));
        } catch (ExecFormatException e) {
            throw ScriptError.of(ScriptError.Kind.UNSUPPORTED, "ENOEXEC", Objects.requireNonNull(e.getMessage()))
                .withField("path", new Text(e.path())).exception();
        } catch (MachineException e) {
            throw ScriptError.of(ScriptError.Kind.STATE, Objects.requireNonNull(e.getMessage())).exception();
        }

        synchronized (this) {
            if (exec.argv() != null) root.setArgv(exec.argv());
            if (exec.cwd() != null) root.setCwd(exec.cwd());
            root.setExec(exec);
        }
        var request = new StartRequest(
            ROOT, program, root.argv(), root.cwd(), exec.environment(),
            exec.stdin(), exec.stdout(), exec.stderr(), exec.data(), ResourceLimits.fromConfig()
        );
        try {
            return runtime.start(request);
        } catch (MachineException e) {
            throw ScriptError.of(ScriptError.Kind.STATE, Objects.requireNonNull(e.getMessage())).exception();
        }
    }

    private static final Pattern LEADING_SLASHES = Pattern.compile("^/+");

    /** The exit code of a process whose runtime failed to start it (as a shell's for a program it cannot execute). */
    public static final int FAILED_START = 126;

    private static ScriptException noProcess() {
        return ScriptError.of(ScriptError.Kind.NOT_FOUND, "ESRCH", "start ESRCH: no such process waiting to start").exception();
    }

    /**
     * The native object behind {@code stream} (a TTY or pipe handle of a runtime), if the process {@code pid} uses it:
     * as one of its standard streams or as its controlling TTY ({@link Stdio.Tty}). A process reaches only its own
     * streams.
     */
    public synchronized @Nullable Object stream(int pid, Stdio stream) {
        var process = table.get(pid);
        if (process == null) process = created.get(pid);
        if (process == null) return null;
        var used = new HashSet<Stdio>();
        process.collectStreams(used);
        return used.contains(stream) ? streams.get(stream) : null;
    }

    /** Forget the native streams no process uses any more. */
    private void collectStreams() {
        if (streams.isEmpty()) return;
        var used = new HashSet<Stdio>();
        for (var process : table.values()) process.collectStreams(used);
        for (var process : created.values()) process.collectStreams(used);
        streams.keySet().retainAll(used);
    }

    /** The process is starting: it is in the table from now on, and uses its TTY. */
    public synchronized boolean start(int pid) {
        var process = created.remove(pid);
        if (process == null) return false;
        process.markStarted();
        table.put(pid, process);
        var tty = process.tty();
        if (tty != null) users.merge(tty, 1, Integer::sum);
        var info = process.info();
        for (var watcher : watchers) watcher.started(info);
        return true;
    }

    /**
     * Bind a started process to its runtime (it runs now). A stop that came first applies at once.
     *
     * @return The signal it was killed with before it could run (its code must not run), or {@code null}.
     */
    public synchronized @Nullable Signal attach(int pid, ProcessRuntime runtime) {
        var process = table.get(pid);
        if (process == null) return null;
        process.setRuntime(runtime);
        // The root gets notices only: it is never signalled.
        if (pid == ROOT) return null;
        if (process.stopped()) runtime.stop();
        return process.takePendingSignal();
    }

    /**
     * The process's code has ended (its result is known) and it runs its exit listeners now: it is no longer stopped,
     * a signal still pending is dropped, and from now on stops and caught signals are ignored (its signal listeners
     * do not run any more); a signal it does not catch whose default action ends a process still ends the exit
     * listeners, but is never kept pending.
     */
    /** The runtime of {@code pid} reports why it failed (see {@link ProcessWatcher#failed}). */
    public synchronized void failed(int pid, String report) {
        var process = table.get(pid);
        if (process == null) return;
        var info = process.info();
        for (var watcher : watchers) watcher.failed(info, report);
    }

    public synchronized void exiting(int pid) {
        var process = table.get(pid);
        if (process == null || pid == ROOT || process.exiting()) return;
        var wasStopped = process.stopped();
        process.markExiting();
        if (wasStopped) changed(process);
    }

    /**
     * The runtime reports that the process has ended with {@code code} (ended by {@code signal}, or {@code null}):
     * the kernel records it on the process, tells its parent ({@link #reap}) and takes it out of the table
     * ({@link #exit}).
     *
     * @return The id of the TTY no running process uses any more because of this, or -1.
     */
    public synchronized int exited(int pid, int code, @Nullable Signal signal) {
        var process = table.get(pid);
        if (process == null || pid == ROOT) return exit(pid);
        process.setExit(code, signal);
        var info = process.info();
        tellParent(process, new ChildStatus(pid, ChildStatus.EXITED, code, signal == null ? null : signal.name()));
        var released = exit(pid);
        for (var watcher : watchers) watcher.exited(info, code, signal, released);
        return released;
    }

    /** Queue {@code status} for the parent of {@code process}, if it still runs, and wake it. */
    private void tellParent(KernelProcess process, ChildStatus status) {
        var parent = table.get(process.ppid());
        if (parent == null) return;
        parent.inbox().addStatus(status);
        var runtime = parent.runtime();
        if (runtime != null) runtime.wake(ProcessRuntime.Notice.CHILD);
    }

    /**
     * The process has ended: out of the table; its session gives up its TTY. A process that was created and never
     * started is discarded the same way (a failed start).
     *
     * @return The id of the TTY no running process uses any more because of this, or -1.
     */
    public synchronized int exit(int pid) {
        if (pid == ROOT) return -1;
        killDeadlines.remove(pid);
        var process = table.remove(pid);
        if (process == null) {
            var discarded = created.remove(pid);
            var tty = discarded == null ? null : discarded.tty();
            if (tty != null && control.get(tty) instanceof TtyControl state && state.session == pid) control.remove(tty);
            collectStreams();
            return -1;
        }
        process.markEnded();
        collectStreams();
        for (var watcher : watchers) watcher.ended(pid);
        var tty = process.tty();
        if (tty == null) return -1;
        var state = control.get(tty);
        if (state != null && state.session == pid) control.remove(tty);
        var left = users.merge(tty, -1, Integer::sum);
        if (left != null && left > 0) return -1;
        users.remove(tty);
        return tty;
    }

    /** The running process {@code pid} (the root included), or {@code null}. */
    public synchronized @Nullable KernelProcess process(int pid) {
        return table.get(pid);
    }

    /** The process {@code pid}, running or created and not started yet, or {@code null}. */
    public synchronized @Nullable KernelProcess lookup(int pid) {
        var process = table.get(pid);
        return process != null ? process : created.get(pid);
    }

    /**
     * The inbox of the running process {@code pid} (the root included), or {@code null}. A runtime keeps it for its
     * process: reading it needs no lock of the kernel.
     */
    public synchronized @Nullable Inbox inbox(int pid) {
        var process = table.get(pid);
        return process == null ? null : process.inbox();
    }

    /** The state changes of {@code pid}'s children it has not reaped yet; they are taken. */
    public List<ChildStatus> reap(int pid) {
        var inbox = inbox(pid);
        return inbox == null ? List.of() : inbox.takeStatuses();
    }

    /** What {@link #send} did. */
    public enum Delivery {
        SENT,
        /** No such running process ({@code ESRCH}). */
        NO_PROCESS,
        /** Its inbox is full ({@code EAGAIN}). */
        FULL,
    }

    /** Send {@code data} from {@code from} to the process {@code to}'s inbox, and wake it. */
    public synchronized Delivery send(int from, int to, ScriptValue data) {
        var target = table.get(to);
        if (target == null || target.ended()) return Delivery.NO_PROCESS;
        if (!target.inbox().offer(new Message(from, data))) return Delivery.FULL;
        var runtime = target.runtime();
        if (runtime != null) runtime.wake(ProcessRuntime.Notice.MESSAGE);
        return Delivery.SENT;
    }

    /** The running processes, in pid order. */
    public synchronized List<KernelProcess> processes() {
        return List.copyOf(table.values());
    }

    public synchronized void setCwd(int pid, String cwd) {
        var process = lookup(pid);
        if (process != null) process.setCwd(cwd);
    }

    public synchronized void setArgv(int pid, List<String> argv) {
        var process = lookup(pid);
        if (process != null) process.setArgv(argv);
    }

    public synchronized void setService(int pid, @Nullable String service) {
        var process = lookup(pid);
        if (process != null) process.setService(service);
    }

    public synchronized void setBackground(int pid, boolean background) {
        var process = lookup(pid);
        if (process != null) process.setBackground(background);
    }

    // ── TTYs ───────────────────────────────────────────────────────────────────────

    /** The foreground process group of {@code tty}, or {@code null} if no session controls it. */
    public synchronized @Nullable Integer foreground(int tty) {
        var state = control.get(tty);
        return state == null ? null : state.foreground;
    }

    /** Make {@code pgid} the foreground process group of {@code tty} (tcsetpgrp), within its session. */
    public synchronized void setForeground(int tty, int pgid) {
        var state = control.get(tty);
        if (state != null) state.foreground = pgid;
    }

    /** Whether a running process has {@code tty} as its controlling terminal. */
    public synchronized boolean inUse(int tty) {
        return users.getOrDefault(tty, 0) > 0;
    }

    /**
     * Whether what is typed on {@code tty} reaches the process {@code pid}: only processes of its foreground group get
     * it (and those that do not have it as their controlling terminal, or that the kernel does not know).
     */
    public synchronized boolean acceptsInput(int tty, int pid) {
        var state = control.get(tty);
        if (state == null) return true;
        var process = table.get(pid);
        return process == null || process.pgid() == state.foreground || !Integer.valueOf(tty).equals(process.tty());
    }

    // ── Signals ────────────────────────────────────────────────────────────────────

    /** Whether the process {@code pid} listens to {@code signal}, replacing its default action. */
    public synchronized void catchSignal(int pid, Signal signal, boolean caught) {
        var process = table.get(pid);
        if (process != null) process.setCaught(signal, caught);
    }

    /**
     * Send {@code signal} to {@code pid} with its default action unless the process listens to it: {@code SIGKILL},
     * {@code SIGHUP}, {@code SIGINT}, {@code SIGQUIT}, {@code SIGTERM}, {@code SIGUSR1}, {@code SIGUSR2},
     * {@code SIGPIPE} end it; {@code SIGSTOP} and {@code SIGTSTP} stop it; {@code SIGCONT} continues it (and runs its
     * listeners).
     *
     * @return Whether there was such a running process (the root never is).
     */
    public synchronized boolean kill(int pid, Signal signal) {
        var process = table.get(pid);
        if (process == null || pid == ROOT) return false;
        if (process.exiting()) {
            var ends = signal == Signal.SIGKILL || (signal.action() == Signal.Action.TERMINATE && !process.catches(signal));
            if (ends) terminate(process, signal);
            return true;
        }
        var listening = process.catches(signal);
        switch (signal) {
            case SIGKILL -> terminate(process, signal);
            case SIGSTOP -> stop(process);
            case SIGCONT -> {
                resume(process);
                if (listening) deliver(process, signal);
            }
            default -> {
                if (listening) {
                    deliver(process, signal);
                } else if (signal.action() == Signal.Action.STOP) {
                    stop(process);
                } else {
                    terminate(process, signal);
                }
            }
        }
        return true;
    }

    /**
     * Send {@code signal} to every process of the group {@code pgid}, the calling process {@code caller} last (ending
     * it unwinds the calling code).
     *
     * @return Whether the group had a running process.
     */
    public synchronized boolean killGroup(int caller, int pgid, Signal signal) {
        var members = new ArrayList<Integer>();
        for (var process : table.values()) {
            if (process.pgid() == pgid && process.pid() != ROOT) members.add(process.pid());
        }
        for (var pid : members) if (pid != caller) kill(pid, signal);
        if (members.contains(caller)) kill(caller, signal);
        return !members.isEmpty();
    }

    private void terminate(KernelProcess process, Signal signal) {
        var runtime = process.runtime();
        var ended = runtime != null && runtime.terminate(signal);
        // Nothing to end yet: the process gets the signal when it attaches (an exiting one has nothing left to run).
        if (!ended && !process.exiting()) process.setPendingSignal(signal);
    }

    private void stop(KernelProcess process) {
        if (process.stopped()) return;
        process.setStopped(true);
        var runtime = process.runtime();
        if (runtime != null) runtime.stop();
        changed(process);
    }

    private void resume(KernelProcess process) {
        if (!process.stopped()) return;
        process.setStopped(false);
        var runtime = process.runtime();
        if (runtime != null) runtime.resume();
        changed(process);
    }

    private static void deliver(KernelProcess process, Signal signal) {
        var runtime = process.runtime();
        if (runtime != null) runtime.signal(signal);
    }

    /** {@code process} stopped or continues: its watchers and its parent learn of it. */
    private void changed(KernelProcess process) {
        for (var watcher : watchers) watcher.stopped(process.pid(), process.stopped());
        tellParent(process, new ChildStatus(process.pid(), process.stopped() ? ChildStatus.STOPPED : ChildStatus.CONTINUED, 0, null));
    }

    /**
     * Ask {@code pid} to end: {@code SIGTERM} now (and {@code SIGCONT} if it is stopped, so that it can run its
     * listeners), {@code SIGKILL} once {@code graceNanos} have passed if it is still running then ({@link #killOverdue}).
     * The escalation is the kernel's, so it happens after the caller has ended too.
     *
     * @return Whether there was such a running process.
     */
    public synchronized boolean terminate(int pid, long graceNanos) {
        if (!kill(pid, Signal.SIGTERM)) return false;
        var process = table.get(pid);
        if (process != null) {
            if (process.stopped()) kill(pid, Signal.SIGCONT);
            killDeadlines.put(pid, System.nanoTime() + graceNanos);
        }
        return true;
    }

    /** Send {@code SIGKILL} to the processes {@link #terminate} gave a deadline that has passed at {@code now}. */
    public synchronized void killOverdue(long now) {
        if (killDeadlines.isEmpty()) return;
        var overdue = new ArrayList<Integer>();
        for (var entry : killDeadlines.entrySet()) {
            if (now - entry.getValue() >= 0) overdue.add(entry.getKey());
        }
        for (var pid : overdue) {
            killDeadlines.remove(pid);
            kill(pid, Signal.SIGKILL);
        }
    }

    /** End {@code pid} at once without running its code (the watchdog's hard action), as {@code SIGKILL}. */
    public synchronized void forceKill(int pid) {
        var process = table.get(pid);
        if (process == null || pid == ROOT) return;
        var runtime = process.runtime();
        var ended = runtime != null && runtime.close();
        if (!ended && !process.exiting()) process.setPendingSignal(Signal.SIGKILL);
    }

    // ── Input ──────────────────────────────────────────────────────────────────────

    /** From now on Ctrl+C and Ctrl+Z are signals for a TTY's foreground group (the OS calls it at boot). */
    public synchronized void handleSignals() {
        signalsHandled = true;
    }

    /**
     * Called by the OS once it is up (its services started, the first shell spawned). Until then the root boots: the
     * machine may give its work a longer time budget, as loading the OS on a cold JVM may take a while.
     */
    public synchronized void endBoot() {
        if (bootEnded < 0) bootEnded = System.nanoTime();
    }

    /**
     * Whether work of the root that began at {@code since} ({@link System#nanoTime}) belongs to the boot: it began
     * before {@link #endBoot}. Without an OS (a test) the root boots as long as it runs.
     */
    public synchronized boolean bootingAt(long since) {
        return bootEnded < 0 || since - bootEnded < 0;
    }

    /**
     * Route an event before the machine dispatches it: Ctrl+C ({@value TERMINATE_EVENT}) becomes {@code SIGINT} and
     * Ctrl+Z ({@value SUSPEND_EVENT}) {@code SIGTSTP} for the foreground process group of the TTY, once
     * {@linkplain #handleSignals signals are handled}. The machine still dispatches the event to its listeners.
     *
     * @return Whether the kernel acted on it.
     */
    public synchronized boolean routeInput(String event, @Nullable Object @Nullable [] arguments) {
        if (!signalsHandled) return false;
        Signal signal;
        if (TERMINATE_EVENT.equals(event)) {
            signal = Signal.SIGINT;
        } else if (SUSPEND_EVENT.equals(event)) {
            signal = Signal.SIGTSTP;
        } else {
            return false;
        }
        var tty = arguments != null && arguments.length > 0 && arguments[0] instanceof Number n ? n.intValue() : 0;
        if (tty == 0) tty = visibleTty.getAsInt();
        var state = control.get(tty);
        if (state == null) return false;
        // A failure of the runtime is the machine's to handle.
        killGroup(ROOT, state.foreground, signal);
        return true;
    }
}
