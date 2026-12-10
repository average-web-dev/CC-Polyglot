// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.detail.BlockReference;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;

public class TurtleInspectCommand implements TurtleCommand {
    private final InteractDirection direction;

    public TurtleInspectCommand(InteractDirection direction) {
        this.direction = direction;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        // Get world direction from direction
        var direction = this.direction.toWorldDir(turtle);

        // Check if thing in front is air or not
        var world = turtle.getLevel();
        var oldPosition = turtle.getPosition();
        var newPosition = oldPosition.relative(direction);

        var block = new BlockReference(world, newPosition);
        if (block.state().isAir()) return TurtleCommandResult.nothing(null, "No block to inspect");

        var table = VanillaDetailRegistries.BLOCK_IN_WORLD.getDetails(block);

        return TurtleCommandResult.success(new Object[]{ table });

    }
}
