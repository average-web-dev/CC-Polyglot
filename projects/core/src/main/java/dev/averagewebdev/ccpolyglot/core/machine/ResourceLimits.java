// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import dev.averagewebdev.ccpolyglot.core.CoreConfig;

/**
 * The resource limits a {@link LanguageRuntime} applies to a process, in the language's own terms where it has them.
 *
 * @param maxStringLength    The longest string, in characters.
 * @param maxBufferSize      The largest binary buffer, in bytes.
 * @param maxProcesses       How many processes the computer may run at once.
 * @param pipeCapacity       How many bytes a pipe holds before its writer has to wait.
 */
public record ResourceLimits(int maxStringLength, int maxBufferSize, int maxProcesses, int pipeCapacity) {
    /** The limits of the server's configuration ({@link CoreConfig}), read now. */
    public static ResourceLimits fromConfig() {
        return new ResourceLimits(
            CoreConfig.jsMaxStringLength, CoreConfig.jsMaxArrayBufferSize, CoreConfig.maxProcesses, CoreConfig.pipeCapacity
        );
    }
}
