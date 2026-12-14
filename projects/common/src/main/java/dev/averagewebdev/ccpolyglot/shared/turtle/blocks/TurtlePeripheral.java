// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.blocks;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.ComputerPeripheral;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractInventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.apis.TurtleAPI.BurnerState;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.BurnerContainer;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.ModuleSlotsContainer;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.UpgradeSlotsContainer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A turtle wrapped as a device by a computer or turtle next to it (or on its wired network). Besides what any
 * computer has, it reaches the parts of the turtle that hoppers and pipes never see: its upgrade slots, its module slots
 * and its burner. Their methods move items to and from another inventory device, as {@code pushItems} and
 * {@code pullItems} do; only what fits goes in (an upgrade for turtles or a module, one per slot; fuel or an item that
 * holds energy into the burner). The turtle's 16 slots are its {@code inventory}.
 * <p>
 * A turtle never changes its own upgrades: these methods fail with {@code EPERM} when the turtle itself calls them.
 *
 * @cc.module turtle
 */
public class TurtlePeripheral extends ComputerPeripheral {
    private final TurtleBlockEntity turtle;

    public TurtlePeripheral(TurtleBlockEntity turtle) {
        super("turtle", turtle);
        this.turtle = turtle;
    }

    /**
     * What some of the turtle's slots hold.
     *
     * @param size  How many slots there are.
     * @param items What is in them, by slot (from 0; only the slots that hold something).
     */
    public record TurtleSlots(int size, Map<@Index Integer, Detail<ItemBasicDetail>> items) {
    }

    private TurtleAccessInternal access() {
        return (TurtleAccessInternal) turtle.getAccess();
    }

    /**
     * Get the turtle's upgrade slots and the upgrades in them.
     *
     * @return The upgrade slots.
     * @cc.usage Print the upgrades of the turtle in front.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * for (const [slot, item] of other.getUpgrades().items) console.log(`${slot}: ${item.name}`);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final TurtleSlots getUpgrades() {
        return slots(new UpgradeSlotsContainer(access()));
    }

    /**
     * Get the turtle's module slots and the modules in them.
     *
     * @return The module slots.
     * @cc.usage Print the modules of the turtle in front.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * for (const [slot, item] of other.getModules().items) console.log(`${slot}: ${item.name}`);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final TurtleSlots getModules() {
        return slots(new ModuleSlotsContainer(access()));
    }

    /**
     * Get what the turtle's burner holds and does, as the turtle's own {@code turtle.getBurner()} reports it.
     *
     * @return The burner's state.
     * @cc.usage Print what the burner of the turtle in front holds.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * console.log(other.getBurner().item?.name ?? 'empty');
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final BurnerState getBurner() {
        return BurnerState.of(access().getBurner());
    }

    /**
     * Move the upgrade in a slot to another inventory.
     *
     * @param computer The current computer.
     * @param slot     The upgrade slot.
     * @param toName   The id of the inventory to move it to.
     * @param toSlot   The slot to move it to, else any.
     * @return The number of items moved: 1, or 0 if the slot is empty or the inventory has no room.
     * @throws ScriptException {@code EPERM} if the turtle calls it itself; {@code ERR_TURTLE_SLOTS_IN_USE} if the
     *                         upgrade adds module slots that hold modules; if the target does not exist or is no
     *                         inventory, or a slot is out of range.
     * @cc.usage Move the first upgrade of the turtle in front into the chest above.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * const [chest] = peripheral.find('minecraft:chest');
     * other.pushUpgrade(0, chest.id);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pushUpgrade(
        IComputerAccess computer, @Index @IntegerValued @Range(min = 0) int slot, String toName,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        checkCaller(computer);
        var container = new UpgradeSlotsContainer(access());
        if (slot < container.getContainerSize() && !container.getItem(slot).isEmpty() && !container.mayTake(slot)) {
            throw ScriptError.state(TurtleErrorCodes.SLOTS_IN_USE, "The module slots of this upgrade hold modules").exception();
        }
        return push(computer, container, slot, toName, toSlot, Optional.of(1));
    }

    /**
     * Move an upgrade for turtles from another inventory into an upgrade slot.
     *
     * @param computer The current computer.
     * @param fromName The id of the inventory to move it from.
     * @param fromSlot The slot to move it from.
     * @param slot     The upgrade slot, else the first free one.
     * @return The number of items moved: 1, or 0 if there is nothing, no upgrade for turtles or no free slot.
     * @throws ScriptException {@code EPERM} if the turtle calls it itself; if the source does not exist or is no
     *                         inventory, or a slot is out of range.
     */
    @ScriptFunction(mainThread = true)
    public final int pullUpgrade(
        IComputerAccess computer, String fromName, @Index @IntegerValued @Range(min = 0) int fromSlot,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> slot
    ) throws ScriptException {
        checkCaller(computer);
        return pull(computer, new UpgradeSlotsContainer(access()), fromName, fromSlot, slot, Optional.of(1));
    }

    /**
     * Move the module in a slot to another inventory.
     *
     * @param computer The current computer.
     * @param slot     The module slot.
     * @param toName   The id of the inventory to move it to.
     * @param toSlot   The slot to move it to, else any.
     * @return The number of items moved: 1, or 0 if the slot is empty or the inventory has no room.
     * @throws ScriptException {@code EPERM} if the turtle calls it itself; if the target does not exist or is no
     *                         inventory, or a slot is out of range.
     */
    @ScriptFunction(mainThread = true)
    public final int pushModule(
        IComputerAccess computer, @Index @IntegerValued @Range(min = 0) int slot, String toName,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        checkCaller(computer);
        return push(computer, new ModuleSlotsContainer(access()), slot, toName, toSlot, Optional.of(1));
    }

    /**
     * Move a module from another inventory into a module slot.
     *
     * @param computer The current computer.
     * @param fromName The id of the inventory to move it from.
     * @param fromSlot The slot to move it from.
     * @param slot     The module slot, else the first free one.
     * @return The number of items moved: 1, or 0 if there is nothing, no module or no free slot.
     * @throws ScriptException {@code EPERM} if the turtle calls it itself; if the source does not exist or is no
     *                         inventory, or a slot is out of range.
     */
    @ScriptFunction(mainThread = true)
    public final int pullModule(
        IComputerAccess computer, String fromName, @Index @IntegerValued @Range(min = 0) int fromSlot,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> slot
    ) throws ScriptException {
        checkCaller(computer);
        return pull(computer, new ModuleSlotsContainer(access()), fromName, fromSlot, slot, Optional.of(1));
    }

    /**
     * Move items out of the burner to another inventory.
     *
     * @param computer The current computer.
     * @param toName   The id of the inventory to move them to.
     * @param limit    The most items to move, else all.
     * @param toSlot   The slot to move them to, else any.
     * @return The number of items moved.
     * @throws ScriptException {@code EPERM} if the turtle calls it itself; if the target does not exist or is no
     *                         inventory, or a slot is out of range.
     */
    @ScriptFunction(mainThread = true)
    public final int pushBurner(
        IComputerAccess computer, String toName, Optional<Integer> limit, @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        checkCaller(computer);
        return push(computer, new BurnerContainer(access().getBurner()), 0, toName, toSlot, limit);
    }

    /**
     * Move fuel or an item that holds energy from another inventory into the burner.
     *
     * @param computer The current computer.
     * @param fromName The id of the inventory to move them from.
     * @param fromSlot The slot to move them from.
     * @param limit    The most items to move, else as many as fit.
     * @return The number of items moved: 0 if they are no fuel or the burner holds another item.
     * @throws ScriptException {@code EPERM} if the turtle calls it itself; if the source does not exist or is no
     *                         inventory, or a slot is out of range.
     * @cc.usage Fill the burner of the turtle in front from the first slot of a chest.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * const [chest] = peripheral.find('minecraft:chest');
     * other.pullBurner(chest.id, 0);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pullBurner(
        IComputerAccess computer, String fromName, @Index @IntegerValued @Range(min = 0) int fromSlot, Optional<Integer> limit
    ) throws ScriptException {
        checkCaller(computer);
        return pull(computer, new BurnerContainer(access().getBurner()), fromName, fromSlot, Optional.empty(), limit);
    }

    private void checkCaller(IComputerAccess computer) throws ScriptException {
        var own = turtle.getServerComputer();
        if (own != null && own.getID() == computer.getID()) {
            throw ScriptError.of(ScriptError.Kind.PERMISSION, "EPERM", "EPERM: operation not permitted, a turtle never changes its own upgrades").exception();
        }
    }

    private static TurtleSlots slots(Container container) {
        Map<Integer, Detail<ItemBasicDetail>> items = new LinkedHashMap<>();
        for (var slot = 0; slot < container.getContainerSize(); slot++) {
            var stack = container.getItem(slot);
            if (!stack.isEmpty()) items.put(slot, ItemDetails.basicDetails(stack));
        }
        return new TurtleSlots(container.getContainerSize(), items);
    }

    /**
     * Move items out of a part of the turtle. They go through a plain container of one slot, so that the part changes
     * once, after the move, however the loader moves items (Fabric simulates first).
     */
    private static int push(
        IComputerAccess computer, Container part, int slot, String toName, Optional<Integer> toSlot, Optional<Integer> limit
    ) throws ScriptException {
        var location = computer.getAvailablePeripheral(toName);
        if (location == null) throw new ScriptException("Target '" + toName + "' does not exist");
        var to = PlatformHelper.get().getContainer(location);
        if (to == null) throw new ScriptException("Target '" + toName + "' is not an inventory");
        if (slot >= part.getContainerSize()) {
            throw ArgumentError.indexRange(ArgumentError.Position.of(0, "slot"), 0, part.getContainerSize() - 1);
        }

        var stack = part.getItem(slot);
        if (stack.isEmpty()) return 0;
        var staging = new SimpleContainer(stack.copy());
        var moved = AbstractInventoryMethods.move(wrap(staging), 0, to, toSlot, limit, 0, 2);
        if (moved > 0) part.removeItem(slot, moved);
        return moved;
    }

    /** Move items into a part of the turtle, through a plain container of one slot (see {@link #push}). */
    private static int pull(
        IComputerAccess computer, Container part, String fromName, int fromSlot, Optional<Integer> slot, Optional<Integer> limit
    ) throws ScriptException {
        var location = computer.getAvailablePeripheral(fromName);
        if (location == null) throw new ScriptException("Source '" + fromName + "' does not exist");
        var from = PlatformHelper.get().getContainer(location);
        if (from == null) throw new ScriptException("Source '" + fromName + "' is not an inventory");
        if (fromSlot >= from.size()) throw ArgumentError.indexRange(ArgumentError.Position.of(1, "fromSlot"), 0, from.size() - 1);
        if (slot.isPresent() && slot.get() >= part.getContainerSize()) {
            throw ArgumentError.indexRange(ArgumentError.Position.of(2, "slot"), 0, part.getContainerSize() - 1);
        }

        var offered = from.getItem(fromSlot);
        if (offered.isEmpty()) return 0;
        var target = slot.isPresent() ? slot.get() : firstTaking(part, offered);
        var room = target < 0 ? 0 : room(part, target, offered);
        if (room <= 0) return 0;

        var staging = new SimpleContainer(1) {
            @Override
            public int getMaxStackSize() {
                return room;
            }

            @Override
            public boolean canPlaceItem(int index, ItemStack stack) {
                return room(part, target, stack) > 0;
            }
        };
        var moved = AbstractInventoryMethods.move(from, fromSlot, wrap(staging), Optional.empty(), limit, 1, 2);
        if (moved <= 0) return 0;

        var taken = staging.getItem(0);
        var held = part.getItem(target);
        part.setItem(target, held.isEmpty() ? taken.copy() : held.copyWithCount(held.getCount() + taken.getCount()));
        return moved;
    }

    /** The first slot of a part that takes an item, or -1. */
    private static int firstTaking(Container part, ItemStack stack) {
        for (var slot = 0; slot < part.getContainerSize(); slot++) {
            if (room(part, slot, stack) > 0) return slot;
        }
        return -1;
    }

    /** How many of an item a slot of a part still takes. */
    private static int room(Container part, int slot, ItemStack stack) {
        if (stack.isEmpty() || !part.canPlaceItem(slot, stack)) return 0;
        var held = part.getItem(slot);
        var max = Math.min(part.getMaxStackSize(), stack.getMaxStackSize());
        if (held.isEmpty()) return max;
        return ItemStack.isSameItemSameComponents(held, stack) ? max - held.getCount() : 0;
    }

    private static ItemContainer wrap(Container container) {
        return PlatformHelper.get().wrapContainer(container);
    }
}
