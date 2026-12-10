// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import dev.averagewebdev.ccpolyglot.core.kernel.ProcessRuntime;

/**
 * A language's runtime on one computer, made by its {@link LanguageProvider}: the only way the kernel starts a
 * process of that language. The kernel then talks to the process through the {@link ProcessRuntime} it gets back, and
 * the runtime reports how the process ended with {@link Kernel#exited}.
 * <p>
 * Phase 19.2 adds the guest of a host process; 19.5 makes {@link Kernel} call {@link #start} for every process it
 * starts. Until then the JS machine starts its processes itself.
 */
public interface LanguageRuntime {
    /**
     * Start the process the kernel created as {@link StartRequest#pid()}: run {@link StartRequest#program()} in it.
     *
     * @param request What to run, and with which streams and limits.
     * @return The process's runtime, through which the kernel delivers signals, stops and ends it.
     * @throws MachineException If the process could not be started. The message is shown to the user.
     */
    ProcessRuntime start(StartRequest request) throws MachineException;
}
