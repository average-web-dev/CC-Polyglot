// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.shared.turtle.core;

import dev.averagewebdev.ccrhino.api.turtle.TurtleCommand;

public record TurtleCommandQueueEntry(long taskId, TurtleCommand command) {
}
