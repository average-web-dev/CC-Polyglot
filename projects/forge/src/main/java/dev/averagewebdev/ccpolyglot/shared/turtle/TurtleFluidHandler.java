// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelperImpl;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.equipment.TurtleTanks;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The fluid items equipped on a turtle (its tanks) as a fluid {@link ResourceHandler} on one face, or for a player's
 * bucket. Each tank has its own fill and drain rate per turtle-relative side (set through its {@code turtle_equipment}
 * device), which caps every operation; a face without a side may fill up to the server's maximum and never drain.
 * Filling goes to a tank that already holds the fluid first, then left before right.
 * <p>
 * The tanks are looked up again outside transactions, as callers may keep the handler. Within a transaction they are
 * kept, so that its operations see each other's changes; an item's changes are stored in the turtle's upgrade when the
 * transaction commits (through its item access).
 */
public final class TurtleFluidHandler implements ResourceHandler<FluidResource> {
    private final TurtleAccessInternal turtle;
    private final @Nullable Direction side;
    private final boolean player;

    private final PartsJournal journal = new PartsJournal();
    private @Nullable List<Part> cached;

    private record Part(TurtleTanks.Tank tank, ResourceHandler<FluidResource> handler) {
    }

    public TurtleFluidHandler(TurtleAccessInternal turtle, @Nullable Direction side, boolean player) {
        this.turtle = turtle;
        this.side = side;
        this.player = player;
    }

    private List<Part> collect() {
        var tanks = player ? TurtleTanks.forPlayer(turtle) : TurtleTanks.from(turtle, side);
        var parts = new ArrayList<Part>(tanks.size());
        for (var tank : tanks) {
            var access = PlatformHelperImpl.itemAccess(tank.item());
            var handler = access == null ? null : access.getCapability(Capabilities.Fluid.ITEM);
            if (handler != null) parts.add(new Part(tank, handler));
        }
        return parts;
    }

    /** The tanks for reading: those of the open transaction, if one changed them. */
    private List<Part> parts() {
        var parts = cached;
        return parts != null ? parts : collect();
    }

    /** The tanks for a change, kept until the transaction ends. */
    private List<Part> parts(TransactionContext transaction) {
        journal.updateSnapshots(transaction);
        var parts = cached;
        if (parts == null) cached = parts = collect();
        return parts;
    }

    @Override
    public int size() {
        var count = 0;
        for (var part : parts()) count += part.handler().size();
        return count;
    }

    @Override
    public FluidResource getResource(int index) {
        for (var part : parts()) {
            var size = part.handler().size();
            if (index < size) return part.handler().getResource(index);
            index -= size;
        }
        return FluidResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        for (var part : parts()) {
            var size = part.handler().size();
            if (index < size) return part.handler().getAmountAsLong(index);
            index -= size;
        }
        return 0;
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        for (var part : parts()) {
            var size = part.handler().size();
            if (index < size) return part.handler().getCapacityAsLong(index, resource);
            index -= size;
        }
        return 0;
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        for (var part : parts()) {
            var size = part.handler().size();
            if (index < size) return part.tank().fillRate() > 0 && part.handler().isValid(index, resource);
            index -= size;
        }
        return false;
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        for (var part : parts(transaction)) {
            var size = part.handler().size();
            if (index < size) {
                var rate = part.tank().fillRate();
                return rate <= 0 ? 0 : part.handler().insert(index, resource, Math.min(amount, rate), transaction);
            }
            index -= size;
        }
        return 0;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        for (var part : parts(transaction)) {
            var size = part.handler().size();
            if (index < size) {
                var rate = part.tank().drainRate();
                return rate <= 0 ? 0 : part.handler().extract(index, resource, Math.min(amount, rate), transaction);
            }
            index -= size;
        }
        return 0;
    }

    @Override
    public int insert(FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);

        var parts = new ArrayList<>(parts(transaction));
        // A tank that already holds the fluid first.
        parts.sort((a, b) -> Boolean.compare(holds(b, resource), holds(a, resource)));

        var remaining = amount;
        for (var part : parts) {
            if (remaining <= 0) break;
            var rate = part.tank().fillRate();
            if (rate <= 0) continue;

            remaining -= part.handler().insert(resource, Math.min(remaining, rate), transaction);
        }
        return amount - remaining;
    }

    @Override
    public int extract(FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);

        var remaining = amount;
        for (var part : parts(transaction)) {
            if (remaining <= 0) break;
            var rate = part.tank().drainRate();
            if (rate <= 0) continue;

            remaining -= part.handler().extract(resource, Math.min(remaining, rate), transaction);
        }
        return amount - remaining;
    }

    private static boolean holds(Part part, FluidResource fluid) {
        var handler = part.handler();
        for (var i = 0; i < handler.size(); i++) {
            if (handler.getResource(i).equals(fluid) && handler.getAmountAsLong(i) > 0) return true;
        }
        return false;
    }

    /**
     * Keeps the tanks of a transaction: dropped when it ends, so the next one looks them up again.
     */
    private final class PartsJournal extends SnapshotJournal<Optional<List<Part>>> {
        @Override
        protected Optional<List<Part>> createSnapshot() {
            return Optional.ofNullable(cached);
        }

        @Override
        protected void revertToSnapshot(Optional<List<Part>> snapshot) {
            cached = snapshot.orElse(null);
        }

        @Override
        protected void onRootCommit(Optional<List<Part>> originalState) {
            cached = null;
        }
    }
}
