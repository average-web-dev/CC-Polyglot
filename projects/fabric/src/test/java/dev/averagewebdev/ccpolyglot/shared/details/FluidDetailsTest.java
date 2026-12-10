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

import java.util.HashMap;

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
        var data = new HashMap<String, Object>();
        FluidDetails.fillBasic(data, tank(FluidConstants.BUCKET));
        assertEquals("minecraft:water", data.get("name"));
        assertEquals(1000L, data.get("amount"), "A bucket is 1000 mB, as on NeoForge");
    }

    @Test
    public void testPartialMillibucketRoundsDown() {
        var data = new HashMap<String, Object>();
        FluidDetails.fillBasic(data, tank(FluidConstants.BOTTLE));
        assertEquals(333L, data.get("amount"));
    }
}
