// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import dev.averagewebdev.ccpolyglot.shared.turtle.burner.TurtleBurner;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The turtle's burner slot as a {@link Container} of one slot, for the turtle's screen and the {@code turtle} device:
 * hoppers and pipes never see it.
 *
 * @see TurtleMenu
 * @see BurnerSlot
 */
public final class BurnerContainer implements Container {
    private final TurtleBurner burner;

    public BurnerContainer(TurtleBurner burner) {
        this.burner = burner;
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return burner.getItem().isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return burner.getItem();
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        return burner.take(count);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return burner.take(Integer.MAX_VALUE);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        burner.setItem(stack);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return burner.accepts(stack);
    }

    @Override
    public void setChanged() {
        burner.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        burner.take(Integer.MAX_VALUE);
    }
}
