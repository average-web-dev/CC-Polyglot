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
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.IntegerValued;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.TurtleBurner;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtlePlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.Optional;

/**
 * The turtle's verbs of an item with fluids equipped on it (a tank): it pumps fluids from the world, from tanks and
 * cauldrons in front of, above or below the turtle, and from buckets and other fluid containers in the turtle's
 * inventory; it pours them back the same ways, and burns fuel fluids (lava) in the turtle's burner. Amounts are in
 * millibuckets (mB): a bucket is 1000 mB.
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
     * Burn fluid from this tank in the turtle's burner, as one flame: the fluid is drained at once, as a bucket in the
     * burner burns, and its energy comes in over time at the turtle's burn rate. A fluid is fuel when its bucket is
     * (lava): a millibucket gives a thousandth of what its bucket gives (lava: 100 FE).
     *
     * @param mb    How much to burn, in millibuckets; 1000 by default. Less burns if the tank holds less.
     * @param fluid Which fluid to burn (an id, {@code "minecraft:lava"}); by default the first fuel in the tank.
     * @return The amount drained, {@code 0} if the tank holds none of it.
     * @throws ScriptException With code {@code ERR_TURTLE_NOT_FUEL} if the fluid is not a fuel, {@code ERR_TURTLE_BUSY}
     *                         if a flame burns already or a tank feeds the burner.
     * @see #feedBurner(boolean)
     */
    @ScriptFunction(mainThread = true)
    public int burn(@IntegerValued @Range(min = 1) Optional<Integer> mb, Optional<String> fluid) throws ScriptException {
        var tank = item.fluids();
        var wanted = fluid.isPresent() ? fluidOf(fluid.get()) : null;

        FluidContainer.Amount held = FluidContainer.Amount.EMPTY;
        for (var contents : tank.tanks()) {
            if (contents.isEmpty()) continue;
            if (wanted != null ? contents.fluid() == wanted : TurtleBurner.energyPerBucket(contents.fluid()) > 0) {
                held = contents;
                break;
            }
            if (wanted == null && held.isEmpty()) held = contents;
        }
        if (held.isEmpty()) return 0;

        var perBucket = TurtleBurner.energyPerBucket(held.fluid());
        if (perBucket <= 0) throw error("Fluid not combustible", NOT_FUEL);
        var burner = burner();
        try {
            burner.checkIdle();
        } catch (TurtleBurner.BurnerException e) {
            throw e.toScript();
        }

        var drained = tank.extract(held.fluid(), mb.orElse(FluidContainer.BUCKET), false);
        if (drained.isEmpty()) return 0;
        try {
            burner.lightFluid(drained.fluid(), carrier.side(), drained.amount() * perBucket / FluidContainer.BUCKET);
        } catch (TurtleBurner.BurnerException e) {
            throw e.toScript();
        }
        return (int) drained.amount();
    }

    /**
     * Let this tank feed the turtle's burner, or stop it. While on, the tank feeds the flame a millibucket of its fuel
     * at a time whenever the turtle has room for more energy (it pauses while the turtle is full), until it is switched
     * off, holds no more fuel or is unequipped. Meanwhile {@code turtle.burn()} fails with {@code ERR_TURTLE_BUSY}.
     *
     * @param on Whether to feed.
     * @throws ScriptException With code {@code ERR_TURTLE_NOT_FUEL} if the tank holds no fuel, {@code ERR_TURTLE_BUSY}
     *                         if another flame burns or the other tank feeds the burner.
     * @see #burn(Optional, Optional)
     */
    @ScriptFunction(mainThread = true)
    public void feedBurner(boolean on) throws ScriptException {
        var burner = burner();
        if (!on) {
            burner.stopFeed(carrier.side());
            return;
        }

        var fuel = false;
        for (var contents : item.fluids().tanks()) {
            if (!contents.isEmpty() && TurtleBurner.energyPerBucket(contents.fluid()) > 0) fuel = true;
        }
        if (!fuel) throw error("The tank holds no fuel", NOT_FUEL);
        try {
            burner.startFeed(carrier.side());
        } catch (TurtleBurner.BurnerException e) {
            throw e.toScript();
        }
    }

    private TurtleBurner burner() {
        return ((TurtleAccessInternal) carrier.turtle()).getBurner();
    }

    private static Fluid fluidOf(String name) throws ScriptException {
        var id = ResourceLocation.tryParse(name);
        var fluid = id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
        if (fluid == null || fluid == Fluids.EMPTY) throw new ScriptException("Unknown fluid " + name);
        return fluid;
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
