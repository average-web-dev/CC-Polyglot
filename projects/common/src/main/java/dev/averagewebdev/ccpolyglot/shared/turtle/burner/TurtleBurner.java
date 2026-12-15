// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.burner;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.impl.TurtleFuelHandlers;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.peripheral.PeripheralEvents;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.FurnaceFuelHandler;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleUtil;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.BurnerContents.Flame;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The turtle's burner: one slot outside its inventory (hoppers and pipes never reach it) and the flame.
 * <p>
 * Nothing burns by itself: {@link #light()} lights one item, whose energy then comes in over time at the turtle's
 * burn rate (the {@code cc_polyglot:burn_rate} attribute). The flame pauses while the turtle is full. A fluid from an
 * equipped tank burns in the same flame ({@link #lightFluid}, {@link #startFeed}). An energy item in the slot is charged
 * or discharged as the {@link BurnerMode mode} says.
 * <p>
 * Ticked by the turtle on the server only, so a burn neither goes on while the turtle is an item nor while its chunk is
 * unloaded.
 */
public final class TurtleBurner {
    private final TurtleAccessInternal turtle;
    private final Runnable changed;
    private final Consumer<Record> events;

    private ItemStack item = ItemStack.EMPTY;
    // A copy of the slot as it was after the last change: screens grow the stack in place.
    private ItemStack seen = ItemStack.EMPTY;
    private @Nullable Flame flame;
    private BurnerMode mode = BurnerMode.OFF;
    private @Nullable Integer feeder;

    /**
     * @param turtle  The turtle the burner belongs to.
     * @param changed Called when the burner's state changed (to save the turtle).
     * @param events  Queues an event on the turtle's computer.
     */
    public TurtleBurner(TurtleAccessInternal turtle, Runnable changed, Consumer<Record> events) {
        this.turtle = turtle;
        this.changed = changed;
        this.events = events;
    }

    /** A failure of a burner operation, with its {@code ERR_TURTLE_*} code. */
    public static final class BurnerException extends Exception {
        private static final long serialVersionUID = 1L;

        private final String code;
        private final String reason;

        BurnerException(String code, String message) {
            super(message, null, false, false);
            this.code = code;
            reason = message;
        }

        public String code() {
            return code;
        }

        /**
         * This failure as a script error.
         *
         * @return The error, with its code.
         */
        public ScriptException toScript() {
            return ScriptError.state(code, reason).exception();
        }
    }

    // State

    public BurnerContents contents() {
        return new BurnerContents(item.copy(), Optional.ofNullable(flame), mode);
    }

    /** Load what a saved turtle or a turtle item held. A tank that was feeding does not feed any more. */
    public void load(BurnerContents contents) {
        item = contents.item().copy();
        seen = item.copy();
        flame = contents.flame().orElse(null);
        mode = contents.mode();
        feeder = null;
    }

    public ItemStack getItem() {
        return item;
    }

    /**
     * Put an item into the slot, as a player does in the turtle's screen. Queues {@code turtle_burner} when something
     * was put in.
     *
     * @param stack The new contents of the slot.
     */
    public void setItem(ItemStack stack) {
        var added = !stack.isEmpty() && (seen.isEmpty() || !ItemStack.isSameItemSameComponents(seen, stack) || stack.getCount() > seen.getCount());
        item = stack;
        markChanged();
        if (added) events.accept(new PeripheralEvents.TurtleBurner());
    }

    /** The slot's stack was changed in place (a screen added to it). */
    public void setChanged() {
        setItem(item);
    }

    private void markChanged() {
        seen = item.copy();
        changed.run();
    }

    public @Nullable Flame getFlame() {
        return flame;
    }

    public BurnerMode getMode() {
        return mode;
    }

    public void setMode(BurnerMode mode) {
        this.mode = mode;
        markChanged();
    }

    /** The module slot of the tank that feeds the burner, or {@code null}. */
    public @Nullable Integer getFeeder() {
        return feeder;
    }

    public int getRate() {
        return turtle.getAttributes().getInt(ModRegistry.CarrierAttributes.BURN_RATE.get());
    }

    /**
     * Whether the burner takes this item: fuel, or an item that holds energy.
     *
     * @param stack The item.
     * @return Whether it may go into the burner.
     */
    public boolean accepts(ItemStack stack) {
        return !stack.isEmpty() && (TurtleFuelHandlers.isFuel(turtle, stack) || isEnergyItem(stack));
    }

    /**
     * Whether an item may go into the burner, as far as a client can tell without the turtle: what a furnace burns, or
     * an item that holds energy. The server checks {@link #accepts} again.
     *
     * @param stack The item.
     * @return Whether it looks like it may go into the burner.
     */
    public static boolean mayHold(ItemStack stack) {
        return !stack.isEmpty() && (PlatformHelper.get().getBurnTime(stack) > 0 || isEnergyItem(stack));
    }

    private static boolean isEnergyItem(ItemStack stack) {
        return PlatformHelper.get().getEnergyStorage(PlatformHelper.ItemReference.readOnly(stack.copyWithCount(1))) != null;
    }

    // Script operations

    /**
     * Move items from a stack into the burner.
     *
     * @param from  The stack to take from; shrunk by what moved.
     * @param count The most to move; {@code 0} only checks.
     * @return How many moved.
     * @throws BurnerException If the items are no fuel (and hold no energy), or the burner holds another item or is full.
     */
    public int fill(ItemStack from, int count) throws BurnerException {
        if (from.isEmpty()) return 0;
        if (!accepts(from)) throw new BurnerException(TurtleErrorCodes.NOT_FUEL, "Items not combustible");
        if (!item.isEmpty() && !ItemStack.isSameItemSameComponents(item, from)) {
            throw new BurnerException(TurtleErrorCodes.NO_SPACE, "The burner holds another item");
        }
        var room = item.isEmpty() ? from.getMaxStackSize() : item.getMaxStackSize() - item.getCount();
        if (room <= 0 && count > 0) throw new BurnerException(TurtleErrorCodes.NO_SPACE, "The burner is full");
        var moved = Math.min(Math.min(count, room), from.getCount());
        if (moved <= 0) return 0;

        var into = item.isEmpty() ? from.copyWithCount(moved) : item.copyWithCount(item.getCount() + moved);
        from.shrink(moved);
        setItem(into);
        return moved;
    }

    /**
     * Take items out of the burner.
     *
     * @param count The most to take.
     * @return What was taken (possibly empty).
     */
    public ItemStack take(int count) {
        if (item.isEmpty() || count <= 0) return ItemStack.EMPTY;
        var taken = item.split(count);
        markChanged();
        return taken;
    }

    /**
     * Light one item from the slot. What it leaves (an empty bucket, a reusable fuel) goes back into the slot when that
     * is empty, else into the turtle's inventory or onto the ground.
     *
     * @return The energy it will give.
     * @throws BurnerException If a flame burns or a tank feeds, or the slot holds no fuel.
     */
    public long light() throws BurnerException {
        checkIdle();
        var handler = TurtleFuelHandlers.find(turtle, item);
        if (handler == null) {
            throw new BurnerException(TurtleErrorCodes.NOT_FUEL, item.isEmpty() ? "The burner is empty" : "Items not combustible");
        }

        var one = item.split(1);
        var energy = Math.max(0, handler.burn(turtle, one));
        var remainder = PlatformHelper.get().getCraftingRemainingItem(one);
        if (!remainder.isEmpty()) {
            if (item.isEmpty()) {
                item = remainder;
            } else {
                TurtleUtil.storeItemOrDrop(turtle, remainder);
            }
        }

        if (energy > 0) flame = new Flame(BuiltInRegistries.ITEM.getKey(one.getItem()), BurnerContents.BURNER, energy, energy);
        markChanged();
        if (energy == 0) events.accept(new PeripheralEvents.TurtleBurnt(BuiltInRegistries.ITEM.getKey(one.getItem()).toString(), 0, BurnerContents.BURNER));
        return energy;
    }

    /**
     * Light fluid drained from a tank as one flame, as a bucket in the slot burns.
     *
     * @param fluid  The fluid.
     * @param slot   The tank's module slot.
     * @param energy The energy it gives.
     * @throws BurnerException If a flame burns or a tank feeds.
     */
    public void lightFluid(Fluid fluid, int slot, long energy) throws BurnerException {
        checkIdle();
        flame = new Flame(BuiltInRegistries.FLUID.getKey(fluid), sourceOf(slot), energy, energy);
        markChanged();
    }

    /** Fail with {@code ERR_TURTLE_BUSY} if a flame burns or a tank feeds the burner. */
    public void checkIdle() throws BurnerException {
        if (feeder != null) throw new BurnerException(TurtleErrorCodes.BUSY, "A tank feeds the burner");
        if (flame != null) throw new BurnerException(TurtleErrorCodes.BUSY, "The burner is burning");
    }

    /**
     * Let a tank module feed the flame, a millibucket at a time.
     *
     * @param slot The tank's module slot.
     * @throws BurnerException If a flame burns or another tank feeds.
     */
    public void startFeed(int slot) throws BurnerException {
        if (Objects.equals(feeder, slot)) return;
        checkIdle();
        feeder = slot;
        markChanged();
    }

    /**
     * Restore a tank's feed when a saved turtle is loaded (not when it was an item).
     *
     * @param slot The tank's module slot.
     */
    public void restoreFeed(int slot) {
        feeder = slot;
    }

    /**
     * Stop a tank's feed. The millibucket that burns goes on burning.
     *
     * @param slot The tank's module slot.
     */
    public void stopFeed(int slot) {
        if (!Objects.equals(feeder, slot)) return;
        feeder = null;
        if (flame == null || flame.energyLeft() <= 0) flameOut();
        markChanged();
    }

    // Ticking

    public void tick() {
        if (feeder != null && (flame == null || flame.energyLeft() <= 0) && hasRoom()) feed(feeder);

        if (flame != null) {
            var give = (int) Math.min(Math.min(getRate(), flame.energyLeft()), turtle.getEnergyCapacity() - turtle.getEnergyLevel());
            if (give > 0) {
                turtle.addEnergy(give);
                flame = new Flame(flame.fuel(), flame.source(), flame.energyLeft() - give, flame.total());
                markChanged();
            }
            if (flame.energyLeft() <= 0 && feeder == null) flameOut();
        }

        if (mode != BurnerMode.OFF && !item.isEmpty()) exchangeEnergy();
    }

    private boolean hasRoom() {
        return turtle.getEnergyLevel() < turtle.getEnergyCapacity();
    }

    private void flameOut() {
        var out = flame;
        flame = null;
        markChanged();
        if (out != null) events.accept(new PeripheralEvents.TurtleBurnt(out.fuel().toString(), out.total(), out.source()));
    }

    /** Drain the next millibucket of fuel from a feeding tank; the feed ends when there is none. */
    private void feed(int slot) {
        var tank = tankIn(slot);
        if (tank != null) {
            for (var held : tank.tanks()) {
                if (held.isEmpty()) continue;
                var perMb = energyPerBucket(held.fluid()) / FluidContainer.BUCKET;
                if (perMb <= 0) continue;
                var drained = tank.extract(held.fluid(), 1, false);
                if (drained.isEmpty()) continue;

                var total = flame == null ? 0 : flame.total();
                flame = new Flame(BuiltInRegistries.FLUID.getKey(held.fluid()), sourceOf(slot), perMb, total + perMb);
                markChanged();
                return;
            }
        }
        feeder = null;
        flameOut();
    }

    /**
     * The source of a flame from a tank module: its device id, as scripts know it.
     *
     * @param slot The tank's module slot.
     * @return The source.
     */
    public String sourceOf(int slot) {
        var module = turtle.getModules().get(slot);
        if (module == null) return BurnerContents.BURNER;
        var id = module.deviceId();
        return id != null ? id : BuiltInRegistries.ITEM.getKey(module.item().getItem()).toString();
    }

    /** The tank in a module slot, as a fluid container whose changes are kept in the module. */
    public @Nullable FluidContainer tankIn(int slot) {
        var module = turtle.getModules().get(slot);
        if (module == null || module.item().isEmpty()) return null;
        var handle = module.handle();
        return PlatformHelper.get().getFluidContainer(new PlatformHelper.ItemReference() {
            @Override
            public ItemStack get() {
                return handle.getItem();
            }

            @Override
            public void set(ItemStack stack) {
                handle.setItem(stack);
            }
        });
    }

    /** The module in a slot was taken out or replaced: a feed from it ends. */
    public void onModuleChanged(int slot) {
        if (Objects.equals(feeder, slot)) stopFeed(slot);
    }

    /**
     * The energy (FE) a bucket of a fluid gives: what its bucket gives in the burner. Not a fuel: 0.
     *
     * @param fluid The fluid.
     * @return The energy per 1000 mB.
     */
    public static long energyPerBucket(Fluid fluid) {
        if (fluid == Fluids.EMPTY) return 0;
        var bucket = new ItemStack(fluid.getBucket());
        return bucket.isEmpty() ? 0 : FurnaceFuelHandler.energyOf(bucket);
    }

    private void exchangeEnergy() {
        var reference = new PlatformHelper.ItemReference() {
            @Override
            public ItemStack get() {
                return item;
            }

            @Override
            public void set(ItemStack stack) {
                item = stack;
                markChanged();
            }
        };
        var storage = PlatformHelper.get().getEnergyStorage(reference);
        if (storage == null) return;

        if (mode == BurnerMode.CHARGE) {
            var amount = Math.min(turtle.getMaxDischargeRate(), turtle.getEnergyLevel());
            var moved = amount <= 0 ? 0 : storage.receiveEnergy(amount, false);
            if (moved > 0) turtle.consumeEnergy(Math.min(moved, amount));
        } else {
            var space = Math.min(turtle.getMaxChargeRate(), turtle.getEnergyCapacity() - turtle.getEnergyLevel());
            var moved = space <= 0 ? 0 : storage.extractEnergy(space, false);
            if (moved > 0) turtle.addEnergy(Math.min(moved, space));
        }
    }
}
