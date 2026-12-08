// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.kernel;

import dev.averagewebdev.ccrhino.core.computer.TimeoutState;

/**
 * Ends runaway processes, one at a time: a process that holds the {@link CpuPermit} for longer than the soft budget is
 * {@linkplain ProcessRuntime#interrupt() interrupted}; if it still holds it after the hard budget, it is
 * {@linkplain Kernel#forceKill killed}. Only that process: the rest of the computer keeps running.
 * <p>
 * On Rhino the computer-wide {@link TimeoutState} does this job (the safepoint aborts the running code, a hard abort
 * closes the machine), as the whole computer runs on one thread and the permit is held by the root process. The
 * per-process watchdog runs once processes have threads of their own (Phase 18.2).
 */
public final class Watchdog {
    /** What {@link #check} did. */
    public enum Verdict {
        /** Nothing: nobody holds the permit, or not for long. */
        NONE,
        /** The holder was interrupted. */
        INTERRUPTED,
        /** The holder was killed. */
        KILLED,
        /** The root process ran away: the computer has to be stopped (there is no process to end alone). */
        ROOT,
    }

    private final Kernel kernel;
    private final long softNanos;
    private final long hardNanos;
    /** The acquisition ({@link CpuPermit#heldSince()}) of the holder that was interrupted last. */
    private long interrupted = Long.MIN_VALUE;

    /** A watchdog with the budgets of {@link TimeoutState}. */
    public Watchdog(Kernel kernel) {
        this(kernel, TimeoutState.TIMEOUT, TimeoutState.TIMEOUT + TimeoutState.ABORT_TIMEOUT);
    }

    public Watchdog(Kernel kernel, long softNanos, long hardNanos) {
        this.kernel = kernel;
        this.softNanos = softNanos;
        this.hardNanos = hardNanos;
    }

    /** Look at the permit's holder at {@code now} ({@link System#nanoTime()}) and act. */
    public Verdict check(long now) {
        var permit = kernel.permit();
        var pid = permit.holder();
        if (pid == CpuPermit.NONE) return Verdict.NONE;
        var since = permit.heldSince();
        var held = now - since;
        if (held < softNanos) return Verdict.NONE;
        if (pid == Kernel.ROOT) return held >= hardNanos ? Verdict.ROOT : Verdict.NONE;

        var process = kernel.process(pid);
        var runtime = process == null ? null : process.runtime();
        if (runtime == null) return Verdict.NONE;
        if (held >= hardNanos) {
            kernel.forceKill(pid);
            return Verdict.KILLED;
        }
        if (interrupted == since) return Verdict.NONE;
        interrupted = since;
        runtime.interrupt();
        return Verdict.INTERRUPTED;
    }
}
