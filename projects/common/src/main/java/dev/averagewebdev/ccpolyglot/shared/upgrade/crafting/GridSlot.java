// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade.crafting;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.function.BooleanSupplier;

/**
 * A slot of the crafting grid on a carrier's crafting page, there only while that page is shown and the crafting
 * upgrade is fitted.
 */
public final class GridSlot extends Slot {
    private final BooleanSupplier shown;

    public GridSlot(Container grid, int slot, int x, int y, BooleanSupplier shown) {
        super(grid, slot, x, y);
        this.shown = shown;
    }

    @Override
    public boolean isActive() {
        return shown.getAsBoolean();
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return isActive();
    }
}
