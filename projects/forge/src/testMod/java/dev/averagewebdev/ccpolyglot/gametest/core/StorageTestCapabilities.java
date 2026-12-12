// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;

/**
 * NeoForge's fluid and energy capabilities of a {@link StorageTestBlockEntity}.
 */
final class StorageTestCapabilities {
    private StorageTestCapabilities() {
    }

    static void register(RegisterCapabilitiesEvent event, BlockEntityType<StorageTestBlockEntity> type) {
        // One handler per block entity, as the snapshots are kept per handler.
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, type, (block, side) -> (Fluid) block.storages.computeIfAbsent("fluid", k -> new Fluid(block)));
        event.registerBlockEntity(Capabilities.Energy.BLOCK, type, (block, side) -> (Energy) block.storages.computeIfAbsent("energy", k -> new Energy(block)));
    }

    private record FluidState(net.minecraft.world.level.material.Fluid fluid, long amount) {
    }

    private static final class Fluid extends SnapshotJournal<FluidState> implements ResourceHandler<FluidResource> {
        private final StorageTestBlockEntity block;

        Fluid(StorageTestBlockEntity block) {
            this.block = block;
        }

        @Override
        public int size() {
            return 1;
        }

        @Override
        public FluidResource getResource(int index) {
            Objects.checkIndex(index, 1);
            return block.fluid == Fluids.EMPTY ? FluidResource.EMPTY : FluidResource.of(block.fluid);
        }

        @Override
        public long getAmountAsLong(int index) {
            Objects.checkIndex(index, 1);
            return block.fluidAmount;
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            Objects.checkIndex(index, 1);
            return StorageTestBlockEntity.FLUID_CAPACITY;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            Objects.checkIndex(index, 1);
            return true;
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, 1);
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            var accepted = block.insertFluid(resource.getFluid(), amount, true);
            if (accepted <= 0) return 0;
            updateSnapshots(transaction);
            return (int) block.insertFluid(resource.getFluid(), accepted, false);
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, 1);
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (resource.getFluid() != block.fluid) return 0;
            var extracted = block.extractFluid(amount, true);
            if (extracted <= 0) return 0;
            updateSnapshots(transaction);
            return (int) block.extractFluid(extracted, false);
        }

        @Override
        protected FluidState createSnapshot() {
            return new FluidState(block.fluid, block.fluidAmount);
        }

        @Override
        protected void revertToSnapshot(FluidState snapshot) {
            block.fluid = snapshot.fluid();
            block.fluidAmount = snapshot.amount();
        }
    }

    private static final class Energy extends SnapshotJournal<Long> implements EnergyHandler {
        private final StorageTestBlockEntity block;

        Energy(StorageTestBlockEntity block) {
            this.block = block;
        }

        @Override
        public long getAmountAsLong() {
            return block.energy;
        }

        @Override
        public long getCapacityAsLong() {
            return StorageTestBlockEntity.ENERGY_CAPACITY;
        }

        @Override
        public int insert(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            var accepted = block.moveEnergy(amount, true);
            if (accepted <= 0) return 0;
            updateSnapshots(transaction);
            return (int) block.moveEnergy(accepted, false);
        }

        @Override
        public int extract(int amount, TransactionContext transaction) {
            TransferPreconditions.checkNonNegative(amount);
            var extracted = block.moveEnergy(-(long) amount, true);
            if (extracted <= 0) return 0;
            updateSnapshots(transaction);
            return (int) block.moveEnergy(-extracted, false);
        }

        @Override
        protected Long createSnapshot() {
            return block.energy;
        }

        @Override
        protected void revertToSnapshot(Long snapshot) {
            block.energy = snapshot;
        }
    }
}
