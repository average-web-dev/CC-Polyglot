// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.crafting;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;
import dev.averagewebdev.ccpolyglot.shared.util.InventoryUtil;
import net.minecraft.server.level.ServerLevel;

/**
 * What a turtle does with its crafting grid (#97 P3): moving items between the inventory and the grid, and crafting.
 * Each is a queued command, so it takes a tick (decided for now; to make the moves instant, run them directly as
 * {@code transferTo} does).
 */
public final class TurtleGridCommand {
    private TurtleGridCommand() {
    }

    private interface GridAction {
        TurtleCommandResult run(TurtleAccessInternal turtle, CraftingGrid grid);
    }

    private static TurtleCommand withGrid(GridAction action) {
        return access -> {
            var turtle = (TurtleAccessInternal) access;
            var crafting = turtle.getCrafting();
            if (!crafting.present()) return TurtleCommandResult.failure(TurtleErrorCodes.NO_CRAFTING, "The turtle has no crafting grid");
            return action.run(turtle, crafting.grid());
        };
    }

    /**
     * Move items from the selected slot into a grid slot.
     *
     * @param gridSlot The grid slot.
     * @param limit    The most items to move.
     * @return The command, whose result is the number of items moved.
     */
    public static TurtleCommand put(int gridSlot, int limit) {
        return withGrid((turtle, grid) -> {
            var inventory = turtle.getInventory();
            var stack = inventory.removeItem(turtle.getSelectedSlot(), limit);
            if (stack.isEmpty()) return TurtleCommandResult.nothing(0, "No items to transfer");

            var taken = stack.getCount();
            var remainder = InventoryUtil.storeItemsIntoSlot(grid, stack, gridSlot);
            if (!remainder.isEmpty()) InventoryUtil.storeItemsIntoSlot(inventory, remainder, turtle.getSelectedSlot());
            if (remainder.getCount() == taken) return TurtleCommandResult.failure(TurtleErrorCodes.NO_SPACE, "No space for items");

            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success(new Object[]{ taken - remainder.getCount() });
        });
    }

    /**
     * Move items from a grid slot into the selected slot, or the next ones with room.
     *
     * @param gridSlot The grid slot.
     * @param limit    The most items to move.
     * @return The command, whose result is the number of items moved.
     */
    public static TurtleCommand take(int gridSlot, int limit) {
        return withGrid((turtle, grid) -> {
            var stack = grid.removeItem(gridSlot, limit);
            if (stack.isEmpty()) return TurtleCommandResult.nothing(0, "No items to transfer");

            var taken = stack.getCount();
            var remainder = InventoryUtil.storeItemsFromOffset(turtle.getInventory(), stack, turtle.getSelectedSlot());
            if (!remainder.isEmpty()) InventoryUtil.storeItemsIntoSlot(grid, remainder, gridSlot);
            if (remainder.getCount() == taken) return TurtleCommandResult.failure(TurtleErrorCodes.NO_SPACE, "No space for items");

            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success(new Object[]{ taken - remainder.getCount() });
        });
    }

    /**
     * Move everything in the grid into the inventory, from the selected slot on.
     *
     * @return The command, whose result is the number of items moved; it fails if items stay in the grid.
     */
    public static TurtleCommand clear() {
        return withGrid((turtle, grid) -> {
            var moved = 0;
            var left = false;
            for (var slot = 0; slot < grid.getContainerSize(); slot++) {
                var stack = grid.removeItemNoUpdate(slot);
                if (stack.isEmpty()) continue;
                var count = stack.getCount();
                var remainder = InventoryUtil.storeItemsFromOffset(turtle.getInventory(), stack, turtle.getSelectedSlot());
                moved += count - remainder.getCount();
                if (!remainder.isEmpty()) {
                    grid.setItem(slot, remainder);
                    left = true;
                }
            }
            grid.setChanged();

            if (moved > 0) turtle.playAnimation(TurtleAnimation.WAIT);
            if (left) return TurtleCommandResult.failure(TurtleErrorCodes.NO_SPACE, "No space for items");
            return moved == 0 ? TurtleCommandResult.nothing(0, "The crafting grid is empty") : TurtleCommandResult.success(new Object[]{ moved });
        });
    }

    /**
     * Craft with the items in the grid. The results go into the inventory from the selected slot on, and are dropped if
     * it is full.
     *
     * @param limit The most crafts; {@code 0} only checks that a recipe matches.
     * @return The command.
     */
    public static TurtleCommand craft(int limit) {
        return withGrid((turtle, grid) -> {
            if (!(turtle.getLevel() instanceof ServerLevel level)) return TurtleCommandResult.failure();
            var results = grid.craft(level, limit);
            if (results == null) return TurtleCommandResult.failure(TurtleErrorCodes.NO_RECIPE, "No matching recipes");

            for (var stack : results) TurtleUtil.storeItemOrDrop(turtle, stack);
            turtle.getInventory().setChanged();

            if (!results.isEmpty()) turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success();
        });
    }
}
