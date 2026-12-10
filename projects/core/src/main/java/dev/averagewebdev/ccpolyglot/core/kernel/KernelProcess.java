// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import dev.averagewebdev.ccpolyglot.core.machine.Stdio;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * A process in the {@link Kernel}'s table: a running program, a service, a shell; pid 0 is the root process (the init
 * of the OS). Its own state in its language (streams, listeners) lives in its runtime; this is what the kernel decides with.
 */
public final class KernelProcess {
    private static final Stdio NONE = new Stdio.None();

    private final int pid;
    private final int ppid;
    private final int pgid;
    private final int sid;
    private final @Nullable Integer tty;
    private final long startTime;
    private List<String> argv;
    private String cwd;
    private @Nullable String service;
    private boolean background;
    private boolean stopped;
    private boolean started;
    private boolean exiting;
    private boolean ended;
    private final Set<Signal> caught = EnumSet.noneOf(Signal.class);
    private @Nullable Signal pendingSignal;
    private @Nullable ProcessRuntime runtime;
    private @Nullable Integer exitCode;
    private @Nullable Signal exitSignal;
    private final Inbox inbox = new Inbox();
    private Stdio stdin = NONE;
    private Stdio stdout = NONE;
    private Stdio stderr = NONE;
    private Kernel.@Nullable Exec exec;

    KernelProcess(int pid, int ppid, int pgid, int sid, @Nullable Integer tty, List<String> argv, String cwd,
                  boolean background, long startTime) {
        this.pid = pid;
        this.ppid = ppid;
        this.pgid = pgid;
        this.sid = sid;
        this.tty = tty;
        this.argv = List.copyOf(argv);
        this.cwd = cwd;
        this.background = background;
        this.startTime = startTime;
    }

    public int pid() {
        return pid;
    }

    /** The process that started this one (0: the root). */
    public int ppid() {
        return ppid;
    }

    /** The process group: signalled together, and what a TTY's foreground is made of. */
    public int pgid() {
        return pgid;
    }

    /** The session: a shell, a service, a program on another TTY start one. */
    public int sid() {
        return sid;
    }

    /** The controlling TTY (its native id), or {@code null}. */
    public @Nullable Integer tty() {
        return tty;
    }

    /** When it was created, in milliseconds since the epoch. */
    public long startTime() {
        return startTime;
    }

    public List<String> argv() {
        return argv;
    }

    public String cwd() {
        return cwd;
    }

    /** The service it runs as, if any. */
    public @Nullable String service() {
        return service;
    }

    /** Started in the background by a shell ({@code cmd &}, {@code bg}): it leaves its TTY's modes alone. */
    public boolean background() {
        return background;
    }

    /** Stopped ({@code SIGSTOP}, {@code SIGTSTP}) until {@code SIGCONT}. */
    public boolean stopped() {
        return stopped;
    }

    /**
     * Its code has ended and it only runs its exit listeners now: it cannot be stopped,
     * and only signals that end it reach it.
     */
    public boolean exiting() {
        return exiting;
    }

    /** Whether it is in the process table: started and not ended yet. */
    public boolean running() {
        return started && !ended;
    }

    /** Whether it listens to {@code signal}, which then replaces the default action. */
    public boolean catches(Signal signal) {
        return signal.catchable() && caught.contains(signal);
    }

    /** Its exit code, once its runtime {@linkplain Kernel#exited reported} it; {@code null} before. */
    public @Nullable Integer exitCode() {
        return exitCode;
    }

    /** The signal that ended it, if one did (its exit code is then 128 + its number). */
    public @Nullable Signal exitSignal() {
        return exitSignal;
    }

    /** Its children's state changes and its messages, waiting for it. */
    public Inbox inbox() {
        return inbox;
    }

    /** What it reads its input from ({@link Stdio.None} for the root and before it started). */
    public Stdio stdin() {
        return stdin;
    }

    /** Where its output goes. */
    public Stdio stdout() {
        return stdout;
    }

    /** Where its errors go. */
    public Stdio stderr() {
        return stderr;
    }

    /** What it was started with ({@link Kernel#start(int, Kernel.Exec)}), or {@code null} (the root, not started). */
    public Kernel.@Nullable Exec exec() {
        return exec;
    }

    /** Its runtime, once it {@linkplain Kernel#attach attached}. */
    public @Nullable ProcessRuntime runtime() {
        return runtime;
    }

    void setArgv(List<String> argv) {
        this.argv = List.copyOf(argv);
    }

    void setCwd(String cwd) {
        this.cwd = cwd;
    }

    void setService(@Nullable String service) {
        this.service = service;
    }

    void setBackground(boolean background) {
        this.background = background;
    }

    void setStopped(boolean stopped) {
        this.stopped = stopped;
    }

    void setExec(Kernel.Exec exec) {
        this.exec = exec;
        stdin = exec.stdin();
        stdout = exec.stdout();
        stderr = exec.stderr();
    }

    /** The streams it uses: its standard streams and its controlling TTY. */
    void collectStreams(Set<Stdio> used) {
        used.add(stdin);
        used.add(stdout);
        used.add(stderr);
        if (tty != null) used.add(new Stdio.Tty(tty));
    }

    void markStarted() {
        started = true;
    }

    void setExit(int code, @Nullable Signal signal) {
        exitCode = code;
        exitSignal = signal;
    }

    void markEnded() {
        ended = true;
        stopped = false;
    }

    void markExiting() {
        exiting = true;
        stopped = false;
        pendingSignal = null;
    }

    boolean ended() {
        return ended;
    }

    void setCaught(Signal signal, boolean caught) {
        if (caught) {
            this.caught.add(signal);
        } else {
            this.caught.remove(signal);
        }
    }

    @Nullable
    Signal takePendingSignal() {
        var signal = pendingSignal;
        pendingSignal = null;
        return signal;
    }

    void setPendingSignal(Signal signal) {
        // SIGKILL wins over whatever was pending.
        if (pendingSignal == null || signal == Signal.SIGKILL) pendingSignal = signal;
    }

    void setRuntime(ProcessRuntime runtime) {
        this.runtime = runtime;
    }

    /** A snapshot for programs ({@code system.processes()}). */
    public ProcessInfo info() {
        return new ProcessInfo(pid, ppid, pgid, sid, argv, cwd, tty, startTime, stopped ? "stopped" : "running", service);
    }

    @Override
    public String toString() {
        return "KernelProcess[pid=" + pid + ", pgid=" + pgid + ", sid=" + sid + ", argv=" + argv + "]";
    }
}
