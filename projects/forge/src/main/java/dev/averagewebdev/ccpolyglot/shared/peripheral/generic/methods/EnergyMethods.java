// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.shared.platform.EquippedHandlers;
import dev.averagewebdev.ccpolyglot.shared.util.CapabilityUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
=======
import dev.averagewebdev.ccpolyglot.api.lua.LuaFunction;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

/**
 * Fluid methods for Forge's {@link EnergyHandler}.
 */
public final class EnergyMethods extends AbstractEnergyMethods<EnergyHandler> {
    @Override
<<<<<<< HEAD
    @ScriptFunction(mainThread = true)
    public int getEnergy(IEnergyStorage energy) {
        return energy.getEnergyStored();
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int getEnergyCapacity(IEnergyStorage energy) {
        return energy.getMaxEnergyStored();
=======
    @LuaFunction(mainThread = true)
    public long getEnergy(EnergyHandler energy) {
        return energy.getAmountAsLong();
    }

    @Override
    @LuaFunction(mainThread = true)
    public long getEnergyCapacity(EnergyHandler energy) {
        return energy.getCapacityAsLong();
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    @Override
    @ScriptFunction(mainThread = true)
    public EnergyLimits getEnergyLimits(IEnergyStorage energy) {
        return new EnergyLimits(
            energy.canReceive(), energy.canExtract(),
            energy.receiveEnergy(Integer.MAX_VALUE, true), energy.extractEnergy(Integer.MAX_VALUE, true)
        );
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pushEnergy(IEnergyStorage from, IComputerAccess computer, String toName, Optional<Integer> limit) throws ScriptException {
        var actualLimit = checkLimit(limit);
        return move(from, find(computer, toName), actualLimit);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullEnergy(IEnergyStorage to, IComputerAccess computer, String fromName, Optional<Integer> limit) throws ScriptException {
        var actualLimit = checkLimit(limit);
        return move(find(computer, fromName), to, actualLimit);
    }

    /**
     * Move energy between two storages, as much as both allow at once.
     *
     * @param from  The storage to move from.
     * @param to    The storage to move to.
     * @param limit The most to move.
     * @return The energy moved.
     */
    public static int move(IEnergyStorage from, IEnergyStorage to, int limit) {
        if (from == to) return 0;
        var available = from.extractEnergy(limit, true);
        if (available <= 0) return 0;
        var accepted = to.receiveEnergy(available, true);
        if (accepted <= 0) return 0;
        var extracted = from.extractEnergy(accepted, false);
        return to.receiveEnergy(extracted, false);
    }

    private static IEnergyStorage find(IComputerAccess computer, String name) throws ScriptException {
        var location = computer.getAvailablePeripheral(name);
        if (location == null) throw new ScriptException("Target '" + name + "' does not exist");

        var storage = extractHandler(location);
        if (storage == null) throw new ScriptException("Target '" + name + "' is not an energy storage");
        return storage;
    }

    public static @Nullable IEnergyStorage extractHandler(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return EquippedHandlers.energy(equipment);
        var object = peripheral.getTarget();
        if (object instanceof IEnergyStorage storage) return storage;

        var direction = peripheral instanceof GenericPeripheral sided ? sided.side() : null;
        if (object instanceof BlockEntity blockEntity && !blockEntity.isRemoved() && blockEntity.getLevel() instanceof ServerLevel level) {
            return CapabilityUtil.getCapability(level, Capabilities.EnergyStorage.BLOCK, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
        }
        return null;
    }
}
