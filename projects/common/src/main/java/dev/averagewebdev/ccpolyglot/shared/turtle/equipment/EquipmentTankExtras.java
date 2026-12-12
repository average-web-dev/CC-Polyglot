// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquippedItem;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlayer;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;

import java.util.Optional;

/**
 * The turtle's verbs of an item with fluids equipped on it (a tank): it pumps fluids from the world, from tanks and
 * cauldrons in front of, above or below the turtle, and from buckets and other fluid containers in the turtle's
 * inventory; it pours them back the same ways, and burns fuel fluids (lava). Amounts are in millibuckets (mB): a bucket
 * is 1000 mB.
 * <p>
 * A method that has nothing to move (an empty tank, no fluid in front, an empty slot) returns {@code 0}. A move the
 * world refuses throws an error with a {@code code}: {@code ERR_TURTLE_NO_SPACE} (the receiving side is full or holds
 * another fluid), {@code ERR_TURTLE_PROTECTED}, {@code ERR_TURTLE_OBSTRUCTED} (the fluid cannot be placed there) or
 * {@code ERR_TURTLE_NOT_FUEL}.
 *
 * @cc.module turtle_equipment.fluid_storage
 */
public final class EquipmentTankExtras {
    private static final String NO_SPACE = TurtleErrorCodes.NO_SPACE;
    private static final String PROTECTED = TurtleErrorCodes.PROTECTED;
    private static final String OBSTRUCTED = TurtleErrorCodes.OBSTRUCTED;
    private static final String NOT_FUEL = TurtleErrorCodes.NOT_FUEL;

    private final EquippedItem item;
    private final TurtleEquipmentCarrier carrier;

    EquipmentTankExtras(EquippedItem item, TurtleEquipmentCarrier carrier) {
        this.item = item;
        this.carrier = carrier;
    }

    /**
     * Pump fluid in from the block in front of the turtle: a tank or cauldron, or a source block of the world
     * (a whole bucket, 1000 mB, which needs room for 1000 mB). Flowing fluid cannot be pumped.
     *
     * @param limit The most to pump, in millibuckets. Defaults to as much as possible.
     * @return The amount pumped, {@code 0} if there was nothing to pump.
     * @throws ScriptException If the tank has no room for the fluid, or the block is protected.
     */
    @ScriptFunction(mainThread = true)
    public int pump(Optional<Integer> limit) throws ScriptException {
        return pump(carrier.turtle().getDirection(), limit);
    }

    /**
     * Pump fluid in from the block above the turtle.
     *
     * @param limit The most to pump, in millibuckets. Defaults to as much as possible.
     * @return The amount pumped, {@code 0} if there was nothing to pump.
     * @throws ScriptException If the tank has no room for the fluid, or the block is protected.
     * @see #pump(Optional)
     */
    @ScriptFunction(mainThread = true)
    public int pumpUp(Optional<Integer> limit) throws ScriptException {
        return pump(Direction.UP, limit);
    }

    /**
     * Pump fluid in from the block below the turtle.
     *
     * @param limit The most to pump, in millibuckets. Defaults to as much as possible.
     * @return The amount pumped, {@code 0} if there was nothing to pump.
     * @throws ScriptException If the tank has no room for the fluid, or the block is protected.
     * @see #pump(Optional)
     */
    @ScriptFunction(mainThread = true)
    public int pumpDown(Optional<Integer> limit) throws ScriptException {
        return pump(Direction.DOWN, limit);
    }

    /**
     * Pour fluid out into the block in front of the turtle: into a tank or cauldron, or as a source block into
     * the world (a whole bucket, 1000 mB, following the rules of a bucket: it waterlogs, and water evaporates
     * in the Nether).
     *
     * @param limit The most to pour, in millibuckets. Defaults to as much as possible.
     * @return The amount poured, {@code 0} if the tank is empty or holds less than a bucket for the world.
     * @throws ScriptException If the receiving tank has no room, the block is protected, or the fluid cannot
     *                         be placed there.
     */
    @ScriptFunction(mainThread = true)
    public int pour(Optional<Integer> limit) throws ScriptException {
        return pour(carrier.turtle().getDirection(), limit);
    }

    /**
     * Pour fluid out into the block above the turtle.
     *
     * @param limit The most to pour, in millibuckets. Defaults to as much as possible.
     * @return The amount poured, {@code 0} if the tank is empty or holds less than a bucket for the world.
     * @throws ScriptException If the receiving tank has no room, the block is protected, or the fluid cannot
     *                         be placed there.
     * @see #pour(Optional)
     */
    @ScriptFunction(mainThread = true)
    public int pourUp(Optional<Integer> limit) throws ScriptException {
        return pour(Direction.UP, limit);
    }

    /**
     * Pour fluid out into the block below the turtle.
     *
     * @param limit The most to pour, in millibuckets. Defaults to as much as possible.
     * @return The amount poured, {@code 0} if the tank is empty or holds less than a bucket for the world.
     * @throws ScriptException If the receiving tank has no room, the block is protected, or the fluid cannot
     *                         be placed there.
     * @see #pour(Optional)
     */
    @ScriptFunction(mainThread = true)
    public int pourDown(Optional<Integer> limit) throws ScriptException {
        return pour(Direction.DOWN, limit);
    }

    /**
     * Fill an item in the turtle's inventory from this tank: an empty bucket becomes a water bucket, an item
     * tank takes what fits. Of a stack of buckets one is filled; it goes elsewhere into the inventory, or is
     * dropped when there is no room.
     *
     * @param slot  The turtle's slot. Defaults to the selected one.
     * @param limit The most to move, in millibuckets. Defaults to as much as possible.
     * @return The amount moved, {@code 0} if the tank or the slot is empty.
     * @throws ScriptException If the slot is out of range or does not hold a fluid container, or the item has
     *                         no room for the fluid.
     */
    @ScriptFunction(mainThread = true)
    public int fill(@Index Optional<Integer> slot, Optional<Integer> limit) throws ScriptException {
        var tank = item.fluids();
        return withItem(slot, item -> transfer(tank, item, limit(limit)));
    }

    /**
     * Drain an item in the turtle's inventory into this tank: a water bucket becomes an empty bucket.
     *
     * @param slot  The turtle's slot. Defaults to the selected one.
     * @param limit The most to move, in millibuckets. Defaults to as much as possible.
     * @return The amount moved, {@code 0} if the item or the slot is empty.
     * @throws ScriptException If the slot is out of range or does not hold a fluid container, or the tank has
     *                         no room for the fluid.
     */
    @ScriptFunction(mainThread = true)
    public int drain(@Index Optional<Integer> slot, Optional<Integer> limit) throws ScriptException {
        var tank = item.fluids();
        return withItem(slot, item -> transfer(item, tank, limit(limit)));
    }

    /**
     * Burn fluid from this tank as the turtle's fuel. A fluid is fuel when its bucket is (lava): 1000 mB give
     * as much energy as the bucket. No more is burnt than the turtle has room for. A tank of several fluids (a
     * multi-tank) burns the first one that is fuel.
     *
     * @param limit The most to burn, in millibuckets. Defaults to as much as the turtle has room for.
     * @return The amount burnt, {@code 0} if the tank is empty or the turtle is full.
     * @throws ScriptException If the fluid is not a fuel.
     */
    @ScriptFunction(mainThread = true)
    public int refuel(Optional<Integer> limit) throws ScriptException {
        var tank = item.fluids();
        var max = limit(limit);
        if (first(tank).isEmpty() || max == 0) return 0;

        var contents = FluidContainer.Amount.EMPTY;
        var energyPerBucket = 0L;
        for (var held : tank.tanks()) {
            if (held.isEmpty()) continue;
            energyPerBucket = energyPerBucket(((ServerLevel) carrier.turtle().getLevel()).getServer(), held.fluid());
            if (energyPerBucket > 0) {
                contents = held;
                break;
            }
        }
        if (energyPerBucket <= 0) throw error("Fluid not combustible", NOT_FUEL);

        var space = carrier.turtle().getEnergyCapacity() - carrier.turtle().getEnergyLevel();
        if (space <= 0) return 0;

        var wanted = Math.min(max, (long) Math.ceil(space * (double) FluidContainer.BUCKET / energyPerBucket));
        var burnt = tank.extract(contents.fluid(), wanted, false);
        if (burnt.isEmpty()) return 0;

        carrier.turtle().addEnergy((int) Math.min(Integer.MAX_VALUE, burnt.amount() * energyPerBucket / FluidContainer.BUCKET));
        return (int) burnt.amount();
    }

    private static long energyPerBucket(MinecraftServer server, Fluid fluid) {
        var bucket = new ItemStack(fluid.getBucket());
        if (bucket.isEmpty()) return 0;
        return (long) PlatformHelper.get().getBurnTime(server, bucket) * Config.turtleFuelToEnergyFactor;
    }

    private int pump(Direction direction, Optional<Integer> limit) throws ScriptException {
        var tank = item.fluids();
        var max = limit(limit);
        if (max == 0) return 0;

        var level = (ServerLevel) carrier.turtle().getLevel();
        var pos = carrier.turtle().getPosition().relative(direction);
        var player = TurtlePlayer.getWithPosition(carrier.turtle(), carrier.turtle().getPosition(), direction);
        if (player.isBlockProtected(level, pos)) throw error("Cannot pump from protected block", PROTECTED);

        var storage = PlatformHelper.get().getFluidContainer(level, pos, direction.getOpposite());
        if (storage != null) return transfer(storage, tank, max);

        var state = level.getBlockState(pos);
        var fluidState = state.getFluidState();
        if (!fluidState.isSource() || !(state.getBlock() instanceof BucketPickup pickup) || max < FluidContainer.BUCKET) {
            return 0;
        }

        var fluid = fluidState.getType();
        if (tank.insert(fluid, FluidContainer.BUCKET, true) < FluidContainer.BUCKET) throw noSpace();
        if (pickup.pickupBlock(player.player(), level, pos, state).isEmpty()) return 0;

        tank.insert(fluid, FluidContainer.BUCKET, false);
        pickup.getPickupSound().ifPresent(sound -> level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0f, 1.0f));
        level.gameEvent(player.player(), GameEvent.FLUID_PICKUP, pos);
        return FluidContainer.BUCKET;
    }

    private int pour(Direction direction, Optional<Integer> limit) throws ScriptException {
        var tank = item.fluids();
        var contents = first(tank);
        var max = limit(limit);
        if (contents.isEmpty() || max == 0) return 0;

        var level = (ServerLevel) carrier.turtle().getLevel();
        var pos = carrier.turtle().getPosition().relative(direction);
        var player = TurtlePlayer.getWithPosition(carrier.turtle(), carrier.turtle().getPosition(), direction);
        if (player.isBlockProtected(level, pos)) throw error("Cannot pour into protected block", PROTECTED);

        var storage = PlatformHelper.get().getFluidContainer(level, pos, direction.getOpposite());
        if (storage != null) return transfer(tank, storage, max);

        if (max < FluidContainer.BUCKET || tank.extract(contents.fluid(), FluidContainer.BUCKET, true).amount() < FluidContainer.BUCKET) {
            return 0;
        }

        if (!(contents.fluid().getBucket() instanceof BucketItem bucket) || !bucket.emptyContents(player.player(), level, pos, null)) {
            throw error("Cannot place fluid here", OBSTRUCTED);
        }

        tank.extract(contents.fluid(), FluidContainer.BUCKET, false);
        return FluidContainer.BUCKET;
    }

    /**
     * Move fluid between two containers, failing when there was fluid to move but the receiver took none.
     */
    private static int transfer(FluidContainer from, FluidContainer to, long max) throws ScriptException {
        if (max == 0) return 0;
        var moved = FluidContainer.move(from, to, max);
        if (moved.isEmpty() && !first(from).isEmpty()) throw noSpace();
        return (int) moved.amount();
    }

    private interface ItemAction {
        int apply(FluidContainer item) throws ScriptException;
    }

    /**
     * Run an action on one item of a turtle slot as a fluid container, then put what it became back.
     */
    private int withItem(Optional<Integer> slotArg, ItemAction action) throws ScriptException {
        var inventory = carrier.turtle().getInventory();
        var slot = slotArg.orElse(carrier.turtle().getSelectedSlot());
        if (slot < 0 || slot >= inventory.getContainerSize()) {
            throw ArgumentError.indexRange(ArgumentError.Position.of(0, "slot"), 0, inventory.getContainerSize() - 1);
        }

        var stack = inventory.getItem(slot);
        if (stack.isEmpty()) return 0;

        var reference = new PlatformHelper.ItemReference() {
            private ItemStack slotItem = stack.copyWithCount(1);

            @Override
            public ItemStack get() {
                return slotItem;
            }

            @Override
            public void set(ItemStack stack) {
                slotItem = stack;
            }
        };
        var container = PlatformHelper.get().getFluidContainer(reference);
        if (container == null) throw new ScriptException("Item is not a fluid container");

        var moved = action.apply(container);
        if (moved == 0) return 0;

        var rest = stack.copyWithCount(stack.getCount() - 1);
        if (rest.isEmpty()) {
            inventory.setItem(slot, reference.get());
        } else {
            inventory.setItem(slot, rest);
            TurtleUtil.storeItemOrDrop(carrier.turtle(), reference.get());
        }
        inventory.setChanged();
        return moved;
    }

    private static FluidContainer.Amount first(FluidContainer container) {
        for (var tank : container.tanks()) {
            if (!tank.isEmpty()) return tank;
        }
        return FluidContainer.Amount.EMPTY;
    }

    private static long limit(Optional<Integer> limit) throws ScriptException {
        if (limit.isEmpty()) return Integer.MAX_VALUE;
        if (limit.get() < 0) throw new ScriptException("Limit must be 0 or more");
        return limit.get();
    }

    private static ScriptException noSpace() {
        return error("No room for this fluid", NO_SPACE);
    }

    private static ScriptException error(String message, String code) {
        return ScriptError.state(code, message).exception();
    }
}
