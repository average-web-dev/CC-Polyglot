// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A turtle's module slots as a {@link Container}: putting an item in plugs it in as a module, taking it out unplugs
 * it. Only items that are a module go in, one per slot, and only into the slots the turtle has; a module left in a slot
 * the turtle no longer has can still be taken out.
 */
public final class ModuleSlotsContainer implements Container {
    private final TurtleAccessInternal turtle;

    public ModuleSlotsContainer(TurtleAccessInternal turtle) {
        this.turtle = turtle;
    }

    private TurtleModules modules() {
        return turtle.getModules();
    }

    @Override
    public int getContainerSize() {
        return Math.max(modules().size(), modules().usedSlots());
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return modules().usedSlots() == 0;
    }

    @Override
    public ItemStack getItem(int slot) {
        var module = modules().get(slot);
        // A copy: what is in a slot changes only through setItem.
        return module == null ? ItemStack.EMPTY : module.item().copy();
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        modules().set(slot, stack.isEmpty() ? null : TurtleModules.moduleOf(turtle.getLevel().registryAccess(), stack));
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot < modules().size() && modules().get(slot) == null
            && TurtleModules.moduleOf(turtle.getLevel().registryAccess(), stack) != null;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        return count <= 0 ? ItemStack.EMPTY : removeItemNoUpdate(slot);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        var current = getItem(slot);
        if (!current.isEmpty()) modules().set(slot, null);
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
        for (var slot = 0; slot < getContainerSize(); slot++) modules().set(slot, null);
    }
}
