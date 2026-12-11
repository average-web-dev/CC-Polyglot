// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.equipment;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods.AbstractEnergyMethods;
import dev.averagewebdev.ccpolyglot.shared.platform.EnergyHandle;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;

import java.util.Optional;

/**
 * The {@code energy_storage} methods of an equipped item ({@link EquippedItem}), on any carrier.
 */
public final class EquipmentEnergyMethods extends AbstractEnergyMethods<EquippedItem> {
    @Override
    @ScriptFunction(mainThread = true)
    public int getEnergy(EquippedItem energy) throws ScriptException {
        return (int) Math.min(Integer.MAX_VALUE, energy.energy().getEnergyStored());
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int getEnergyCapacity(EquippedItem energy) throws ScriptException {
        return (int) Math.min(Integer.MAX_VALUE, energy.energy().getMaxEnergyStored());
    }

    @Override
    @ScriptFunction(mainThread = true)
    public EnergyLimits getEnergyLimits(EquippedItem energy) throws ScriptException {
        var storage = energy.energy();
        return new EnergyLimits(
            storage.canReceive(), storage.canExtract(),
            storage.receiveEnergy(Integer.MAX_VALUE, true), storage.extractEnergy(Integer.MAX_VALUE, true)
        );
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pushEnergy(EquippedItem from, IComputerAccess computer, String toName, Optional<Integer> limit) throws ScriptException {
        var max = checkLimit(limit);
        var energy = from.energy();
        return EnergyHandle.move(energy, find(computer, toName, from, energy), max);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullEnergy(EquippedItem to, IComputerAccess computer, String fromName, Optional<Integer> limit) throws ScriptException {
        var max = checkLimit(limit);
        var energy = to.energy();
        return EnergyHandle.move(find(computer, fromName, to, energy), energy, max);
    }

    /** The other end of a move: the item's own storage if it names the item itself (see {@link EquippedItem#isDevice}). */
    private static EnergyHandle find(IComputerAccess computer, String name, EquippedItem self, EnergyHandle own) throws ScriptException {
        var location = computer.getAvailablePeripheral(name);
        if (location == null) throw new ScriptException("Target '" + name + "' does not exist");
        if (self.isDevice(location)) return own;

        var storage = PlatformHelper.get().getEnergyStorage(location);
        if (storage == null) throw new ScriptException("Target '" + name + "' is not an energy storage");
        return storage;
    }
}
