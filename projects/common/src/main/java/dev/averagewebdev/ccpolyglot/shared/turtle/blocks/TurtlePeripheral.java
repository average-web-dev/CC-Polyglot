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
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.computer.blocks.ComputerPeripheral;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemBasicDetail;
import dev.averagewebdev.ccpolyglot.shared.details.ItemDetails.ItemDetail;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractInventoryMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.ItemContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.apis.TurtleAPI.BurnerState;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.BurnerContainer;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.HandsContainer;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.ModuleSlotsContainer;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeSlotsContainer;
import dev.averagewebdev.ccpolyglot.shared.upgrade.crafting.CraftingGrid;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A turtle wrapped as a device by a computer or turtle next to it (or on its wired network). Besides what any
 * computer has, it reaches the parts of the turtle that hoppers and pipes never see: its upgrade slots, its module slots,
 * its hands, its crafting grid and its burner. Their methods move items to and from another inventory device, as
 * {@code pushItems} and {@code pullItems} do; only what fits goes in (an upgrade for turtles or a module, one per slot;
 * a stack of anything a hand can hold into a hand; anything into the crafting grid; fuel or an item that holds energy
 * into the burner). The turtle's slots (9 or 16 by its tier) are its {@code inventory}.
 * <p>
 * A turtle never changes its own upgrades, modules or burner this way: those methods fail with {@code EPERM} when the
 * turtle itself calls them. Its hands and crafting grid it may fill and empty, as it does with {@code turtle.equip}
 * and {@code turtle.toGrid} anyway.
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

    /**
     * What a turtle's hands hold.
     *
     * @param left  The item in the left hand, {@code null} if it is empty.
     * @param right The item in the right hand (the main hand), {@code null} if it is empty.
     */
    public record HandItems(@Nullable Detail<ItemDetail> left, @Nullable Detail<ItemDetail> right) {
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
        return slots(new UpgradeSlotsContainer(access().getUpgradeSlots()));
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
     * Get what the turtle's hands hold, with the wear of a tool, as the turtle's own {@code turtle.getHand(hand)}
     * reports it.
     *
     * @return The hands' items, or {@code null} if the turtle has no hands.
     * @cc.usage Print what the turtle in front holds in its right hand.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * console.log(other.getHands()?.right?.name ?? 'nothing');
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable HandItems getHands() {
        var hands = access().getHands();
        if (!hands.present()) return null;
        return new HandItems(handDetails(hands.get(TurtleSide.LEFT)), handDetails(hands.get(TurtleSide.RIGHT)));
    }

    private static @Nullable Detail<ItemDetail> handDetails(ItemStack stack) {
        return stack.isEmpty() ? null : ItemDetails.details(stack);
    }

    /**
     * Get the turtle's crafting grid and what it holds. Its nine slots count row by row, as the turtle's own
     * {@code turtle.getGrid()} counts them.
     *
     * @return The grid's slots, or {@code null} if the turtle has no crafting grid.
     * @cc.usage Print what the crafting grid of the turtle in front holds.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * for (const [slot, item] of other.getGrid()?.items ?? []) console.log(`${slot}: ${item.name}`);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final @Nullable TurtleSlots getGrid() {
        var crafting = access().getCrafting();
        return crafting.present() ? slots(crafting.grid()) : null;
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
     *                         upgrade adds module slots that hold modules, or hands that hold items; if the target does
     *                         not exist or is no inventory, or a slot is out of range.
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
        var container = new UpgradeSlotsContainer(access().getUpgradeSlots());
        if (slot < container.getContainerSize() && !container.getItem(slot).isEmpty() && !container.mayTake(slot)) {
            throw ScriptError.state(TurtleErrorCodes.SLOTS_IN_USE, "The module slots or hands of this upgrade hold items").exception();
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
        return pull(computer, new UpgradeSlotsContainer(access().getUpgradeSlots()), fromName, fromSlot, slot, Optional.of(1));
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
     * Move items out of one of the turtle's hands to another inventory. The turtle may call it itself.
     *
     * @param computer The current computer.
     * @param hand     The hand, {@code "left"} or {@code "right"}.
     * @param toName   The id of the inventory to move them to.
     * @param limit    The most items to move, else all.
     * @param toSlot   The slot to move them to, else any.
     * @return The number of items moved: 0 if the hand is empty or the inventory has no room.
     * @throws ScriptException {@code ERR_TURTLE_NO_HANDS} if the turtle has no hands; if the target does not exist or
     *                         is no inventory, or a slot is out of range.
     * @cc.usage Put what the turtle in front holds in its right hand into a chest.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * const [chest] = peripheral.find('minecraft:chest');
     * other.pushHand('right', chest.id);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pushHand(
        IComputerAccess computer, TurtleSide hand, String toName, Optional<Integer> limit,
        @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        checkHands();
        return push(computer, new HandsContainer(access()), HandsContainer.slot(hand), toName, toSlot, limit);
    }

    /**
     * Move items from another inventory into one of the turtle's hands, which holds a stack of anything but items
     * that need aiming (a bow, a crossbow, a trident, anything thrown). The turtle may call it itself.
     *
     * @param computer The current computer.
     * @param fromName The id of the inventory to move them from.
     * @param fromSlot The slot to move them from.
     * @param hand     The hand, {@code "left"} or {@code "right"}.
     * @param limit    The most items to move, else as many as fit.
     * @return The number of items moved: 0 if there is nothing or the hand holds another item.
     * @throws ScriptException {@code ERR_TURTLE_NO_HANDS} if the turtle has no hands; {@code ERR_TURTLE_CANNOT_HOLD}
     *                         if a hand cannot hold the item; if the source does not exist or is no inventory, or a slot
     *                         is out of range.
     * @cc.usage Give the turtle in front a pickaxe from the first slot of a chest.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * const [chest] = peripheral.find('minecraft:chest');
     * other.pullHand(chest.id, 0, 'right');
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pullHand(
        IComputerAccess computer, String fromName, @Index @IntegerValued @Range(min = 0) int fromSlot, TurtleSide hand,
        Optional<Integer> limit
    ) throws ScriptException {
        checkHands();
        var location = computer.getAvailablePeripheral(fromName);
        var from = location == null ? null : PlatformHelper.get().getContainer(location);
        if (from != null && fromSlot < from.size() && !TurtleHands.canHold(from.getItem(fromSlot))) {
            throw ScriptError.state(TurtleErrorCodes.CANNOT_HOLD, "A hand cannot hold this item").exception();
        }
        return pull(computer, new HandsContainer(access()), fromName, fromSlot, Optional.of(HandsContainer.slot(hand)), limit);
    }

    /**
     * Move items out of a slot of the turtle's crafting grid to another inventory. The turtle may call it itself.
     *
     * @param computer The current computer.
     * @param gridSlot The grid slot, 0 to 8 (row by row).
     * @param toName   The id of the inventory to move them to.
     * @param limit    The most items to move, else all.
     * @param toSlot   The slot to move them to, else any.
     * @return The number of items moved: 0 if the grid slot is empty or the inventory has no room.
     * @throws ScriptException {@code ERR_TURTLE_NO_CRAFTING} if the turtle has no crafting grid; if the target does not
     *                         exist or is no inventory, or a slot is out of range.
     * @cc.usage Put what lies in the middle of the crafting grid of the turtle in front into a chest.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * const [chest] = peripheral.find('minecraft:chest');
     * other.pushGrid(4, chest.id);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pushGrid(
        IComputerAccess computer, @Index @IntegerValued @Range(min = 0, max = CraftingGrid.SIZE - 1) int gridSlot, String toName,
        Optional<Integer> limit, @Index @IntegerValued @Range(min = 0) Optional<Integer> toSlot
    ) throws ScriptException {
        return push(computer, grid(), gridSlot, toName, toSlot, limit);
    }

    /**
     * Move items from another inventory into a slot of the turtle's crafting grid. The turtle may call it itself.
     *
     * @param computer The current computer.
     * @param fromName The id of the inventory to move them from.
     * @param fromSlot The slot to move them from.
     * @param gridSlot The grid slot, 0 to 8 (row by row).
     * @param limit    The most items to move, else as many as fit.
     * @return The number of items moved: 0 if there is nothing or the grid slot holds another item.
     * @throws ScriptException {@code ERR_TURTLE_NO_CRAFTING} if the turtle has no crafting grid; if the source does not
     *                         exist or is no inventory, or a slot is out of range.
     * @cc.usage Lay a stick from the first slot of a chest into the middle of the crafting grid of the turtle in front.
     * <pre>{@code
     * const [other] = peripheral.find('turtle');
     * const [chest] = peripheral.find('minecraft:chest');
     * other.pullGrid(chest.id, 0, 4, 1);
     * }</pre>
     */
    @ScriptFunction(mainThread = true)
    public final int pullGrid(
        IComputerAccess computer, String fromName, @Index @IntegerValued @Range(min = 0) int fromSlot,
        @Index @IntegerValued @Range(min = 0, max = CraftingGrid.SIZE - 1) int gridSlot, Optional<Integer> limit
    ) throws ScriptException {
        return pull(computer, grid(), fromName, fromSlot, Optional.of(gridSlot), limit);
    }

    private CraftingGrid grid() throws ScriptException {
        var crafting = access().getCrafting();
        if (!crafting.present()) throw ScriptError.state(TurtleErrorCodes.NO_CRAFTING, "The turtle has no crafting grid").exception();
        return crafting.grid();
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

    private void checkHands() throws ScriptException {
        if (!access().getHands().present()) throw ScriptError.state(TurtleErrorCodes.NO_HANDS, "The turtle has no hands").exception();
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
