// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.tank.TankBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

import static dev.averagewebdev.ccpolyglot.shared.platform.FabricFluidContainer.DROPLETS_PER_MB;

/**
 * A placed tank as Fabric's fluid storage, over its {@link TankContents}. It only takes plain fluids (without data
 * components), in whole millibuckets. One per tank ({@link TankBlockEntity#fluidStorage}), as the snapshots are kept
 * per storage.
 */
public final class FabricTankBlockStorage extends SnapshotParticipant<TankContents> implements SingleSlotStorage<FluidVariant> {
    private final TankBlockEntity tank;
    private final TankContents.Holder uncommitted;

    public FabricTankBlockStorage(TankBlockEntity tank) {
        this.tank = tank;
        // Changes within a transaction are only announced once it commits (onFinalCommit).
        uncommitted = new TankContents.Holder() {
            @Override
            public TankContents getContents() {
                return tank.getContents();
            }

            @Override
            public void setContents(TankContents contents) {
                tank.setContentsQuietly(contents);
            }
        };
    }

    @Override
    public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        if (!resource.getComponentsPatch().isEmpty()) return 0;

        var amount = (int) Math.min(Integer.MAX_VALUE, maxAmount / DROPLETS_PER_MB);
        var inserted = TankContents.insert(tank, resource.getFluid(), amount, true);
        if (inserted <= 0) return 0;

        updateSnapshots(transaction);
        TankContents.insert(uncommitted, resource.getFluid(), inserted, false);
        return inserted * DROPLETS_PER_MB;
    }

    @Override
    public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notBlankNotNegative(resource, maxAmount);
        if (!resource.getComponentsPatch().isEmpty()) return 0;

        var amount = (int) Math.min(Integer.MAX_VALUE, maxAmount / DROPLETS_PER_MB);
        var extracted = TankContents.extract(tank, resource.getFluid(), amount, true).amount();
        if (extracted <= 0) return 0;

        updateSnapshots(transaction);
        TankContents.extract(uncommitted, resource.getFluid(), (int) extracted, false);
        return extracted * DROPLETS_PER_MB;
    }

    @Override
    public boolean isResourceBlank() {
        return tank.getContents().isEmpty();
    }

    @Override
    public FluidVariant getResource() {
        var contents = tank.getContents();
        return contents.isEmpty() ? FluidVariant.blank() : FluidVariant.of(contents.fluid());
    }

    @Override
    public long getAmount() {
        return tank.getContents().amount() * DROPLETS_PER_MB;
    }

    @Override
    public long getCapacity() {
        return TankContents.CAPACITY * DROPLETS_PER_MB;
    }

    @Override
    protected TankContents createSnapshot() {
        return tank.getContents();
    }

    @Override
    protected void readSnapshot(TankContents snapshot) {
        tank.setContentsQuietly(snapshot);
    }

    @Override
    protected void onFinalCommit() {
        tank.contentsChanged();
    }

    @Override
    public String toString() {
        return "FabricTankBlockStorage[" + tank.getBlockPos() + ", " + tank.getContents() + "]";
    }
}
