// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine;

import dev.averagewebdev.ccrhino.core.kernel.Kernel;
import dev.averagewebdev.ccrhino.core.kernel.ProcessRuntime;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;

/**
 * The engine's host of one computer: it boots the bios as the root process and delivers events to the computer's
 * processes. The {@link Kernel} drives it and owns the process model; the machine hands the kernel a
 * {@link ProcessRuntime} per process (Phase 18.1).
 * <p>
 * Implementations: {@link JSMachine} (Rhino: one context for every process) and {@code GraalJSMachine} (GraalJS, Phase
 * 18.2: a context and a virtual thread per process). The engine is chosen by {@link MachineEngines#selected()}.
 */
public interface IMachine {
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
     * {@link dev.averagewebdev.ccrhino.core.kernel.CpuPermit} itself (GraalJS). Otherwise the whole computer runs on the
     * caller's thread in {@link #handleEvent}, and the kernel holds the permit for it as the root process (Rhino).
     */
    default boolean ownsThreads() {
        return false;
    }

    interface Factory {
        /**
         * Attempt to create a machine.
         *
         * @param environment The environment under which to create the machine.
         * @param bios        The {@link InputStream} which contains the initial script to run. This should be used to
         *                    load the script - it should <em>NOT</em> be executed.
         * @return The successfully created machine, or an error.
         * @throws IOException      If reading the underlying {@link InputStream} failed.
         * @throws MachineException An error occurred while creating the machine.
         */
        IMachine create(MachineEnvironment environment, InputStream bios) throws IOException, MachineException;

        /**
         * The directory of the bios and ROM the machines of this factory run: {@code data/cc_rhino/<dir>/} in the mod,
         * {@code <dir>/} below {@code -Dcc-rhino.rom-dir}. Each engine has a build of the ROM of its own (Phase 18.4)
         * until Rhino leaves (18.7).
         *
         * @return The directory's name, {@link MachineEngines#RHINO_ROM} unless the factory says otherwise.
         */
        default String romDirectory() {
            return MachineEngines.RHINO_ROM;
        }

        /**
         * The name of the engine this factory's machines run on, as {@link MachineEngines#byName} takes it.
         *
         * @return The engine's name, {@link MachineEngines#RHINO} unless the factory says otherwise.
         */
        default String name() {
            return MachineEngines.RHINO;
        }

        /**
         * Prepare the engine in the background, so that the first computer boots without paying for it (and its boot
         * does not run into the time limit on a cold, busy server). Called when the server starts; returns at once.
         */
        default void warmUp() {
        }
    }
}
