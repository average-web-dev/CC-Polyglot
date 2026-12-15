// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleUpgradeSlots;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A turtle's upgrade slots as a {@link Container}: only upgrades for turtles go in, one per slot. An upgrade whose
 * module slots hold modules cannot be taken out ({@link #mayTake}); callers check that first, as a container cannot
 * refuse a removal.
 */
public final class UpgradeSlotsContainer implements Container {
    private final TurtleAccessInternal turtle;

    public UpgradeSlotsContainer(TurtleAccessInternal turtle) {
        this.turtle = turtle;
    }

    private TurtleUpgradeSlots slots() {
        return turtle.getUpgradeSlots();
    }

    /**
     * Whether the upgrade in a slot may be taken out: not while it adds module slots that hold modules.
     *
     * @param slot The slot.
     * @return Whether it may.
     */
    public boolean mayTake(int slot) {
        return slots().keepsContents(slot, ItemStack.EMPTY);
    }

    @Override
    public int getContainerSize() {
        return slots().size();
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        for (var slot = 0; slot < getContainerSize(); slot++) {
            if (!slots().get(slot).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        // A copy: what is in a slot changes only through setItem.
        return slots().get(slot).copy();
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        slots().set(slot, stack);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slots().get(slot).isEmpty() && slots().accepts(stack.copyWithCount(1)) && slots().keepsContents(slot, stack);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        return count <= 0 ? ItemStack.EMPTY : removeItemNoUpdate(slot);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        var current = getItem(slot);
        if (!current.isEmpty() && slots().set(slot, ItemStack.EMPTY)) return current;
        return ItemStack.EMPTY;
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
        for (var slot = 0; slot < getContainerSize(); slot++) slots().set(slot, ItemStack.EMPTY);
    }
}
