// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A {@link FluidContainer} over Fabric's fluid {@link Storage}. Fabric counts droplets (81 to the millibucket); only
 * whole millibuckets are moved.
 *
 * @param storage The fluid storage.
 */
public record FabricFluidContainer(Storage<FluidVariant> storage) implements FluidContainer {
    public static final long DROPLETS_PER_MB = FluidConstants.BUCKET / BUCKET;

    @Override
    public List<Amount> tanks() {
        var tanks = new ArrayList<Amount>();
        for (var view : storage) {
            tanks.add(view.isResourceBlank() ? Amount.EMPTY : new Amount(view.getResource().getFluid(), view.getAmount() / DROPLETS_PER_MB));
        }
        return tanks;
    }

    @Override
    public long capacity() {
        long capacity = 0;
        for (var view : storage) capacity += view.getCapacity() / DROPLETS_PER_MB;
        return capacity;
    }

    @Override
    public List<Long> tankCapacities() {
        var capacities = new ArrayList<Long>();
        for (var view : storage) capacities.add(view.getCapacity() / DROPLETS_PER_MB);
        return capacities;
    }

    @Override
    public boolean supportsInsertion() {
        return storage.supportsInsertion();
    }

    @Override
    public boolean supportsExtraction() {
        return storage.supportsExtraction();
    }

    @Override
    public long insert(Fluid fluid, long amount, boolean simulate) {
        if (amount <= 0 || !storage.supportsInsertion()) return 0;
        var variant = FluidVariant.of(fluid);

        long accepted;
        try (var transaction = Transaction.openOuter()) {
            accepted = storage.insert(variant, amount * DROPLETS_PER_MB, transaction) / DROPLETS_PER_MB;
        }
        if (accepted <= 0 || simulate) return accepted;

        try (var transaction = Transaction.openOuter()) {
            var inserted = storage.insert(variant, accepted * DROPLETS_PER_MB, transaction);
            if (inserted != accepted * DROPLETS_PER_MB) return 0;
            transaction.commit();
            return accepted;
        }
    }

    @Override
    public Amount extract(@Nullable Fluid fluid, long amount, boolean simulate) {
        if (amount <= 0 || !storage.supportsExtraction()) return Amount.EMPTY;

        var variant = fluid == null ? firstFluid() : FluidVariant.of(fluid);
        if (variant == null || variant.isBlank()) return Amount.EMPTY;

        long available;
        try (var transaction = Transaction.openOuter()) {
            available = storage.extract(variant, amount * DROPLETS_PER_MB, transaction) / DROPLETS_PER_MB;
        }
        if (available <= 0) return Amount.EMPTY;
        if (simulate) return new Amount(variant.getFluid(), available);

        try (var transaction = Transaction.openOuter()) {
            var extracted = storage.extract(variant, available * DROPLETS_PER_MB, transaction);
            if (extracted != available * DROPLETS_PER_MB) return Amount.EMPTY;
            transaction.commit();
            return new Amount(variant.getFluid(), available);
        }
    }

    private @Nullable FluidVariant firstFluid() {
        for (var view : storage) {
            if (!view.isResourceBlank() && view.getAmount() > 0) return view.getResource();
        }
        return null;
    }
}
