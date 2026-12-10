// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.util.DropConsumer;
import dev.averagewebdev.ccpolyglot.shared.util.InventoryUtil;
import dev.averagewebdev.ccpolyglot.shared.util.WorldUtil;
import net.minecraft.world.item.ItemStack;

import java.util.function.Function;

public class TurtleUtil {
    /**
     * Get a view of the turtle's inventory. This should be used when transferring items from the turtle.
     *
     * @param turtle The turtle to transfer items into.
     * @return The container transfer
     */
    public static ItemContainer getInventory(ITurtleAccess turtle) {
        return PlatformHelper.get().wrapContainer(turtle.getInventory());
    }

    /**
     * Get a view of the turtle's inventory starting at the currently selected slot. This should be used when
     * transferring items in to the turtle.
     *
     * @param turtle The turtle to transfer items into.
     * @return The container transfer
     */
    public static ItemContainer getOffsetInventory(ITurtleAccess turtle) {
        return PlatformHelper.get().wrapContainerRotated(turtle.getInventory(), turtle.getSelectedSlot());
    }

    /**
     * Store an item in this turtle, or drop it if there is room remaining.
     *
     * @param turtle The turtle to store items into.
     * @param stack  The stack to store.
     */
    public static void storeItemOrDrop(ITurtleAccess turtle, ItemStack stack) {
        if (stack.isEmpty()) return;
        if (turtle.isRemoved()) {
            WorldUtil.dropItemStack(turtle.getLevel(), turtle.getPosition(), null, stack);
            return;
        }

        // Put the remainder back in the turtle
        var remainder = InventoryUtil.storeItemsFromOffset(turtle.getInventory(), stack, turtle.getSelectedSlot());
        if (remainder.isEmpty()) return;

        WorldUtil.dropItemStack(turtle.getLevel(), turtle.getPosition(), turtle.getDirection().getOpposite(), remainder);
    }

    public static Function<ItemStack, ItemStack> dropConsumer(ITurtleAccess turtle) {
        return stack -> turtle.isRemoved() ? stack : InventoryUtil.storeItemsFromOffset(turtle.getInventory(), stack, turtle.getSelectedSlot());
    }

    public static void stopConsuming(ITurtleAccess turtle) {
        var direction = turtle.isRemoved() ? null : turtle.getDirection().getOpposite();
        DropConsumer.clearAndDrop(turtle.getLevel(), turtle.getPosition(), direction);
    }

    /**
     * Take stored energy out of a turtle for something that leaves it (a transfer, a tool's charge). Unlike
     * {@link ITurtleAccess#consumeEnergy(int)}, this drains the energy also when the turtle does not
     * {@linkplain ITurtleAccess#isEnergyNeeded() need fuel}: only movement is free then, and energy which leaves the
     * turtle must have been in it.
     *
     * @param turtle The turtle.
     * @param amount The energy to take.
     * @return Whether the turtle had that much, which was then taken; else nothing is taken.
     */
    public static boolean withdrawEnergy(ITurtleAccess turtle, int amount) {
        if (amount <= 0) return true;
        var level = turtle.getEnergyLevel();
        if (level < amount) return false;
        turtle.setEnergyLevel(level - amount);
        return true;
    }
}
