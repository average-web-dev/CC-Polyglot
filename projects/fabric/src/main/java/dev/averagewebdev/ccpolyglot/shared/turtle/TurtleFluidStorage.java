// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import com.google.common.collect.Iterators;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricFluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelperImpl;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.equipment.TurtleTanks;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * The fluid items equipped on a turtle (its tanks) as a {@link Storage} on one face, or for a player's bucket: the
 * Fabric counterpart of the NeoForge capability. Each tank has its own fill and drain rate per turtle-relative side
 * (in millibuckets, 81 droplets each), which caps every operation; a face without a side may fill up to the server's maximum and never drain. Filling goes
 * to a tank that already holds the fluid first, then left before right.
 * <p>
 * Each tank is the item's own fluid storage over a copy of the item, which is stored in the turtle on the final commit.
 * The tanks are kept for the outermost transaction, so several operations in one transaction see each other.
 */
public final class TurtleFluidStorage implements Storage<FluidVariant> {
    private final TurtleAccessInternal turtle;
    private final @Nullable Direction side;
    private final boolean player;
    private @Nullable List<Part> transactionParts;

    private record Part(TurtleTanks.Tank tank, Storage<FluidVariant> storage) {
    }

    public TurtleFluidStorage(TurtleAccessInternal turtle, @Nullable Direction side, boolean player) {
        this.turtle = turtle;
        this.side = side;
        this.player = player;
    }

    private List<Part> lookup() {
        var tanks = player ? TurtleTanks.forPlayer(turtle) : TurtleTanks.from(turtle, side);
        var parts = new ArrayList<Part>(tanks.size());
        for (var tank : tanks) {
            var storage = PlatformHelperImpl.itemFluidStorage(tank.item());
            if (storage != null) parts.add(new Part(tank, storage));
        }
        return parts;
    }

    private List<Part> parts(TransactionContext transaction) {
        var parts = transactionParts;
        if (parts == null) {
            transactionParts = parts = lookup();
            transaction.addOuterCloseCallback(result -> transactionParts = null);
        }
        return parts;
    }

    private List<Part> parts() {
        var parts = transactionParts;
        return parts == null ? lookup() : parts;
    }

    @Override
    public boolean supportsInsertion() {
        for (var part : parts()) {
            if (part.tank().fillRate() > 0 && part.storage().supportsInsertion()) return true;
        }
        return false;
    }

    @Override
    public boolean supportsExtraction() {
        for (var part : parts()) {
            if (part.tank().drainRate() > 0 && part.storage().supportsExtraction()) return true;
        }
        return false;
    }

    @Override
    public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        if (resource.isBlank() || maxAmount <= 0) return 0;

        var parts = new ArrayList<>(parts(transaction));
        // A tank that already holds the fluid first.
        parts.sort((a, b) -> Boolean.compare(holds(b, resource), holds(a, resource)));

        var inserted = 0L;
        for (var part : parts) {
            if (inserted >= maxAmount) break;
            var rate = droplets(part.tank().fillRate());
            if (rate <= 0) continue;
            inserted += part.storage().insert(resource, Math.min(maxAmount - inserted, rate), transaction);
        }
        return inserted;
    }

    @Override
    public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        if (resource.isBlank() || maxAmount <= 0) return 0;

        var extracted = 0L;
        for (var part : parts(transaction)) {
            if (extracted >= maxAmount) break;
            var rate = droplets(part.tank().drainRate());
            if (rate <= 0) continue;
            extracted += part.storage().extract(resource, Math.min(maxAmount - extracted, rate), transaction);
        }
        return extracted;
    }

    @Override
    public Iterator<StorageView<FluidVariant>> iterator() {
        var parts = parts();
        return Iterators.concat(Iterators.transform(parts.iterator(), part -> part.storage().iterator()));
    }

    /** The rates are in millibuckets, Fabric counts droplets. */
    private static long droplets(int rate) {
        return rate * FabricFluidContainer.DROPLETS_PER_MB;
    }

    private static boolean holds(Part part, FluidVariant resource) {
        for (var view : part.storage()) {
            if (view.getAmount() > 0 && view.getResource().equals(resource)) return true;
        }
        return false;
    }
}
