// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.kernel;

/**
 * The engine's side of one process: how the {@link Kernel} delivers what it decided. The kernel calls these from
 * inside the engine (on Rhino while the computer's context is entered), never concurrently for one computer.
 * <p>
 * On Rhino ({@code RhinoProcess}) a process is a job's thread tree in the computer's single context; on GraalJS
 * (Phase 18.2) it will be a context of its own on a virtual thread.
 */
public interface ProcessRuntime {
    /**
     * End the process at once because of {@code signal} (its default action), wherever it is blocked: it ends with
     * exit code 128 + the number. When the process calling the kernel is this one, the calling code is unwound too.
     *
     * @return Whether there was running code to end. {@code false} before the process ran anything: the kernel then
     * keeps the signal pending until it {@linkplain Kernel#attach attaches}.
     */
    boolean terminate(Signal signal);

    /** Stop the process ({@code SIGSTOP}, {@code SIGTSTP}): nothing of it runs, what becomes due is held back. */
    void stop();

    /** Continue the process ({@code SIGCONT}): what was held back runs, in order. */
    void resume();

    /** Run the process's own listeners of {@code signal} ({@code process.on(signal)}), soon, in the process. */
    void signal(Signal signal);

    /** The watchdog's soft action: abort the JS this process is running now, and only that. */
    void interrupt();

    /**
     * The watchdog's hard action: end the process at once, without running any of its code.
     *
     * @return Whether there was running code to end (see {@link #terminate}).
     */
    boolean close();
}
