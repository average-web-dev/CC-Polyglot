// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.peripheral.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralType;
import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;


/**
 * Methods for interacting with inventories.
 *
 * @param <T> The type for inventories.
 * @cc.module inventory
 * @cc.since 1.94.0
 */
public abstract class AbstractInventoryMethods<T> implements GenericPeripheral {
    private final HolderLookup.Provider registries;

    /**
     * @param registries The server's registries, which the item details need.
     */
    protected AbstractInventoryMethods(HolderLookup.Provider registries) {
        this.registries = registries;
    }

    @Override
    public final PeripheralType getType() {
        return PeripheralType.ofAdditional("inventory");
    }

    @Override
    public final String id() {
        return CCPolyglotAPI.MOD_ID + ":inventory";
    }

    /**
     * Get an {@link ItemContainer} for the generic inventory type.
     *
     * @param inventory The inventory to get our {@link ItemContainer} from.
     * @return The resulting {@link ItemContainer}.
     */
    protected abstract ItemContainer getContainer(T inventory) throws ScriptException;

    /**
     * Try to extract a {@link ItemContainer} from a peripheral.
     *
     * @param peripheral The peripheral to get our {@link ItemContainer} from.
     * @return The resulting {@link ItemContainer}, or {@code null} if this peripheral is not a container.
     */
    protected abstract @Nullable ItemContainer getContainer(IPeripheral peripheral);

    /**
     * Whether a device is this inventory itself, whose own container must then be used for both ends of a move: two
     * containers over one inventory that each write back a copy would lose what was moved.
     *
     * @param inventory The inventory.
     * @param peripheral The other device of a move.
     * @return Whether they are the same and need one container.
     */
    protected boolean isSelf(T inventory, IPeripheral peripheral) {
        return false;
    }

    /**
     * Get the size of this inventory.
     *
     * @param inventory The current inventory.
     * @return The number of slots in this inventory.
     * @cc-r.hide inventory
     */
    @ScriptFunction(mainThread = true)
    public final int size(T inventory) throws ScriptException {
        return getContainer(inventory).size();
    }

    /**
     * List all items in this inventory. This returns a map, with an entry for each slot.
     * <p>
     * Each item in the inventory is represented by an object containing [some basic information][`item_details`]. More
     * information can be fetched with {@link #getItemDetail}. The object contains the item `name`, the
     * `count` and an optional hash of the item's `nbt`. This hash doesn't contain anything useful, but allows you to
     * distinguish identical-looking items.
     * <p>
     * The returned map is keyed by slot (from 0) and only has entries for non-empty slots.
     *
     * @param inventory The current inventory.
     * @return Basic information about all items in this inventory.
     * @cc-r.hide inventory
     * @cc.usage Find an adjacent chest and print all items in it.
     *
     * <pre>{@code
     * const [chest] = peripheral.find('minecraft:chest');
     * for (const [slot, item] of chest.list()) {
     *     console.log(`${item.count} x ${item.name} in slot ${slot}`);
     * }
     * }</pre>
     * @cc.see item_details
     */
    @ScriptFunction(mainThread = true)
    public final Map<@Index Integer, Detail<ItemBasicDetail>> list(T inventory) throws ScriptException {
        var container = getContainer(inventory);
        Map<Integer, Detail<ItemBasicDetail>> result = new LinkedHashMap<>();
        var i = 0;
        for (var slots = container.contents(); slots.hasNext(); i++) {
            var stack = slots.next();
            if (!stack.isEmpty()) result.put(i, ItemDetails.basicDetails(registries, stack));
        }

        return result;
    }

    /**
     * Get [detailed information][`item_details`] about an item.
     *
     * @param inventory The current inventory.
     * @param slot      The slot to get information about.
     * @return Information about the item in this slot, or {@code null} if it is empty.
     * @throws ScriptException If the slot is out of range.
     * @cc-r.hide inventory
     * @cc.usage Print some information about the first in a chest.
     *
     * <pre>{@code
     * const [chest] = peripheral.find('minecraft:chest');
     * const item = chest.getItemDetail(1);
     * if (!item) {
     *     console.log('No item');
     * } else {
     *     console.log(`${item.displayName} (${item.name})`);
     *     console.log(`Count: ${item.count}/${item.maxCount}`);
     *     if (item.damage !== undefined) console.log(`Damage: ${item.damage}/${item.maxDamage}`);
     * }
     * }</pre>
     * @cc.see item_details
     */
    @Nullable
    @ScriptFunction(mainThread = true)
    public final Detail<ItemDetail> getItemDetail(T inventory, @Index @IntegerValued @Range(min = 0) int slot) throws ScriptException {
        var container = getContainer(inventory);
        checkSlot(slot, container, 0, "slot");

        var stack = container.getItem(slot);
        return stack.isEmpty() ? null : ItemDetails.details(registries, stack);
    }

    /**
     * Get the maximum number of items which can be stored in this slot.
     * <p>
     * Typically this will be limited to 64 items. However, some inventories (such as barrels or caches) can store
     * hundreds or thousands of items in one slot.
     *
     * @param inventory Inventory to probe.
     * @param slot      The slot
     * @return The maximum number of items in this slot.
     * @throws ScriptException If the slot is out of range.
     * @cc-r.hide inventory
     * @cc.usage Count the maximum number of items an adjacent chest can hold.
     * <pre>{@code
     * const [chest] = peripheral.find('minecraft:chest');
     * let total = 0;
     * for (let slot = 0; slot < chest.size(); slot++) total += chest.getItemLimit(slot);
     * console.log(total);
     * }</pre>
     * @cc.since 1.96.0
     */
    @ScriptFunction(mainThread = true)
    public final long getItemLimit(T inventory, @Index @IntegerValued @Range(min = 0) int slot) throws ScriptException {
        var container = getContainer(inventory);
        checkSlot(slot, container, 0, "slot");
        return container.getCapacity(slot);
    }

    /**
     * Move items from one slot of this inventory to another slot of it.
     *
     * @param inventory The inventory.
     * @param fromSlot  The slot to move items from.
     * @param limit     The maximum number of items to move. Defaults to the current stack limit.
     * @param toSlot    The slot to move to. If not given, the items go into the other slots that take them: stacks of the
     *                  same item first, then empty slots, as a shift-click fills them.
     * @return The number of moved items.
     * @throws ScriptException If either slot is out of range, or this inventory has no single slots.
     * @cc.usage Move the items of the first slot of a chest into its last slot.
     * @cc-r.hide inventory
     * <pre>{@code
     * const [chest] = peripheral.find('minecraft:chest');
     * chest.moveItems(0, undefined, chest.size() - 1);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int moveItems(
        T inventory, @Index @IntegerValued @Range(min = 0) int fromSlot, Optional<Integer> limit,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        return moveWithin(getContainer(inventory), fromSlot, limit, toSlot);
    }

    /**
     * Push items from one inventory to another connected one.
     * <p>
     * The other inventory is any device attached to the computer: next to it, or behind a wired modem.
     *
     * @param from     Inventory to move items from.
     * @param computer The current computer.
     * @param toName   The id of the inventory to push to (its {@code id}, as {@code peripheral.wrap} takes it).
     * @param fromSlot The slot in the current inventory to move items to.
     * @param limit    The maximum number of items to move. Defaults to the current stack limit.
     * @param toSlot   The slot in the target inventory to move to. If not given, the item will be inserted into any slot.
     * @return The number of transferred items.
     * @throws ScriptException If the peripheral to transfer to doesn't exist or isn't an inventory.
     * @throws ScriptException If either source or destination slot is out of range.
     * @cc.usage Find two chests, and push the items of the first slot from one to the other.
     * @cc-r.hide from
     * <pre>{@code
     * const [chestA, chestB] = peripheral.find('minecraft:chest');
     * chestA.pushItems(chestB.id, 0);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pushItems(
        T from, IComputerAccess computer, String toName, @Index @IntegerValued @Range(min = 0) int fromSlot, Optional<Integer> limit,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        // Find location to transfer to
        var location = computer.getAvailablePeripheral(toName);
        if (location == null) throw new ScriptException("Target '" + toName + "' does not exist");

        var fromContainer = getContainer(from);
        var to = isSelf(from, location) ? fromContainer : getContainer(location);
        if (to == null) throw new ScriptException("Target '" + toName + "' is not an inventory");

        return move(fromContainer, fromSlot, to, toSlot, limit, 1, 3);
    }

    /**
     * Pull items from a connected inventory into this one.
     * <p>
     * The other inventory is any device attached to the computer: next to it, or behind a wired modem.
     *
     * @param to       Inventory to move items to.
     * @param computer The current computer.
     * @param fromName The id of the inventory to pull from (its {@code id}, as {@code peripheral.wrap} takes it).
     * @param fromSlot The slot in the source inventory to move items from.
     * @param limit    The maximum number of items to move. Defaults to the current stack limit.
     * @param toSlot   The slot in current inventory to move to. If not given, the item will be inserted into any slot.
     * @return The number of transferred items.
     * @throws ScriptException If the peripheral to transfer to doesn't exist or isn't an inventory.
     * @throws ScriptException If either source or destination slot is out of range.
     * @cc.usage Find two chests, and pull the items of the first slot of one into the other.
     * @cc-r.hide to
     * <pre>{@code
     * const [chestA, chestB] = peripheral.find('minecraft:chest');
     * chestA.pullItems(chestB.id, 0);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pullItems(
        T to, IComputerAccess computer, String fromName, @Index @IntegerValued @Range(min = 0) int fromSlot, Optional<Integer> limit,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        // Find location to transfer to
        var location = computer.getAvailablePeripheral(fromName);
        if (location == null) throw new ScriptException("Source '" + fromName + "' does not exist");

        var toContainer = getContainer(to);
        var from = isSelf(to, location) ? toContainer : getContainer(location);
        if (from == null) throw new ScriptException("Source '" + fromName + "' is not an inventory");

        return move(from, fromSlot, toContainer, toSlot, limit, 1, 3);
    }

    /**
     * Move items between two containers, checking the slots against their sizes. The slots' lower bound (1) is the
     * caller's constraint annotation; their upper bound depends on the container.
     *
     * @param from             The container to move from.
     * @param fromSlot         The slot to move from, from 0.
     * @param to               The container to move to.
     * @param toSlot           The slot to move to, from 0, or any.
     * @param limit            The most items to move.
     * @param fromSlotArgument The index of {@code fromSlot} among the script's arguments, for errors.
     * @param toSlotArgument   The index of {@code toSlot} among the script's arguments, for errors.
     * @return The number of items moved.
     * @throws ScriptException If a slot is out of range, or {@code to} has no single slots.
     */
    public static int move(
        ItemContainer from, int fromSlot, ItemContainer to, Optional<Integer> toSlot, Optional<Integer> limit,
        int fromSlotArgument, int toSlotArgument
    ) throws ScriptException {
        checkSlot(fromSlot, from, fromSlotArgument, "fromSlot");

        if (toSlot.isPresent()) {
            checkSlot(toSlot.get(), to, toSlotArgument, "toSlot");
            to = to.singleSlot(toSlot.get());
            if (to == null) throw new ScriptException("Cannot specify toSlot for this inventory");
        }

        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) return 0;

        return Math.max(0, from.moveTo(fromSlot, to, actualLimit));
    }

    /**
     * Move items between two slots of one container, through that container alone, so the move is one change of it
     * (two views of one item would each write back their own copy, #124).
     *
     * @param container The container.
     * @param fromSlot  The slot to move from.
     * @param limit     The most items to move.
     * @param toSlot    The slot to move to, or the other slots that take the items.
     * @return The number of items moved.
     * @throws ScriptException If a slot is out of range, or the container has no single slots.
     */
    public static int moveWithin(ItemContainer container, int fromSlot, Optional<Integer> limit, Optional<Integer> toSlot) throws ScriptException {
        checkSlot(fromSlot, container, 0, "fromSlot");
        if (toSlot.isPresent()) checkSlot(toSlot.get(), container, 2, "toSlot");

        int remaining = limit.orElse(Integer.MAX_VALUE);
        if (remaining <= 0) return 0;

        if (toSlot.isPresent()) {
            if (toSlot.get() == fromSlot) return 0;
            return Math.max(0, container.moveTo(fromSlot, singleSlot(container, toSlot.get()), remaining));
        }

        var item = container.getItem(fromSlot).copy();
        if (item.isEmpty()) return 0;

        var moved = 0;
        // Stacks of the same item first, then empty slots.
        for (var pass = 0; pass < 2; pass++) {
            for (var slot = 0; slot < container.size(); slot++) {
                if (slot == fromSlot) continue;
                var there = container.getItem(slot);
                if (pass == 0 ? there.isEmpty() || !ItemStack.isSameItemSameComponents(there, item) : !there.isEmpty()) continue;

                var result = container.moveTo(fromSlot, singleSlot(container, slot), remaining);
                if (result <= 0) continue;
                moved += result;
                remaining -= result;
                if (remaining <= 0 || container.getItem(fromSlot).isEmpty()) return moved;
            }
        }
        return moved;
    }

    private static ItemContainer singleSlot(ItemContainer container, int slot) throws ScriptException {
        var single = container.singleSlot(slot);
        if (single == null) throw new ScriptException("Cannot move between the slots of this inventory");
        return single;
    }

    /** The upper bound of a slot, which depends on the container (the lower bound is a {@link Range} annotation). */
    private static void checkSlot(int slot, ItemContainer container, int argument, String name) throws ScriptException {
        if (slot < 0 || slot >= container.size()) {
            throw ArgumentError.indexRange(ArgumentError.Position.of(argument, name), 0, container.size() - 1);
        }
    }
}
