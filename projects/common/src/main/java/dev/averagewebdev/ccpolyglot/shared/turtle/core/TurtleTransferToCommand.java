// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.util.InventoryUtil;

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
            return TurtleCommandResult.nothing(0, "No items to transfer");
        }

        // Store stack
        var taken = stack.getCount();
        var remainder = InventoryUtil.storeItemsIntoSlot(turtle.getInventory(), stack, slot);
        if (!remainder.isEmpty()) {
            // Put the remainder back
            InventoryUtil.storeItemsIntoSlot(turtle.getInventory(), remainder, turtle.getSelectedSlot());
        }

        // Return true if we moved anything
        if (remainder != stack) {
            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success(new Object[]{ taken - remainder.getCount() });
        } else {
            return TurtleCommandResult.failure(TurtleErrorCodes.NO_SPACE, "No space for items");
        }
    }
}
