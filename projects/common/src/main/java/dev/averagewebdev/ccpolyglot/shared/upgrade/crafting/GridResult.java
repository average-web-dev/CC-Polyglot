// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade.crafting;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;

/**
 * The result of a crafting grid for a player who has the carrier's screen open, as a crafting table shows it. On the
 * server it follows the grid while the screen is open: the grid is shared with the carrier's scripts, so it may change
 * from either side. The client gets the result synced.
 */
public final class GridResult implements ContainerListener {
    private final CraftingGrid grid;
    private final ResultContainer result = new ResultContainer();
    private final Player player;

    public GridResult(CraftingGrid grid, Player player) {
        this.grid = grid;
        this.player = player;
    }

    /** Start following the grid; on the client this does nothing. */
    public void open() {
        if (!(player instanceof ServerPlayer)) return;
        grid.addListener(this);
        update();
    }

    /** Stop following the grid, once the screen is closed. */
    public void close() {
        if (player instanceof ServerPlayer) grid.removeListener(this);
    }

    /**
     * The slot that shows the result, taken as from a crafting table.
     *
     * @param x     The slot's x.
     * @param y     The slot's y.
     * @param shown Whether the slot is shown.
     * @return The slot.
     */
    public ResultSlot slot(int x, int y, BooleanSupplier shown) {
        return new ResultSlot(player, grid, result, 0, x, y) {
            @Override
            public boolean isActive() {
                return shown.getAsBoolean();
            }
        };
    }

    /**
     * Whether a slot is the result slot, which double-click collecting skips as a crafting table's does.
     *
     * @param container The slot's container.
     * @return Whether it is the result's.
     */
    public boolean isResult(Container container) {
        return container == result;
    }

    @Override
    public void containerChanged(Container container) {
        update();
    }

    private void update() {
        if (!(player instanceof ServerPlayer serverPlayer)) return;
        var level = serverPlayer.serverLevel();
        var holder = grid.findRecipe(level);
        var stack = ItemStack.EMPTY;
        if (holder != null && result.setRecipeUsed(level, serverPlayer, holder)) {
            var crafted = holder.value().assemble(grid.asCraftInput(), level.registryAccess());
            if (crafted.isItemEnabled(level.enabledFeatures())) stack = crafted;
        }
        result.setItem(0, stack);
    }
}
