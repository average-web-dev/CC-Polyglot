// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.shared.turtle.core;

import dev.averagewebdev.ccrhino.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccrhino.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccrhino.api.turtle.TurtleCommand;
import dev.averagewebdev.ccrhino.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccrhino.impl.TurtleRefuelHandlers;

public class TurtleRefuelCommand implements TurtleCommand {
    private final int limit;

    public TurtleRefuelCommand(int limit) {
        this.limit = limit;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        var slot = turtle.getSelectedSlot();
        var stack = turtle.getInventory().getItem(slot);
        if (stack.isEmpty()) return TurtleCommandResult.failure("No items to combust");

        var refuelled = TurtleRefuelHandlers.refuel(turtle, stack, slot, limit);
        if (refuelled.isEmpty()) return TurtleCommandResult.failure("Items not combustible");

        var newFuel = refuelled.getAsInt();
        if (newFuel != 0) {
            turtle.addEnergy(newFuel);
            turtle.playAnimation(TurtleAnimation.WAIT);
        }

        return TurtleCommandResult.success();
    }
}
