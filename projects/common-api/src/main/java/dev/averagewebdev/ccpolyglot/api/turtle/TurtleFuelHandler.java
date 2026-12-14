// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.turtle;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.world.item.ItemStack;

/**
 * Decides what an item gives when it burns in a turtle's burner.
 * <p>
 * The burner lights one item at a time; the energy it gives comes in over time, at the turtle's burn rate. What the
 * item leaves behind (its crafting remainder: an empty bucket, or the item itself for a reusable fuel) stays in the
 * burner.
 *
 * @see CCPolyglotAPI#registerFuelHandler(TurtleFuelHandler)
 */
public interface TurtleFuelHandler {
    /**
     * Whether this handler burns the given item. This is asked when an item is put into the burner and must have no
     * side effects: it must not change the stack, nor anything the item stands for.
     *
     * @param turtle The turtle whose burner it is.
     * @param stack  The item, possibly a whole stack.
     * @return Whether this handler burns it.
     */
    boolean isFuel(ITurtleAccess turtle, ItemStack stack);

    /**
     * Burn one item. This is asked once for every item the burner lights, so the energy may change between items, or
     * have a cost (an item that turns its owner's resources into energy).
     *
     * @param turtle The turtle whose burner lights it.
     * @param item   The single item that burns. It is already taken out of the burner and must not be changed.
     * @return The energy (FE) it gives over its burn, or {@code 0} if it gives none this time.
     */
    long burn(ITurtleAccess turtle, ItemStack item);
}
