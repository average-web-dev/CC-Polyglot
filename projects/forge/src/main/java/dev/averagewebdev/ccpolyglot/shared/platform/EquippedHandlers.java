// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jspecify.annotations.Nullable;

/**
 * The fluids and energy of an equipped item as NeoForge handlers, for a block's device that names it: its target is
 * the carrier (the turtle), whose own capabilities are not the item's. Every change is written back to the upgrade.
 */
public final class EquippedHandlers {
    private EquippedHandlers() {
    }

    public static @Nullable IFluidHandler fluids(EquipmentPeripheral equipment) {
        var item = reference(equipment);
        if (item == null) return null;
        var handler = item.get().getCapability(Capabilities.FluidHandler.ITEM);
        return handler == null ? null : new WritingFluidHandler(handler, () -> item.set(handler.getContainer()));
    }

    public static @Nullable IEnergyStorage energy(EquipmentPeripheral equipment) {
        var item = reference(equipment);
        if (item == null) return null;
        var storage = item.get().getCapability(Capabilities.EnergyStorage.ITEM);
        return storage == null ? null : new WritingEnergyStorage(storage, () -> item.set(item.get()));
    }

    private static PlatformHelper.@Nullable ItemReference reference(EquipmentPeripheral equipment) {
        try {
            return equipment.item().reference();
        } catch (ScriptException e) {
            return null;
        }
    }

    private record WritingFluidHandler(IFluidHandler handler, Runnable onChange) implements IFluidHandler {
        @Override
        public int getTanks() {
            return handler.getTanks();
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return handler.getFluidInTank(tank);
        }

        @Override
        public int getTankCapacity(int tank) {
            return handler.getTankCapacity(tank);
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return handler.isFluidValid(tank, stack);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            var filled = handler.fill(resource, action);
            if (action.execute() && filled > 0) onChange.run();
            return filled;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return changed(handler.drain(resource, action), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            return changed(handler.drain(maxDrain, action), action);
        }

        private FluidStack changed(FluidStack drained, FluidAction action) {
            if (action.execute() && !drained.isEmpty()) onChange.run();
            return drained;
        }
    }

    private record WritingEnergyStorage(IEnergyStorage storage, Runnable onChange) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            var received = storage.receiveEnergy(toReceive, simulate);
            if (!simulate && received > 0) onChange.run();
            return received;
        }

        @Override
        public int extractEnergy(int toExtract, boolean simulate) {
            var extracted = storage.extractEnergy(toExtract, simulate);
            if (!simulate && extracted > 0) onChange.run();
            return extracted;
        }

        @Override
        public int getEnergyStored() {
            return storage.getEnergyStored();
        }

        @Override
        public int getMaxEnergyStored() {
            return storage.getMaxEnergyStored();
        }

        @Override
        public boolean canExtract() {
            return storage.canExtract();
        }

        @Override
        public boolean canReceive() {
            return storage.canReceive();
        }
    }
}
