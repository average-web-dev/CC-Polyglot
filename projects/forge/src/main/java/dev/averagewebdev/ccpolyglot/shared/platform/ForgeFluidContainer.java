// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A {@link FluidContainer} over NeoForge's fluid {@link ResourceHandler}, whose amounts are millibuckets already.
 * Changes to an item's handler are written back by its item access when the transaction commits.
 *
 * @param handler The fluid handler.
 */
record ForgeFluidContainer(ResourceHandler<FluidResource> handler) implements FluidContainer {
    @Override
    public List<Amount> tanks() {
        var size = handler.size();
        var tanks = new ArrayList<Amount>(size);
        for (var i = 0; i < size; i++) {
            var resource = handler.getResource(i);
            var amount = handler.getAmountAsLong(i);
            tanks.add(resource.isEmpty() || amount <= 0 ? Amount.EMPTY : new Amount(resource.getFluid(), amount));
        }
        return tanks;
    }

    @Override
    public long capacity() {
        long capacity = 0;
        for (var i = 0; i < handler.size(); i++) capacity += handler.getCapacityAsLong(i, handler.getResource(i));
        return capacity;
    }

    @Override
    public List<Long> tankCapacities() {
        var size = handler.size();
        var capacities = new ArrayList<Long>(size);
        for (var i = 0; i < size; i++) capacities.add(handler.getCapacityAsLong(i, handler.getResource(i)));
        return capacities;
    }

    @Override
    public long insert(Fluid fluid, long amount, boolean simulate) {
        if (amount <= 0) return 0;
        var resource = FluidResource.of(fluid);
        if (resource.isEmpty()) return 0;
        try (var transaction = Transaction.openRoot()) {
            var inserted = handler.insert(resource, clamp(amount), transaction);
            if (!simulate) transaction.commit();
            return inserted;
        }
    }

    @Override
    public Amount extract(@Nullable Fluid fluid, long amount, boolean simulate) {
        if (amount <= 0) return Amount.EMPTY;
        var resource = fluid == null ? firstFluid() : FluidResource.of(fluid);
        if (resource.isEmpty()) return Amount.EMPTY;
        try (var transaction = Transaction.openRoot()) {
            var extracted = handler.extract(resource, clamp(amount), transaction);
            if (extracted <= 0) return Amount.EMPTY;
            if (!simulate) transaction.commit();
            return new Amount(resource.getFluid(), extracted);
        }
    }

    /**
     * The first fluid the handler holds, as the old {@code drain(int)} took it.
     *
     * @return The fluid, or {@link FluidResource#EMPTY}.
     */
    private FluidResource firstFluid() {
        for (var i = 0; i < handler.size(); i++) {
            var resource = handler.getResource(i);
            if (!resource.isEmpty() && handler.getAmountAsLong(i) > 0) return resource;
        }
        return FluidResource.EMPTY;
    }

    private static int clamp(long amount) {
        return (int) Math.min(amount, Integer.MAX_VALUE);
    }
}
