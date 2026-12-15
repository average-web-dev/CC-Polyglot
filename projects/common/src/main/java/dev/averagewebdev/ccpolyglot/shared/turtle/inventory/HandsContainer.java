// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A turtle's hands as a {@link Container}: slot {@link #LEFT}, then slot {@link #RIGHT}. Each holds a stack, as a
 * player's hand does; items go in only while the turtle has hands, and only what a hand can hold
 * ({@link TurtleHands#canHold}). What the hands hold can always be taken out.
 */
public final class HandsContainer implements Container {
    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    public static final int SIZE = 2;

    private final TurtleAccessInternal turtle;

    public HandsContainer(TurtleAccessInternal turtle) {
        this.turtle = turtle;
    }

    /**
     * The hand a slot stands for.
     *
     * @param slot The slot.
     * @return The hand.
     */
    public static TurtleSide hand(int slot) {
        return slot == LEFT ? TurtleSide.LEFT : TurtleSide.RIGHT;
    }

    /**
     * The slot of a hand.
     *
     * @param hand The hand.
     * @return Its slot.
     */
    public static int slot(TurtleSide hand) {
        return hand == TurtleSide.LEFT ? LEFT : RIGHT;
    }

    private TurtleHands hands() {
        return turtle.getHands();
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    public boolean isEmpty() {
        return hands().isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        // A copy: what a hand holds changes only through setItem.
        return hands().get(hand(slot)).copy();
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        hands().set(hand(slot), stack);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return hands().present() && TurtleHands.canHold(stack);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        var held = getItem(slot);
        if (count <= 0 || held.isEmpty()) return ItemStack.EMPTY;
        var taken = held.split(count);
        setItem(slot, held);
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        var held = getItem(slot);
        if (!held.isEmpty()) setItem(slot, ItemStack.EMPTY);
        return held;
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
        for (var slot = 0; slot < SIZE; slot++) setItem(slot, ItemStack.EMPTY);
    }
}
