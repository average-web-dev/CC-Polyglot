// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.shared.turtle.core;

import dev.averagewebdev.ccrhino.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccrhino.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccrhino.api.turtle.TurtleCommand;
import dev.averagewebdev.ccrhino.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccrhino.shared.util.InventoryUtil;

public class TurtleTransferToCommand implements TurtleCommand {
    private final int slot;
    private final int quantity;

    public TurtleTransferToCommand(int slot, int limit) {
        this.slot = slot;
        quantity = limit;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        // Take stack
        var stack = turtle.getInventory().removeItem(turtle.getSelectedSlot(), quantity);
        if (stack.isEmpty()) {
            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success();
        }

        // Store stack
        var remainder = InventoryUtil.storeItemsIntoSlot(turtle.getInventory(), stack, slot);
        if (!remainder.isEmpty()) {
            // Put the remainder back
            InventoryUtil.storeItemsIntoSlot(turtle.getInventory(), remainder, turtle.getSelectedSlot());
        }

        // Return true if we moved anything
        if (remainder != stack) {
            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success();
        } else {
            return TurtleCommandResult.failure("No space for items");
        }
    }
}
