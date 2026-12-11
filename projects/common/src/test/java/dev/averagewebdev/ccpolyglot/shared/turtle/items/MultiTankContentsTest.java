// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import com.mojang.serialization.JsonOps;
import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@WithMinecraft
class MultiTankContentsTest {
    @Test
    void fluidsSideBySide() {
        var contents = MultiTankContents.EMPTY
            .with(Fluids.WATER, 1000)
            .with(Fluids.LAVA, 500);
        assertEquals(List.of(TankContents.of(Fluids.WATER, 1000), TankContents.of(Fluids.LAVA, 500)), contents.fluids());
        assertEquals(1500, contents.total());
        assertEquals(500, contents.amountOf(Fluids.LAVA));
    }

    @Test
    void emptiedFluidLeavesItsPlace() {
        var contents = MultiTankContents.EMPTY.with(Fluids.WATER, 1000).with(Fluids.LAVA, 500).with(Fluids.WATER, 0);
        assertEquals(List.of(TankContents.of(Fluids.LAVA, 500)), contents.fluids());
    }

    @Test
    void totalIsShared() {
        var contents = MultiTankContents.EMPTY.with(Fluids.WATER, 7500);
        assertEquals(500, contents.insertable(Fluids.LAVA, 1000), "only the room left");
        assertEquals(500, contents.insertable(Fluids.WATER, 1000));
        assertEquals(0, contents.with(Fluids.LAVA, 500).insertable(Fluids.WATER, 1));
    }

    @Test
    void onlySourceFluids() {
        assertEquals(0, MultiTankContents.EMPTY.insertable(Fluids.FLOWING_WATER, 1000));
        assertEquals(0, MultiTankContents.EMPTY.insertable(Fluids.EMPTY, 1000));
    }

    @Test
    void atMostEightFluids() {
        // Vanilla has only two source fluids: eight places taken by one stand in for eight fluids.
        var full = new ArrayList<TankContents>();
        for (var i = 0; i < MultiTankContents.MAX_FLUIDS; i++) full.add(new TankContents(Fluids.WATER, 1));
        var eight = new MultiTankContents(full);
        assertEquals(0, eight.insertable(Fluids.LAVA, 1), "a ninth fluid has no place");
        assertEquals(1, eight.insertable(Fluids.WATER, 1), "more of a held fluid fits");
    }

    @Test
    void tankCapacitiesAddUpToTheCapacity() {
        assertEquals(1, MultiTankContents.EMPTY.tankCount());
        assertEquals(MultiTankContents.CAPACITY, MultiTankContents.EMPTY.tankCapacity(0));

        var contents = MultiTankContents.EMPTY.with(Fluids.WATER, 1000).with(Fluids.LAVA, 500);
        assertEquals(3, contents.tankCount());
        assertEquals(List.of(1000, 500, 6500), List.of(contents.tankCapacity(0), contents.tankCapacity(1), contents.tankCapacity(2)));

        var full = new ArrayList<TankContents>();
        for (var i = 0; i < MultiTankContents.MAX_FLUIDS; i++) full.add(new TankContents(i % 2 == 0 ? Fluids.WATER : Fluids.LAVA, 100));
        var eight = new MultiTankContents(full);
        assertEquals(MultiTankContents.MAX_FLUIDS, eight.tankCount(), "no tank for a ninth fluid");
        var sum = 0;
        for (var i = 0; i < eight.tankCount(); i++) sum += eight.tankCapacity(i);
        assertEquals(MultiTankContents.CAPACITY, sum);
    }

    @Test
    void ofMergesAndClamps() {
        var contents = MultiTankContents.of(List.of(
            TankContents.of(Fluids.WATER, 1000), TankContents.EMPTY, TankContents.of(Fluids.WATER, 500),
            TankContents.of(Fluids.LAVA, 9000)
        ));
        assertEquals(List.of(TankContents.of(Fluids.WATER, 1500), TankContents.of(Fluids.LAVA, 6500)), contents.fluids());
    }

    @Test
    void codecRoundTrip() {
        var contents = MultiTankContents.EMPTY.with(Fluids.WATER, 1000).with(Fluids.LAVA, 250);
        var json = MultiTankContents.CODEC.encodeStart(JsonOps.INSTANCE, contents).getOrThrow();
        assertEquals(contents, MultiTankContents.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }
}
