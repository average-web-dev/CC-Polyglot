// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;
import org.jspecify.annotations.Nullable;

/**
 * The host of one computer's processes: it starts the root process with the init the firmware chose
 * ({@link Kernel#startRoot}) and delivers events to the computer's processes. The {@link Kernel} drives it and owns the
 * process model; the machine hands the kernel a {@link ProcessRuntime} per process (Phase 18.1).
 * <p>
 * The implementation runs each process on a thread of its own; tests use simpler machines that run on the caller's
 * thread.
 */
public interface IMachine {
    /** How much of a program {@link #firstLine} reads. */
    int FIRST_LINE_LIMIT = 256;

    /**
     * Resume the machine, either starting it or delivering the next event.
     * <p>
     * This should destroy the machine if it failed to execute successfully.
     *
     * @param eventName The name of the event. This is {@code null} when first starting the machine. Note, this may
     *                  do nothing if it does not match the event filter.
     * @param arguments The arguments for this event.
     * @return The result of this step. Will either be OK, or the error message that occurred when executing.
     */
    MachineResult handleEvent(@Nullable String eventName, @Nullable Object @Nullable [] arguments);

    /**
     * Print some information about the internal execution state.
     * <p>
     * This function is purely intended for debugging, its output should not be relied on in any way.
     *
     * @param out The buffer to write to.
     */
    void printExecutionState(StringBuilder out);

    /**
     * Close the machine, aborting any running functions and deleting the internal state.
     */
    void close();

    /**
     * Whether the machine runs its processes on threads of its own, each taking the computer's
     * {@link dev.averagewebdev.ccpolyglot.core.kernel.CpuPermit} itself. Otherwise the whole computer runs on the
     * caller's thread in {@link #handleEvent}, and the kernel holds the permit for it as the root process (the test
     * machines).
     */
    default boolean ownsThreads() {
        return false;
    }

    /**
     * The runtime of {@code language} on this computer, made on first use: what the kernel starts a process of that
     * language with ({@link Kernel#start(int, Kernel.Exec)}).
     *
     * @param language The language, as the registry resolved it.
     * @return Its runtime.
     * @throws MachineException If the machine cannot run that language.
     */
    default LanguageRuntime runtime(LanguageProvider language) throws MachineException {
        throw new MachineException("This computer runs no programs of language " + language.id());
    }

    /**
     * The first line of a program on the computer, for the language registry (a shebang).
     *
     * @param path The program's absolute path.
     * @return The line (at most a few hundred characters), or {@code null} if the file does not exist or cannot be read.
     */
    default @Nullable String firstLine(String path) {
        return null;
    }

    interface Factory {
        /**
         * Attempt to create a machine.
         *
         * @param environment The environment under which to create the machine.
         * @param init        What the root process runs: the init the firmware chose. The machine starts it when it
         *                    first runs ({@link Kernel#startRoot}).
         * @return The successfully created machine.
         * @throws MachineException An error occurred while creating the machine.
         */
        IMachine create(MachineEnvironment environment, Kernel.Exec init) throws MachineException;

        /**
         * Prepare the engines in the background, so that the first computer boots without paying for it (and its boot
         * does not run into the time limit on a cold, busy server). Called when the server starts; returns at once.
         */
        default void warmUp() {
        }
    }
}
