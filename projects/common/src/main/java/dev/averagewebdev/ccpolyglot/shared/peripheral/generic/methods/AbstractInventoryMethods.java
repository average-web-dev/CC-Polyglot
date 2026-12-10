// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.detail.VanillaDetailRegistries;
import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.peripheral.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralType;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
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
     * List all items in this inventory. This returns a table, with an entry for each slot.
     * <p>
     * Each item in the inventory is represented by a table containing [some basic information][`item_details`]. More
     * information can be fetched with {@link #getItemDetail}. The table contains the item `name`, the
     * `count` and an a (potentially nil) hash of the item's `nbt.` This NBT data doesn't contain anything useful, but
     * allows you to distinguish identical items.
     * <p>
     * The returned object is keyed by (1-based) slot number and only has entries for non-empty slots.
     *
     * @param inventory The current inventory.
     * @return Basic information about all items in this inventory.
     * @cc-r.hide inventory
     * @cc-r.return Record<number, ItemBasicDetail>
     * @cc.usage Find an adjacent chest and print all items in it.
     *
     * <pre>{@code
     * local chest = peripheral.find("minecraft:chest")
     * for slot, item in pairs(chest.list()) do
     *   print(("%d x %s in slot %d"):format(item.count, item.name, slot))
     * end
     * }</pre>
     * @cc.see item_details
     */
    @ScriptFunction(mainThread = true)
    public final Map<Integer, Map<String, ?>> list(T inventory) throws ScriptException {
        var container = getContainer(inventory);
        Map<Integer, Map<String, ?>> result = new HashMap<>();
        var i = 0;
        for (var slots = container.contents(); slots.hasNext(); i++) {
            var stack = slots.next();
            if (!stack.isEmpty()) result.put(i + 1, VanillaDetailRegistries.ITEM_STACK.getBasicDetails(stack));
        }

        return result;
    }

    /**
     * Get [detailed information][`item_details`] about an item.
     *
     * @param inventory The current inventory.
     * @param slot      The slot to get information about.
     * @return Information about the item in this slot, or {@code nil} if it is empty.
     * @throws ScriptException If the slot is out of range.
     * @cc-r.hide inventory
     * @cc-r.return ItemDetail | null
     * @cc.usage Print some information about the first in a chest.
     *
     * <pre>{@code
     * local chest = peripheral.find("minecraft:chest")
     * local item = chest.getItemDetail(1)
     * if not item then print("No item") return end
     *
     * print(("%s (%s)"):format(item.displayName, item.name))
     * print(("Count: %d/%d"):format(item.count, item.maxCount))
     *
     * if item.damage then
     *   print(("Damage: %d/%d"):format(item.damage, item.maxDamage))
     * end
     * }</pre>
     * @cc.see item_details
     */
    @Nullable
    @ScriptFunction(mainThread = true)
    public final Map<?, ?> getItemDetail(T inventory, @IntegerValued @Range(min = 1) int slot) throws ScriptException {
        var container = getContainer(inventory);
        checkSlot(slot, container, 0, "slot");

        var stack = container.getItem(slot - 1);
        return stack.isEmpty() ? null : VanillaDetailRegistries.ITEM_STACK.getDetails(stack);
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
     * local chest = peripheral.find("minecraft:chest")
     * local total = 0
     * for i = 1, chest.size() do
     *   total = total + chest.getItemLimit(i)
     * end
     * print(total)
     * }</pre>
     * @cc.since 1.96.0
     */
    @ScriptFunction(mainThread = true)
    public final long getItemLimit(T inventory, @IntegerValued @Range(min = 1) int slot) throws ScriptException {
        var container = getContainer(inventory);
        checkSlot(slot, container, 0, "slot");
        return container.getCapacity(slot - 1);
    }

    /**
     * Push items from one inventory to another connected one.
     * <p>
     * This allows you to push an item in an inventory to another inventory <em>on the same wired network</em>. Both
     * inventories must be attached to wired modems which are connected via a cable.
     *
     * @param from     Inventory to move items from.
     * @param computer The current computer.
     * @param toName   The name of the peripheral/inventory to push to. This is the string given to [`peripheral.wrap`],
     *                 and displayed by the wired modem.
     * @param fromSlot The slot in the current inventory to move items to.
     * @param limit    The maximum number of items to move. Defaults to the current stack limit.
     * @param toSlot   The slot in the target inventory to move to. If not given, the item will be inserted into any slot.
     * @return The number of transferred items.
     * @throws ScriptException If the peripheral to transfer to doesn't exist or isn't an inventory.
     * @throws ScriptException If either source or destination slot is out of range.
     * @cc.see peripheral.getName Allows you to get the name of a [wrapped][`peripheral.wrap`] peripheral.
     * @cc.usage Wrap two chests, and push an item from one to another.
     * @cc-r.hide from
     * <pre>{@code
     * local chest_a = peripheral.wrap("minecraft:chest_0")
     * local chest_b = peripheral.wrap("minecraft:chest_1")
     *
     * chest_a.pushItems(peripheral.getName(chest_b), 1)
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pushItems(
        T from, IComputerAccess computer, String toName, @IntegerValued @Range(min = 1) int fromSlot, Optional<Integer> limit,
        @IntegerValued @Range(min = 1) Optional<Integer> toSlot
    ) throws ScriptException {
        // Find location to transfer to
        var location = computer.getAvailablePeripheral(toName);
        if (location == null) throw new ScriptException("Target '" + toName + "' does not exist");

        var to = getContainer(location);
        if (to == null) throw new ScriptException("Target '" + toName + "' is not an inventory");

        return move(getContainer(from), fromSlot, to, toSlot, limit, 1, 3);
    }

    /**
     * Pull items from a connected inventory into this one.
     * <p>
     * This allows you to transfer items between inventories <em>on the same wired network</em>. Both this and the source
     * inventory must be attached to wired modems which are connected via a cable.
     *
     * @param to       Inventory to move items to.
     * @param computer The current computer.
     * @param fromName The name of the peripheral/inventory to pull from. This is the string given to [`peripheral.wrap`],
     *                 and displayed by the wired modem.
     * @param fromSlot The slot in the source inventory to move items from.
     * @param limit    The maximum number of items to move. Defaults to the current stack limit.
     * @param toSlot   The slot in current inventory to move to. If not given, the item will be inserted into any slot.
     * @return The number of transferred items.
     * @throws ScriptException If the peripheral to transfer to doesn't exist or isn't an inventory.
     * @throws ScriptException If either source or destination slot is out of range.
     * @cc.see peripheral.getName Allows you to get the name of a [wrapped][`peripheral.wrap`] peripheral.
     * @cc.usage Wrap two chests, and push an item from one to another.
     * @cc-r.hide to
     * <pre>{@code
     * local chest_a = peripheral.wrap("minecraft:chest_0")
     * local chest_b = peripheral.wrap("minecraft:chest_1")
     *
     * chest_a.pullItems(peripheral.getName(chest_b), 1)
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pullItems(
        T to, IComputerAccess computer, String fromName, @IntegerValued @Range(min = 1) int fromSlot, Optional<Integer> limit,
        @IntegerValued @Range(min = 1) Optional<Integer> toSlot
    ) throws ScriptException {
        // Find location to transfer to
        var location = computer.getAvailablePeripheral(fromName);
        if (location == null) throw new ScriptException("Source '" + fromName + "' does not exist");

        var from = getContainer(location);
        if (from == null) throw new ScriptException("Source '" + fromName + "' is not an inventory");

        return move(from, fromSlot, getContainer(to), toSlot, limit, 1, 3);
    }

    /**
     * Move items between two containers, checking the slots against their sizes. The slots' lower bound (1) is the
     * caller's constraint annotation; their upper bound depends on the container.
     *
     * @param from             The container to move from.
     * @param fromSlot         The slot to move from, from 1.
     * @param to               The container to move to.
     * @param toSlot           The slot to move to, from 1, or any.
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
            to = to.singleSlot(toSlot.get() - 1);
            if (to == null) throw new ScriptException("Cannot specify toSlot for this inventory");
        }

        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) return 0;

        return Math.max(0, from.moveTo(fromSlot - 1, to, actualLimit));
    }

    /** The upper bound of a slot, which depends on the container (the lower bound is a {@link Range} annotation). */
    private static void checkSlot(int slot, ItemContainer container, int argument, String name) throws ScriptException {
        if (slot < 1 || slot > container.size()) {
            throw ArgumentError.range(ArgumentError.Position.of(argument, name), 1, container.size(), false);
        }
    }
}
