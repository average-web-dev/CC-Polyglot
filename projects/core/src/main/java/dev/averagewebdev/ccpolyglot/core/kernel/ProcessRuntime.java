// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

/**
 * The runtime's side of one process: how the {@link Kernel} delivers what it decided, never concurrently for one
 * computer. A language runtime gives each process one when it starts it.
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

    /** Run the process's own listeners of {@code signal} (the ones it {@linkplain Kernel#catchSignal caught}), soon, in the process. */
    void signal(Signal signal);

    /** The watchdog's soft action: abort the code this process is running now, and only that. */
    void interrupt();

    /**
     * The watchdog's hard action: end the process at once, without running any of its code.
     *
     * @return Whether there was running code to end (see {@link #terminate}).
     */
    boolean close();

    /** What the kernel tells a process about its {@link KernelProcess#inbox() inbox}. */
    enum Notice {
        /** A child changed state ({@link Kernel#reap}). */
        CHILD,
        /** A message arrived ({@link Kernel#send}). */
        MESSAGE,
    }

    /**
     * Something arrived in the process's inbox: wake what waits for it. Called under the kernel's lock, so it only
     * records and wakes. The root process gets these too.
     */
    void wake(Notice notice);
}
