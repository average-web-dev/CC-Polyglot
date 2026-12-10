// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import org.jspecify.annotations.Nullable;

/**
 * A turtle command that runs over several server ticks, such as digging a block that takes time to break. A command
 * starts one with {@link TurtleBrain#continueOver(ActiveCommand)}; the turtle then ticks it once per server tick, and
 * the queue waits behind it, until it returns its result or is aborted.
 */
public interface ActiveCommand {
    /**
     * Run one tick.
     *
     * @return The command's result once it is done, or {@code null} to continue on the next tick.
     */
    @Nullable
    TurtleCommandResult tick();

    /**
     * Stop early: the turtle was removed or unloaded, or the process that queued the command ended. Undo anything
     * visible (break progress, an item held in use). No result is reported.
     */
    void abort();
}
