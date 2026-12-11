// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.util.WorldUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LevelEvent;

public class TurtleDropCommand implements TurtleCommand {
    private final InteractDirection direction;
    private final int quantity;

    public TurtleDropCommand(InteractDirection direction, int quantity) {
        this.direction = direction;
        this.quantity = quantity;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        // Dropping nothing is easy
        if (quantity == 0) {
            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success(new Object[]{ 0 });
        }

        // Get world direction from direction
        var direction = this.direction.toWorldDir(turtle);

        // Get inventory for thing in front
        var world = turtle.getLevel();
        var oldPosition = turtle.getPosition();
        var newPosition = oldPosition.relative(direction);
        var side = direction.getOpposite();

        var inventory = PlatformHelper.get().getContainer((ServerLevel) world, newPosition, side);

        int transferred;
        if (inventory != null) {
            transferred = TurtleUtil.getInventory(turtle).moveTo(turtle.getSelectedSlot(), inventory, quantity);
        } else {
            var stack = turtle.getInventory().removeItem(turtle.getSelectedSlot(), quantity);
            if (stack.isEmpty()) {
                transferred = ItemContainer.NO_ITEMS;
            } else {
                // Drop the item into the world
                turtle.getInventory().setChanged();
                transferred = stack.getCount();

                WorldUtil.dropItemStack(world, oldPosition, direction, stack);
                world.globalLevelEvent(LevelEvent.SOUND_DISPENSER_DISPENSE, newPosition, 0);
            }
        }

        return switch (transferred) {
            case ItemContainer.NO_SPACE -> TurtleCommandResult.failure(TurtleErrorCodes.NO_SPACE, "No space for items");
            case ItemContainer.NO_ITEMS -> TurtleCommandResult.nothing(0, "No items to drop");
            default -> {
                turtle.playAnimation(TurtleAnimation.WAIT);
                yield TurtleCommandResult.success(new Object[]{ transferred });
            }
        };
    }
}
