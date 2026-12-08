// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccrhino.shared.turtle.core;

import dev.averagewebdev.ccrhino.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccrhino.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccrhino.api.turtle.TurtleCommand;
import dev.averagewebdev.ccrhino.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccrhino.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccrhino.shared.turtle.upgrades.TurtleInventoryCrafting;

public class TurtleCraftCommand implements TurtleCommand {
    private final int limit;

    public TurtleCraftCommand(int limit) {
        this.limit = limit;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        // Craft the item
        var results = TurtleInventoryCrafting.craft(turtle, limit);
        if (results == null) return TurtleCommandResult.failure("No matching recipes");

        // Store or drop any remainders
        for (var stack : results) TurtleUtil.storeItemOrDrop(turtle, stack);
        turtle.getInventory().setChanged();

        if (!results.isEmpty()) turtle.playAnimation(TurtleAnimation.WAIT);
        return TurtleCommandResult.success();
    }
}
