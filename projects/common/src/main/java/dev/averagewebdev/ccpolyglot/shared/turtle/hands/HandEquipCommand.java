// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.hands;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import net.minecraft.world.item.ItemStack;

/**
 * Putting an item from the inventory into a hand, or taking it out again (#97).
 */
public final class HandEquipCommand {
    private HandEquipCommand() {
    }

    /**
     * Swap an inventory slot with a hand.
     *
     * @param hand The hand.
     * @param slot The inventory slot.
     * @return The command, whose result is the details of the item now in the hand, or {@code null}.
     */
    public static TurtleCommand equip(TurtleSide hand, int slot) {
        return access -> {
            var turtle = (TurtleAccessInternal) access;
            var hands = turtle.getHands();
            if (!hands.present()) return TurtleCommandResult.failure(TurtleErrorCodes.NO_HANDS, "The turtle has no hands");

            var inventory = turtle.getInventory();
            var item = inventory.getItem(slot);
            if (!TurtleHands.canHold(item)) return TurtleCommandResult.failure(TurtleErrorCodes.CANNOT_HOLD, "A hand cannot hold this item");

            var held = hands.get(hand);
            hands.set(hand, item.copy());
            inventory.setItem(slot, held.copy());
            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success(new Object[]{ item.isEmpty() ? null : ItemDetails.details(item) });
        };
    }

    /**
     * Take a hand's item out into the selected slot, or the next one with room; dropped if the inventory is full.
     *
     * @param hand The hand.
     * @return The command, whose result is whether something came out.
     */
    public static TurtleCommand unequip(TurtleSide hand) {
        return access -> {
            var turtle = (TurtleAccessInternal) access;
            var hands = turtle.getHands();
            if (!hands.present()) return TurtleCommandResult.failure(TurtleErrorCodes.NO_HANDS, "The turtle has no hands");

            var item = hands.get(hand);
            if (item.isEmpty()) return TurtleCommandResult.success(new Object[]{ false });

            hands.set(hand, ItemStack.EMPTY);
            TurtleUtil.storeItemOrDrop(turtle, item);
            turtle.playAnimation(TurtleAnimation.WAIT);
            return TurtleCommandResult.success(new Object[]{ true });
        };
    }
}
