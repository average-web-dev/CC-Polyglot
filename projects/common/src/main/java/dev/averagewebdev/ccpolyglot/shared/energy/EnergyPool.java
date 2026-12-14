// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.energy;

import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;

import java.util.ArrayList;
import java.util.List;

/**
 * Energy kept in several stores that act as one (#133): a turtle's own store and its batteries, the batteries of a
 * pocket computer. The stores keep the same fill ratio: energy coming in or going out is shared by capacity, and a
 * store that cannot take or give its share (full, empty, at its rate) passes it on to the others, the first store
 * first; what is left over from rounding goes to the first store too. Drift (a battery just equipped, a battery
 * charged on its own) is evened out over ticks with {@link #planEvenOut}.
 */
public final class EnergyPool {
    private EnergyPool() {
    }

    /** One store of a pool. */
    public interface Store {
        long stored();

        long capacity();

        /**
         * Put energy in.
         *
         * @param amount   The most to put in.
         * @param simulate Only report what would go in.
         * @return What went in, or would.
         */
        long receive(long amount, boolean simulate);

        /**
         * Take energy out.
         *
         * @param amount   The most to take out.
         * @param simulate Only report what would come out.
         * @return What came out, or would.
         */
        long extract(long amount, boolean simulate);
    }

    /**
     * A move of energy from one store to another.
     *
     * @param from   The index of the store giving.
     * @param to     The index of the store taking.
     * @param amount The energy to move.
     */
    public record Move(int from, int to, long amount) {
    }

    public static long stored(List<? extends Store> stores) {
        long total = 0;
        for (var store : stores) total = saturatedAdd(total, Math.max(0, store.stored()));
        return total;
    }

    public static long capacity(List<? extends Store> stores) {
        long total = 0;
        for (var store : stores) total = saturatedAdd(total, Math.max(0, store.capacity()));
        return total;
    }

    /**
     * Put energy into the pool, shared by capacity.
     *
     * @param stores   The stores, the one that takes rounding first.
     * @param amount   The most to put in.
     * @param simulate Only report what would go in.
     * @return What went in, or would.
     */
    public static long receive(List<? extends Store> stores, long amount, boolean simulate) {
        if (amount <= 0 || stores.isEmpty()) return 0;
        var limits = new long[stores.size()];
        for (var i = 0; i < limits.length; i++) limits[i] = Math.max(0, stores.get(i).receive(amount, true));
        var shares = split(amount, capacities(stores), limits);
        if (simulate) return sum(shares);

        long moved = 0;
        for (var i = 0; i < shares.length; i++) {
            if (shares[i] > 0) moved += stores.get(i).receive(shares[i], false);
        }
        return moved;
    }

    /**
     * Take energy out of the pool, shared by capacity.
     *
     * @param stores   The stores, the one that takes rounding first.
     * @param amount   The most to take out.
     * @param simulate Only report what would come out.
     * @return What came out, or would.
     */
    public static long extract(List<? extends Store> stores, long amount, boolean simulate) {
        if (amount <= 0 || stores.isEmpty()) return 0;
        var limits = new long[stores.size()];
        for (var i = 0; i < limits.length; i++) limits[i] = Math.max(0, stores.get(i).extract(amount, true));
        var shares = split(amount, capacities(stores), limits);
        if (simulate) return sum(shares);

        long moved = 0;
        for (var i = 0; i < shares.length; i++) {
            if (shares[i] > 0) moved += stores.get(i).extract(shares[i], false);
        }
        return moved;
    }

    /**
     * Move energy from one store to another, as much as both allow.
     *
     * @param from   The store giving.
     * @param to     The store taking.
     * @param amount The most to move.
     * @return The energy moved.
     */
    public static long move(Store from, Store to, long amount) {
        var available = from.extract(amount, true);
        if (available <= 0) return 0;
        var accepted = to.receive(available, true);
        if (accepted <= 0) return 0;
        var taken = from.extract(accepted, false);
        var put = to.receive(taken, false);
        if (put < taken) from.receive(taken - put, false);
        return put;
    }

    /**
     * Split an amount by capacity: each store gets its share, at most its limit, and what a store cannot take goes to
     * the others in order. The shares add up to the amount or the sum of the limits, whichever is less.
     *
     * @param amount     The amount to split.
     * @param capacities The stores' capacities.
     * @param limits     The most each store takes.
     * @return Each store's share.
     */
    static long[] split(long amount, long[] capacities, long[] limits) {
        var shares = new long[limits.length];
        var total = Math.min(amount, sum(limits));
        if (total <= 0) return shares;

        var capacity = sum(capacities);
        long given = 0;
        if (capacity > 0) {
            for (var i = 0; i < shares.length; i++) {
                var share = (long) Math.floor(total * ((double) Math.max(0, capacities[i]) / capacity));
                shares[i] = Math.min(Math.min(share, limits[i]), total - given);
                given += shares[i];
            }
        }
        for (var i = 0; i < shares.length && given < total; i++) {
            var extra = Math.min(total - given, limits[i] - shares[i]);
            shares[i] += extra;
            given += extra;
        }
        return shares;
    }

    /**
     * Plan the moves that bring every store to the pool's fill ratio. A store gives at most its out limit and takes at
     * most its in limit; stores within a few FE of their share (rounding) are left alone. Earlier stores are served
     * first.
     *
     * @param levels     The energy of each store.
     * @param capacities The capacity of each store.
     * @param inLimits   The most each store takes.
     * @param outLimits  The most each store gives.
     * @return The moves.
     */
    public static List<Move> planEvenOut(long[] levels, long[] capacities, long[] inLimits, long[] outLimits) {
        var moves = new ArrayList<Move>();
        var count = levels.length;
        var capacity = sum(capacities);
        if (count < 2 || capacity <= 0) return moves;

        var level = sum(levels);
        var surplus = new long[count];
        for (var i = 0; i < count; i++) {
            var target = (long) Math.floor(level * ((double) Math.max(0, capacities[i]) / capacity));
            surplus[i] = levels[i] - target;
        }

        // Rounding leaves each store up to a few FE off its share; don't shuffle those back and forth.
        long slack = count;
        var outLeft = outLimits.clone();
        var inLeft = inLimits.clone();
        for (var from = 0; from < count; from++) {
            if (surplus[from] <= slack) continue;
            for (var to = 0; to < count && surplus[from] > 0 && outLeft[from] > 0; to++) {
                if (to == from || surplus[to] >= -slack) continue;
                var amount = Math.min(Math.min(surplus[from], -surplus[to]), Math.min(outLeft[from], inLeft[to]));
                if (amount <= 0) continue;
                moves.add(new Move(from, to, amount));
                surplus[from] -= amount;
                surplus[to] += amount;
                outLeft[from] -= amount;
                inLeft[to] -= amount;
            }
        }
        return moves;
    }

    /**
     * Find the rate of an item by what it takes in (or gives out) when offered everything: an item that takes less than
     * it has room for (or gives less than it holds) shows its rate; one that takes as much as it has room for shows
     * none, and is treated as {@code fallback} (the turtle's maximum rate). A rate seen before stays while the item
     * cannot show another.
     *
     * @param offered  What the item took (or gave) of {@link Integer#MAX_VALUE}, simulated.
     * @param room     Its room (or energy) at the time.
     * @param previous The rate found before.
     * @param fallback The rate of an item that shows none.
     * @return The item's rate.
     */
    public static long rate(long offered, long room, long previous, long fallback) {
        if (offered < room) return offered;
        return previous < room ? fallback : previous;
    }

    /**
     * A battery that counts with a fallback rate while it shows none ({@link #rate}): when it takes (or gives) all that
     * space allows, it takes (or gives) at most the fallback.
     *
     * @param store   The battery.
     * @param inRate  The most it takes in one call while it shows no rate.
     * @param outRate The most it gives in one call while it shows no rate.
     * @return The capped store.
     */
    public static Store capped(Store store, long inRate, long outRate) {
        return new Store() {
            @Override
            public long stored() {
                return store.stored();
            }

            @Override
            public long capacity() {
                return store.capacity();
            }

            @Override
            public long receive(long amount, boolean simulate) {
                var offered = store.receive(amount, true);
                if (offered >= Math.min(amount, store.capacity() - store.stored())) offered = Math.min(offered, inRate);
                return simulate || offered <= 0 ? Math.max(0, offered) : store.receive(offered, false);
            }

            @Override
            public long extract(long amount, boolean simulate) {
                var offered = store.extract(amount, true);
                if (offered >= Math.min(amount, store.stored())) offered = Math.min(offered, outRate);
                return simulate || offered <= 0 ? Math.max(0, offered) : store.extract(offered, false);
            }
        };
    }

    /**
     * A store over an {@link EnergyHandle}: a battery.
     *
     * @param handle The battery's energy.
     * @return The store.
     */
    public static Store of(EnergyHandle handle) {
        return new Store() {
            @Override
            public long stored() {
                return handle.getEnergyStored();
            }

            @Override
            public long capacity() {
                return handle.getMaxEnergyStored();
            }

            @Override
            public long receive(long amount, boolean simulate) {
                return handle.receiveEnergy(clamp(amount), simulate);
            }

            @Override
            public long extract(long amount, boolean simulate) {
                return handle.extractEnergy(clamp(amount), simulate);
            }
        };
    }

    /**
     * Several batteries as one {@link EnergyHandle}: what a charger charges from.
     *
     * @param handles The batteries.
     * @return The handle.
     */
    public static EnergyHandle handle(List<EnergyHandle> handles) {
        var stores = handles.stream().map(EnergyPool::of).toList();
        return new EnergyHandle() {
            @Override
            public int receiveEnergy(int amount, boolean simulate) {
                return clamp(EnergyPool.receive(stores, amount, simulate));
            }

            @Override
            public int extractEnergy(int amount, boolean simulate) {
                return clamp(EnergyPool.extract(stores, amount, simulate));
            }

            @Override
            public long getEnergyStored() {
                return stored(stores);
            }

            @Override
            public long getMaxEnergyStored() {
                return capacity(stores);
            }

            @Override
            public boolean canReceive() {
                return handles.stream().anyMatch(EnergyHandle::canReceive);
            }

            @Override
            public boolean canExtract() {
                return handles.stream().anyMatch(EnergyHandle::canExtract);
            }
        };
    }

    public static int clamp(long value) {
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }

    public static long saturatedAdd(long a, long b) {
        var sum = a + b;
        return ((a ^ sum) & (b ^ sum)) < 0 ? Long.MAX_VALUE : sum;
    }

    private static long[] capacities(List<? extends Store> stores) {
        var capacities = new long[stores.size()];
        for (var i = 0; i < capacities.length; i++) capacities[i] = Math.max(0, stores.get(i).capacity());
        return capacities;
    }

    private static long sum(long[] values) {
        long total = 0;
        for (var value : values) total = saturatedAdd(total, Math.max(0, value));
        return total;
    }
}
