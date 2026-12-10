// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import net.minecraft.world.item.ItemStack;

public class TurtleCompareToCommand implements TurtleCommand {
    private final int slot;

    public TurtleCompareToCommand(int slot) {
        this.slot = slot;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        var selectedStack = turtle.getInventory().getItem(turtle.getSelectedSlot());
        var stack = turtle.getInventory().getItem(slot);
        return ItemStack.isSameItemSameComponents(selectedStack, stack)
            ? TurtleCommandResult.success()
            : TurtleCommandResult.failure();
    }
}
