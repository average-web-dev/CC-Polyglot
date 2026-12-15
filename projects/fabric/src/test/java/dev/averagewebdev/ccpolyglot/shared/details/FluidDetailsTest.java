// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantStorage;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;


import static org.junit.jupiter.api.Assertions.assertEquals;

@WithMinecraft
@SuppressWarnings("UnstableApiUsage")
public class FluidDetailsTest {
    private static SingleVariantStorage<FluidVariant> tank(long droplets) {
        var tank = new SingleVariantStorage<FluidVariant>() {
            @Override
            protected FluidVariant getBlankVariant() {
                return FluidVariant.blank();
            }

            @Override
            protected long getCapacity(FluidVariant variant) {
                return 16 * FluidConstants.BUCKET;
            }
        };
        tank.variant = FluidVariant.of(Fluids.WATER);
        tank.amount = droplets;
        return tank;
    }

    @Test
    public void testAmountInMillibuckets() {
        var detail = FluidDetails.basic(tank(FluidConstants.BUCKET));
        assertEquals("minecraft:water", detail.name());
        assertEquals(1000L, detail.amount(), "A bucket is 1000 mB, as on NeoForge");
    }

    @Test
    public void testPartialMillibucketRoundsDown() {
        assertEquals(333L, FluidDetails.basic(tank(FluidConstants.BOTTLE)).amount());
    }
}
