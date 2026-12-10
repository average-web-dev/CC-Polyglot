// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * NeoForge's fluid and energy capabilities of a {@link StorageTestBlockEntity}.
 */
final class StorageTestCapabilities {
    private StorageTestCapabilities() {
    }

    static void register(RegisterCapabilitiesEvent event, BlockEntityType<StorageTestBlockEntity> type) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, type, (block, side) -> new Fluid(block));
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, type, (block, side) -> new Energy(block));
    }

    private record Fluid(StorageTestBlockEntity block) implements IFluidHandler {
        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return block.fluid == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(block.fluid, (int) block.fluidAmount);
        }

        @Override
        public int getTankCapacity(int tank) {
            return (int) StorageTestBlockEntity.FLUID_CAPACITY;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return true;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return (int) block.insertFluid(resource.getFluid(), resource.getAmount(), action.simulate());
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return resource.getFluid() == block.fluid ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            var fluid = block.fluid;
            var drained = block.extractFluid(maxDrain, action.simulate());
            return drained <= 0 ? FluidStack.EMPTY : new FluidStack(fluid, (int) drained);
        }
    }

    private record Energy(StorageTestBlockEntity block) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            return (int) block.moveEnergy(toReceive, simulate);
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            return (int) block.moveEnergy(-(long) toExtract, simulate);
        }

        @Override
        public int getEnergyStored() {
            return (int) block.energy;
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) StorageTestBlockEntity.ENERGY_CAPACITY;
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
