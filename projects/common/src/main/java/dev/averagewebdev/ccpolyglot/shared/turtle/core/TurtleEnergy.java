// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A turtle's energy (#133): its own store and the batteries equipped on it (equipment with an energy capability; not
 * tools), as one store with the summed energy, capacity and rates. Energy is shared out by capacity, so all keep the
 * same fill ratio ({@link EnergyPool}), and every tick drift is evened out: between the turtle and a battery at the
 * turtle's rates, between batteries at theirs.
 * <p>
 * What goes into or comes out of a battery is first kept here ({@code pending}) and written into the item on the next
 * tick. So flows through the turtle's sides never write an item inside another mod's transaction, and a Fabric
 * transaction is rolled back with {@link #snapshot()} / {@link #restore(State)}.
 * <p>
 * A battery's rate is what its item shows ({@link EnergyPool#rate}): an item that takes or gives everything offered
 * counts with the turtle's maximum rate. Flows through the sides take at most that rate from a battery per tick;
 * the turtle's own actions (moving, the burner, tools) are not limited by it.
 */
public final class TurtleEnergy {
    private final TurtleBrain brain;
    private int own;
    private final @Nullable Battery[] batteries = new Battery[TurtleModules.MAX_SLOTS];
    private final boolean[] stale = new boolean[TurtleModules.MAX_SLOTS];

    TurtleEnergy(TurtleBrain brain) {
        this.brain = brain;
        Arrays.fill(stale, true);
    }

    /**
     * The state that a transaction may roll back.
     *
     * @param own       The turtle's own energy.
     * @param pending   Each battery's pending energy.
     * @param inBudget  Each battery's charge left this tick.
     * @param outBudget Each battery's discharge left this tick.
     */
    public record State(int own, long[] pending, long[] inBudget, long[] outBudget) {
    }

    private final class Battery implements PlatformHelper.ItemReference {
        private final int slot;
        // Read once: the platform changes it in place and hands it back through set().
        private ItemStack item;
        private @Nullable EnergyHandle handle;
        private long stored;
        private long capacity;
        private long pending;
        private long inRate;
        private long outRate;
        private long inBudget;
        private long outBudget;

        private Battery(int slot, ItemStack item) {
            this.slot = slot;
            this.item = item;
            inRate = chargeRate();
            outRate = dischargeRate();
        }

        @Override
        public ItemStack get() {
            return item;
        }

        @Override
        public void set(ItemStack stack) {
            item = stack;
            brain.setBatteryItem(slot, stack);
        }

        private void read() {
            var energy = handle;
            if (energy == null) return;
            stored = Math.max(0, energy.getEnergyStored());
            capacity = Math.max(0, energy.getMaxEnergyStored());
        }

        private long level() {
            return Math.max(0, stored + pending);
        }
    }

    // The stores of the pool; external flows (the turtle's sides) are limited by the rates.

    private EnergyPool.Store ownStore(boolean external) {
        return new EnergyPool.Store() {
            @Override
            public long stored() {
                return ownLevel();
            }

            @Override
            public long capacity() {
                return ownCapacity();
            }

            @Override
            public long receive(long amount, boolean simulate) {
                var room = ownCapacity() - ownLevel();
                var accepted = Math.max(0, Math.min(Math.min(amount, room), external ? chargeRate() : Long.MAX_VALUE));
                if (!simulate) own = ownLevel() + (int) accepted;
                return accepted;
            }

            @Override
            public long extract(long amount, boolean simulate) {
                var given = Math.max(0, Math.min(Math.min(amount, ownLevel()), external ? dischargeRate() : Long.MAX_VALUE));
                if (!simulate) own = ownLevel() - (int) given;
                return given;
            }
        };
    }

    private EnergyPool.Store batteryStore(Battery battery, boolean external) {
        return new EnergyPool.Store() {
            @Override
            public long stored() {
                return battery.level();
            }

            @Override
            public long capacity() {
                return battery.capacity;
            }

            @Override
            public long receive(long amount, boolean simulate) {
                var accepted = Math.max(0, Math.min(Math.min(amount, battery.capacity - battery.level()), external ? battery.inBudget : Long.MAX_VALUE));
                if (!simulate) {
                    battery.pending += accepted;
                    if (external) battery.inBudget -= accepted;
                }
                return accepted;
            }

            @Override
            public long extract(long amount, boolean simulate) {
                var given = Math.max(0, Math.min(Math.min(amount, battery.level()), external ? battery.outBudget : Long.MAX_VALUE));
                if (!simulate) {
                    battery.pending -= given;
                    if (external) battery.outBudget -= given;
                }
                return given;
            }
        };
    }

    private List<EnergyPool.Store> stores(boolean external) {
        var stores = new ArrayList<EnergyPool.Store>(1 + batteries.length);
        stores.add(ownStore(external));
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var battery = battery(slot);
            if (battery != null) stores.add(batteryStore(battery, external));
        }
        return stores;
    }

    // Batteries

    private @Nullable Battery battery(int slot) {
        if (stale[slot]) {
            stale[slot] = false;
            refresh(slot);
        }
        return batteries[slot];
    }

    private void refresh(int index) {
        var old = batteries[index];
        var module = index < brain.getModules().size() ? brain.getModules().get(index) : null;
        var item = module == null || !(module.upgrade() instanceof TurtleEquipment) ? ItemStack.EMPTY : module.item();
        if (item.isEmpty()) {
            if (old != null) fold(old);
            batteries[index] = null;
            return;
        }

        var battery = new Battery(index, item.copy());
        battery.handle = PlatformHelper.get().getEnergyStorage(battery);
        if (battery.handle == null) {
            if (old != null) fold(old);
            batteries[index] = null;
            return;
        }

        if (old != null) {
            battery.pending = old.pending;
            battery.inRate = old.inRate;
            battery.outRate = old.outRate;
            battery.inBudget = old.inBudget;
            battery.outBudget = old.outBudget;
        }
        battery.read();
        batteries[index] = battery;
    }

    /** Move what a battery still had pending into the turtle's own store, as far as it fits. */
    private void fold(Battery battery) {
        if (battery.pending > 0) {
            var put = Math.min(battery.pending, ownCapacity() - ownLevel());
            own = ownLevel() + (int) Math.max(0, put);
            battery.pending -= Math.max(0, put);
        } else if (battery.pending < 0) {
            var taken = Math.min(-battery.pending, ownLevel());
            own = ownLevel() - (int) taken;
            battery.pending += taken;
        }
    }

    /**
     * The module in a slot was replaced: what its battery had pending goes into the turtle's own store.
     *
     * @param slot The module slot.
     */
    void moduleChanged(int slot) {
        var battery = batteries[slot];
        if (battery != null) fold(battery);
        batteries[slot] = null;
        stale[slot] = true;
    }

    /**
     * The item of a module changed outside this class (the battery's own device methods): read it again.
     *
     * @param slot The module slot.
     */
    void itemChanged(int slot) {
        stale[slot] = true;
    }

    /** The module slots the turtle has changed: read every battery again. */
    void slotsChanged() {
        Arrays.fill(stale, true);
    }

    // The sums

    private int ownCapacity() {
        return brain.getOwner().getEnergyCapacity();
    }

    private int ownLevel() {
        return Math.max(0, Math.min(own, ownCapacity()));
    }

    private int chargeRate() {
        return brain.getAttributes().getInt(ModRegistry.CarrierAttributes.CHARGE_RATE.get());
    }

    private int dischargeRate() {
        return brain.getAttributes().getInt(ModRegistry.CarrierAttributes.DISCHARGE_RATE.get());
    }

    public int level() {
        long level = ownLevel();
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var battery = battery(slot);
            if (battery != null) level = EnergyPool.saturatedAdd(level, battery.level());
        }
        return EnergyPool.clamp(Math.min(level, capacity()));
    }

    public int capacity() {
        long capacity = ownCapacity();
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var battery = battery(slot);
            if (battery != null) capacity = EnergyPool.saturatedAdd(capacity, battery.capacity);
        }
        return EnergyPool.clamp(capacity);
    }

    public int maxChargeRate() {
        long rate = chargeRate();
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var battery = battery(slot);
            if (battery != null) rate = EnergyPool.saturatedAdd(rate, battery.inRate);
        }
        return EnergyPool.clamp(rate);
    }

    public int maxDischargeRate() {
        long rate = dischargeRate();
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var battery = battery(slot);
            if (battery != null) rate = EnergyPool.saturatedAdd(rate, battery.outRate);
        }
        return EnergyPool.clamp(rate);
    }

    /**
     * Put energy in, shared out by capacity.
     *
     * @param amount   The most to put in.
     * @param simulate Only report what would go in.
     * @param external Whether it comes through the turtle's sides: then every store takes at most its rate.
     * @return What went in, or would.
     */
    public int receive(int amount, boolean simulate, boolean external) {
        return EnergyPool.clamp(EnergyPool.receive(stores(external), amount, simulate));
    }

    /**
     * Take energy out, shared out by capacity.
     *
     * @param amount   The most to take out.
     * @param simulate Only report what would come out.
     * @param external Whether it leaves through the turtle's sides: then every store gives at most its rate.
     * @return What came out, or would.
     */
    public int extract(int amount, boolean simulate, boolean external) {
        return EnergyPool.clamp(EnergyPool.extract(stores(external), amount, simulate));
    }

    /**
     * Bring the summed energy to a level, shared out by capacity.
     *
     * @param level The new level.
     */
    void setLevel(int level) {
        var difference = (long) level - level();
        if (difference > 0) {
            receive(EnergyPool.clamp(difference), false, false);
        } else if (difference < 0) {
            extract(EnergyPool.clamp(-difference), false, false);
        }
    }

    /**
     * The turtle's own energy, with what its batteries have pending, for saving.
     *
     * @return The energy to save.
     */
    int ownForSave() {
        long level = ownLevel();
        for (var battery : batteries) {
            if (battery != null) level += battery.pending;
        }
        return (int) Math.max(0, Math.min(level, ownCapacity()));
    }

    void setOwn(int level) {
        own = Math.max(0, level);
    }

    /** The capacity dropped (an upgrade was removed): what is over it is lost. */
    void clampOwn() {
        own = ownLevel();
    }

    public State snapshot() {
        var count = batteries.length;
        var pending = new long[count];
        var inBudget = new long[count];
        var outBudget = new long[count];
        for (var i = 0; i < count; i++) {
            var battery = batteries[i];
            if (battery == null) continue;
            pending[i] = battery.pending;
            inBudget[i] = battery.inBudget;
            outBudget[i] = battery.outBudget;
        }
        return new State(own, pending, inBudget, outBudget);
    }

    public void restore(State state) {
        own = state.own();
        for (var i = 0; i < batteries.length; i++) {
            var battery = batteries[i];
            if (battery == null) continue;
            battery.pending = state.pending()[i];
            battery.inBudget = state.inBudget()[i];
            battery.outBudget = state.outBudget()[i];
        }
    }

    // Ticking

    /**
     * Write what is pending into the batteries, find their rates, and even out the fill ratios. Runs on the server,
     * before anything else of the turtle's tick uses its energy.
     *
     * @return Whether the turtle's own energy changed.
     */
    boolean tick() {
        var before = own;
        var present = new ArrayList<Battery>(batteries.length);
        for (var slot = 0; slot < TurtleModules.MAX_SLOTS; slot++) {
            var battery = battery(slot);
            if (battery == null) continue;
            flush(battery);
            probe(battery);
            present.add(battery);
        }
        if (!present.isEmpty()) evenOut(present);
        return own != before;
    }

    private void flush(Battery battery) {
        var handle = battery.handle;
        if (handle != null && battery.pending > 0) {
            battery.pending -= handle.receiveEnergy(EnergyPool.clamp(battery.pending), false);
        } else if (handle != null && battery.pending < 0) {
            battery.pending += handle.extractEnergy(EnergyPool.clamp(-battery.pending), false);
        }
        // What the item did not take (its rate, or it changed meanwhile) goes to the turtle.
        fold(battery);
        battery.read();
    }

    private void probe(Battery battery) {
        var handle = battery.handle;
        if (handle == null) return;
        battery.inRate = EnergyPool.rate(handle.receiveEnergy(Integer.MAX_VALUE, true), battery.capacity - battery.stored, battery.inRate, chargeRate());
        battery.outRate = EnergyPool.rate(handle.extractEnergy(Integer.MAX_VALUE, true), battery.stored, battery.outRate, dischargeRate());
        battery.inBudget = battery.inRate;
        battery.outBudget = battery.outRate;
    }

    private void evenOut(List<Battery> present) {
        var count = present.size() + 1;
        var levels = new long[count];
        var capacities = new long[count];
        var inLimits = new long[count];
        var outLimits = new long[count];
        levels[0] = ownLevel();
        capacities[0] = ownCapacity();
        inLimits[0] = chargeRate();
        outLimits[0] = dischargeRate();
        for (var i = 1; i < count; i++) {
            var battery = present.get(i - 1);
            levels[i] = battery.stored;
            capacities[i] = battery.capacity;
            inLimits[i] = battery.inRate;
            outLimits[i] = battery.outRate;
        }

        var moves = EnergyPool.planEvenOut(levels, capacities, inLimits, outLimits);
        if (moves.isEmpty()) return;

        var stores = new ArrayList<EnergyPool.Store>(count);
        stores.add(ownStore(false));
        for (var battery : present) {
            var handle = battery.handle;
            stores.add(handle == null ? ownStore(false) : EnergyPool.of(handle));
        }
        for (var move : moves) EnergyPool.move(stores.get(move.from()), stores.get(move.to()), move.amount());
        for (var battery : present) battery.read();
    }
}
