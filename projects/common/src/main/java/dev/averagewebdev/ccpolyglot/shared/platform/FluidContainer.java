// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * A loader-independent view of something that stores fluids: NeoForge's {@code IFluidHandler} or Fabric's
 * {@code Storage<FluidVariant>}. Amounts are in millibuckets on both loaders.
 * <p>
 * Fluids are moved without their data components: a container only takes the plain fluid.
 *
 * @see PlatformHelper#getFluidContainer(PlatformHelper.ItemReference)
 * @see PlatformHelper#getFluidContainer(net.minecraft.server.level.ServerLevel, net.minecraft.core.BlockPos, net.minecraft.core.Direction)
 */
public interface FluidContainer {
    /** Millibuckets in a bucket. */
    int BUCKET = 1000;

    /**
     * A fluid and an amount of it.
     *
     * @param fluid  The fluid, {@link Fluids#EMPTY} for none.
     * @param amount The amount in millibuckets.
     */
    record Amount(Fluid fluid, long amount) {
        public static final Amount EMPTY = new Amount(Fluids.EMPTY, 0);

        public boolean isEmpty() {
            return fluid == Fluids.EMPTY || amount <= 0;
        }
    }

    /**
     * The contents of every tank, empty ones included.
     *
     * @return The tanks.
     */
    List<Amount> tanks();

    /**
     * The capacity of all tanks together, in millibuckets.
     *
     * @return The capacity.
     */
    long capacity();

    /**
     * The capacity of every tank, in the order of {@link #tanks()}, in millibuckets.
     *
     * @return The capacities.
     */
    List<Long> tankCapacities();

    /**
     * Whether this container accepts fluids at all.
     *
     * @return Whether fluids may be inserted.
     */
    default boolean supportsInsertion() {
        return true;
    }

    /**
     * Whether this container gives fluids out at all.
     *
     * @return Whether fluids may be extracted.
     */
    default boolean supportsExtraction() {
        return true;
    }

    /**
     * Insert a fluid.
     *
     * @param fluid    The fluid.
     * @param amount   The most to insert.
     * @param simulate Only report what would be inserted.
     * @return The amount inserted.
     */
    long insert(Fluid fluid, long amount, boolean simulate);

    /**
     * Extract a fluid.
     *
     * @param fluid    The fluid to extract, or {@code null} for whichever the container gives first.
     * @param amount   The most to extract.
     * @param simulate Only report what would be extracted.
     * @return The fluid and amount extracted.
     */
    Amount extract(@Nullable Fluid fluid, long amount, boolean simulate);

    /**
     * Move a fluid between two containers.
     *
     * @param from  The container to move from.
     * @param to    The container to move to.
     * @param limit The most to move.
     * @return The fluid and amount moved, {@link Amount#EMPTY} when nothing moved.
     */
    static Amount move(FluidContainer from, FluidContainer to, long limit) {
        return move(from, to, null, limit);
    }

    /**
     * Move a fluid between two containers.
     *
     * @param from  The container to move from.
     * @param to    The container to move to.
     * @param fluid The fluid to move, or {@code null} for any.
     * @param limit The most to move.
     * @return The fluid and amount moved, {@link Amount#EMPTY} when nothing moved.
     */
    static Amount move(FluidContainer from, FluidContainer to, @Nullable Fluid fluid, long limit) {
        for (var tank : from.tanks()) {
            if (tank.isEmpty() || (fluid != null && tank.fluid() != fluid)) continue;

            var available = from.extract(tank.fluid(), limit, true);
            if (available.isEmpty()) continue;

            var accepted = to.insert(available.fluid(), available.amount(), true);
            if (accepted <= 0) continue;

            var extracted = from.extract(available.fluid(), accepted, false);
            if (extracted.isEmpty()) continue;

            var inserted = to.insert(extracted.fluid(), extracted.amount(), false);
            return new Amount(extracted.fluid(), inserted);
        }

        return Amount.EMPTY;
    }
}
