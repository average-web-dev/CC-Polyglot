// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.energy;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class EnergyPoolTest {
    /** A store with a capacity and a rate per call. */
    private static final class Fake implements EnergyPool.Store {
        long stored;
        final long capacity;
        final long rate;

        Fake(long stored, long capacity, long rate) {
            this.stored = stored;
            this.capacity = capacity;
            this.rate = rate;
        }

        @Override
        public long stored() {
            return stored;
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public long receive(long amount, boolean simulate) {
            var accepted = Math.min(Math.min(amount, rate), capacity - stored);
            if (!simulate) stored += accepted;
            return accepted;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            var given = Math.min(Math.min(amount, rate), stored);
            if (!simulate) stored -= given;
            return given;
        }
    }

    @Test
    void splitsByCapacityWithRoundingToTheFirst() {
        assertArrayEquals(new long[]{ 34, 66 }, EnergyPool.split(100, new long[]{ 100, 200 }, new long[]{ 1000, 1000 }));
    }

    @Test
    void aStoreAtItsLimitPassesItsShareOn() {
        assertArrayEquals(new long[]{ 90, 10 }, EnergyPool.split(100, new long[]{ 100, 100 }, new long[]{ 1000, 10 }));
        assertArrayEquals(new long[]{ 10, 5 }, EnergyPool.split(100, new long[]{ 100, 100 }, new long[]{ 10, 5 }));
    }

    @Test
    void receiveAndExtractKeepTheFillRatio() {
        var a = new Fake(100, 1000, Long.MAX_VALUE);
        var b = new Fake(300, 3000, Long.MAX_VALUE);
        var stores = List.of(a, b);
        assertEquals(400, EnergyPool.receive(stores, 400, false));
        assertEquals(200, a.stored);
        assertEquals(600, b.stored);
        assertEquals(400, EnergyPool.extract(stores, 400, false));
        assertEquals(100, a.stored);
        assertEquals(300, b.stored);
        assertEquals(400, EnergyPool.stored(stores));
        assertEquals(4000, EnergyPool.capacity(stores));
    }

    @Test
    void simulateChangesNothing() {
        var a = new Fake(0, 1000, 50);
        assertEquals(50, EnergyPool.receive(List.of(a), 400, true));
        assertEquals(0, a.stored);
    }

    @Test
    void evenOutMovesAtTheRates() {
        // The first store is full, the second empty: half of the energy should move, at most 100 a time.
        var moves = EnergyPool.planEvenOut(new long[]{ 1000, 0 }, new long[]{ 1000, 1000 }, new long[]{ 100, 100 }, new long[]{ 100, 100 });
        assertEquals(List.of(new EnergyPool.Move(0, 1, 100)), moves);

        var unlimited = EnergyPool.planEvenOut(new long[]{ 1000, 0 }, new long[]{ 1000, 1000 }, new long[]{ 5000, 5000 }, new long[]{ 5000, 5000 });
        assertEquals(List.of(new EnergyPool.Move(0, 1, 500)), unlimited);
    }

    @Test
    void evenOutLeavesRoundingAlone() {
        assertEquals(List.of(), EnergyPool.planEvenOut(new long[]{ 501, 499 }, new long[]{ 1000, 1000 }, new long[]{ 100, 100 }, new long[]{ 100, 100 }));
    }

    @Test
    void rateIsSeenWhenTheItemTakesLessThanItHasRoomFor() {
        assertEquals(50, EnergyPool.rate(50, 1000, 2000, 2000), "an item that takes 50 of 1000 room has a rate of 50");
        assertEquals(2000, EnergyPool.rate(1000, 1000, 2000, 2000), "one that takes all its room shows none");
        assertEquals(50, EnergyPool.rate(10, 10, 50, 2000), "a rate seen before stays while the room is small");
        assertEquals(2000, EnergyPool.rate(800, 800, 50, 2000), "and goes once the item takes more than it");
    }

    @Test
    void cappedUsesTheFallbackWithoutARate() {
        var unlimited = EnergyPool.capped(new Fake(0, 10_000, Long.MAX_VALUE), 2000, 2000);
        assertEquals(2000, unlimited.receive(5000, false));
        var slow = EnergyPool.capped(new Fake(0, 10_000, 50), 2000, 2000);
        assertEquals(50, slow.receive(5000, false));
    }
}
