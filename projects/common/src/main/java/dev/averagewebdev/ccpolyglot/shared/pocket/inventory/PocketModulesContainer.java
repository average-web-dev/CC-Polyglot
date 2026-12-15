// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.inventory;

import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A pocket computer's module slots as a {@link Container}: an item that is a pocket module goes in, one per slot, and
 * comes out as the module's item (with what it holds).
 */
final class PocketModulesContainer implements Container {
    private final PocketBrain brain;

    PocketModulesContainer(PocketBrain brain) {
        this.brain = brain;
    }

    @Override
    public int getContainerSize() {
        return PocketBrain.MAX_MODULES;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return brain.usedModuleSlots() == 0;
    }

    @Override
    public ItemStack getItem(int slot) {
        var module = brain.slot(slot).getUpgrade();
        // A copy: what is in a slot changes only through setItem.
        return module == null ? ItemStack.EMPTY : module.getUpgradeItem().copy();
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        brain.slot(slot).setUpgrade(stack.isEmpty() ? null : PocketUpgrades.instance().get(brain.getLevel().registryAccess(), stack));
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot < brain.moduleSlots() && brain.slot(slot).getUpgrade() == null
            && PocketUpgrades.instance().get(brain.getLevel().registryAccess(), stack) != null;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        return count <= 0 ? ItemStack.EMPTY : removeItemNoUpdate(slot);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        var current = getItem(slot);
        if (!current.isEmpty()) brain.slot(slot).setUpgrade(null);
        return current;
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        for (var slot = 0; slot < PocketBrain.MAX_MODULES; slot++) brain.slot(slot).setUpgrade(null);
    }
}
