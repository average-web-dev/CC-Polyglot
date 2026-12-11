// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractInventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;

import java.util.Optional;

/**
 * Moving items between an item equipped on a turtle (a shulker box) and the turtle's own inventory. "Push" moves
 * out of the equipped item, "pull" moves into it. Slots count from 0 (from 1 in Lua), as in the turtle and any {@code inventory}.
 *
 * @cc.module turtle_equipment.inventory
 */
public final class EquipmentInventoryExtras {
    private final EquippedItem item;
    private final TurtleEquipmentCarrier carrier;

    EquipmentInventoryExtras(EquippedItem item, TurtleEquipmentCarrier carrier) {
        this.item = item;
        this.carrier = carrier;
    }

    /**
     * Move items from the equipped item into the turtle's inventory.
     *
     * @param fromSlot The slot of the equipped item to move items from.
     * @param limit    The most items to move. Defaults to the current stack limit.
     * @param toSlot   The turtle's slot to move to. If not given, the items go into any slot.
     * @return The number of items moved, {@code 0} when nothing moved (an empty slot, no room).
     * @throws ScriptException If either slot is out of range.
     */
    @ScriptFunction(mainThread = true)
    public int pushItemsToTurtle(
        @Index @IntegerValued @Range(min = 0) int fromSlot, Optional<Integer> limit, @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        return AbstractInventoryMethods.move(item.items(), fromSlot, turtleInventory(), toSlot, limit, 0, 2);
    }

    /**
     * Move items from the turtle's inventory into the equipped item. A shulker box does not take another shulker box.
     *
     * @param fromSlot The turtle's slot to move items from. Defaults to its selected slot.
     * @param limit    The most items to move. Defaults to the current stack limit.
     * @param toSlot   The slot of the equipped item to move to. If not given, the items go into any slot.
     * @return The number of items moved, {@code 0} when nothing moved (an empty slot, no room).
     * @throws ScriptException If either slot is out of range.
     */
    @ScriptFunction(mainThread = true)
    public int pullItemsFromTurtle(
        @Index @IntegerValued @Range(min = 0) Optional<Integer> fromSlot, Optional<Integer> limit,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        var turtle = carrier.turtle();
        return AbstractInventoryMethods.move(
            turtleInventory(), fromSlot.orElse(turtle.getSelectedSlot()), item.items(), toSlot, limit, 0, 2
        );
    }

    private ItemContainer turtleInventory() {
        return PlatformHelper.get().wrapContainer(carrier.turtle().getInventory());
    }
}
