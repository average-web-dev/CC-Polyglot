// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.core.kernel.Kernel;
import org.jspecify.annotations.Nullable;

/**
 * A queued turtle command and the process that queued it ({@code pid} of {@code kernel}, which is {@code null} without
 * one): the command is dropped if that process ends before the command starts.
 */
public record TurtleCommandQueueEntry(long taskId, TurtleCommand command, @Nullable Kernel kernel, int pid) {
}
