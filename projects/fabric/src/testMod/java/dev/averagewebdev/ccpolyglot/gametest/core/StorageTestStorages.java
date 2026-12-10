// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import team.reborn.energy.api.EnergyStorage;

/**
 * Fabric's fluid and energy storages of a {@link StorageTestBlockEntity}.
 */
final class StorageTestStorages {
    private static final long DROPLETS_PER_MB = FluidConstants.BUCKET / 1000;

    private StorageTestStorages() {
    }

    static void register(BlockEntityType<StorageTestBlockEntity> type) {
        // One storage per block entity, as the Transfer API asks: a new one on each lookup would make the computer see
        // a different device whenever it looks again, and detach and reattach it.
        FluidStorage.SIDED.registerForBlockEntity((block, side) -> (Tank) block.storages.computeIfAbsent("fluid", k -> new Tank(block)), type);
        EnergyStorage.SIDED.registerForBlockEntity((block, side) -> (Energy) block.storages.computeIfAbsent("energy", k -> new Energy(block)), type);
    }

    private record FluidState(Fluid fluid, long amount) {
    }

    private static final class Tank extends SnapshotParticipant<FluidState> implements SingleSlotStorage<FluidVariant> {
        private final StorageTestBlockEntity block;

        Tank(StorageTestBlockEntity block) {
            this.block = block;
        }

        @Override
        public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            var accepted = block.insertFluid(resource.getFluid(), maxAmount / DROPLETS_PER_MB, true);
            if (accepted <= 0) return 0;
            updateSnapshots(transaction);
            block.insertFluid(resource.getFluid(), accepted, false);
            return accepted * DROPLETS_PER_MB;
        }

        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            if (resource.getFluid() != block.fluid) return 0;
            var extracted = block.extractFluid(maxAmount / DROPLETS_PER_MB, true);
            if (extracted <= 0) return 0;
            updateSnapshots(transaction);
            block.extractFluid(extracted, false);
            return extracted * DROPLETS_PER_MB;
        }

        @Override
        public boolean isResourceBlank() {
            return block.fluid == Fluids.EMPTY;
        }

        @Override
        public FluidVariant getResource() {
            return FluidVariant.of(block.fluid);
        }

        @Override
        public long getAmount() {
            return block.fluidAmount * DROPLETS_PER_MB;
        }

        @Override
        public long getCapacity() {
            return StorageTestBlockEntity.FLUID_CAPACITY * DROPLETS_PER_MB;
        }

        @Override
        protected FluidState createSnapshot() {
            return new FluidState(block.fluid, block.fluidAmount);
        }

        @Override
        protected void readSnapshot(FluidState snapshot) {
            block.fluid = snapshot.fluid();
            block.fluidAmount = snapshot.amount();
        }
    }

    private static final class Energy extends SnapshotParticipant<Long> implements EnergyStorage {
        private final StorageTestBlockEntity block;

        Energy(StorageTestBlockEntity block) {
            this.block = block;
        }

        @Override
        public long insert(long maxAmount, TransactionContext transaction) {
            var accepted = block.moveEnergy(maxAmount, true);
            if (accepted <= 0) return 0;
            updateSnapshots(transaction);
            return block.moveEnergy(accepted, false);
        }

        @Override
        public long extract(long maxAmount, TransactionContext transaction) {
            var extracted = block.moveEnergy(-maxAmount, true);
            if (extracted <= 0) return 0;
            updateSnapshots(transaction);
            return block.moveEnergy(-extracted, false);
        }

        @Override
        public long getAmount() {
            return block.energy;
        }

        @Override
        public long getCapacity() {
            return StorageTestBlockEntity.ENERGY_CAPACITY;
        }

        @Override
        protected Long createSnapshot() {
            return block.energy;
        }

        @Override
        protected void readSnapshot(Long snapshot) {
            block.energy = snapshot;
        }
    }
}
