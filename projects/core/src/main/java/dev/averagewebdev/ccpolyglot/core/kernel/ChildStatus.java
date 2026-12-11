// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import org.jspecify.annotations.Nullable;

/**
 * A change of a child's state, for its parent ({@link Kernel#reap}, {@code internal/kernel.waitChild}).
 *
 * @param pid    The child.
 * @param state  {@value #EXITED}, {@value #STOPPED} or {@value #CONTINUED}.
 * @param code   The exit code ({@value #EXITED}; 128 + n for signal n).
 * @param signal The name of the signal that ended it ({@value #EXITED}), or {@code null}.
 */
public record ChildStatus(int pid, String state, int code, @Nullable String signal) {
    public static final String EXITED = "exited";
    public static final String STOPPED = "stopped";
    public static final String CONTINUED = "continued";

    public boolean exited() {
        return state.equals(EXITED);
    }
}
