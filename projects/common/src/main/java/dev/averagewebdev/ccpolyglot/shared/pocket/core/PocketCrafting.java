// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;

/**
 * A pocket computer's crafting grid (#97 P3), which the crafting upgrade brings. The upgrade cannot be taken out while
 * the grid holds items.
 */
public final class PocketCrafting {
    private final PocketBrain brain;
    private final CraftingGrid grid = new CraftingGrid();

    PocketCrafting(PocketBrain brain) {
        this.brain = brain;
        grid.addListener(x -> brain.craftingChanged());
    }

    /**
     * Whether the pocket computer has a crafting grid: one of its upgrades runs the crafting hook.
     *
     * @return Whether it has one.
     */
    public boolean present() {
        return brain.upgrades().hasHook(ModRegistry.UpgradeHooks.CRAFTING.get());
    }

    /**
     * The grid, whether or not the pocket computer has the upgrade (what it holds stays until it is taken out).
     *
     * @return The grid.
     */
    public CraftingGrid grid() {
        return grid;
    }
}
