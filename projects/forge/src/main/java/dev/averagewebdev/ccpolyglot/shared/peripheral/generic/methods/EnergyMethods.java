// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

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
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Energy methods for Forge's {@link EnergyHandler}.
 */
public final class EnergyMethods extends AbstractEnergyMethods<EnergyHandler> {
    @Override
    @ScriptFunction(mainThread = true)
    public long getEnergy(EnergyHandler energy) {
        return energy.getAmountAsLong();
    }

    @Override
    @ScriptFunction(mainThread = true)
    public long getEnergyCapacity(EnergyHandler energy) {
        return energy.getCapacityAsLong();
    }

    @Override
    @ScriptFunction(mainThread = true)
    public EnergyLimits getEnergyLimits(EnergyHandler energy) {
        int maxInsert, maxExtract;
        try (var transaction = Transaction.openRoot()) {
            maxInsert = energy.insert(Integer.MAX_VALUE, transaction);
        }
        try (var transaction = Transaction.openRoot()) {
            maxExtract = energy.extract(Integer.MAX_VALUE, transaction);
        }
        // TODO(26.1): NeoForge's EnergyHandler has no canReceive / canExtract any more; whether energy may go in and
        //  out at all is no longer known.
        return new EnergyLimits(true, true, maxInsert, maxExtract);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pushEnergy(EnergyHandler from, IComputerAccess computer, String toName, Optional<Integer> limit) throws ScriptException {
        var actualLimit = checkLimit(limit);
        return move(from, find(computer, toName), actualLimit);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullEnergy(EnergyHandler to, IComputerAccess computer, String fromName, Optional<Integer> limit) throws ScriptException {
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
    public static int move(EnergyHandler from, EnergyHandler to, int limit) {
        if (from == to) return 0;

        int available;
        try (var transaction = Transaction.openRoot()) {
            available = from.extract(limit, transaction);
        }
        if (available <= 0) return 0;

        try (var transaction = Transaction.openRoot()) {
            var accepted = to.insert(available, transaction);
            if (accepted <= 0) return 0;
            if (from.extract(accepted, transaction) != accepted) return 0;
            transaction.commit();
            return accepted;
        }
    }

    private static EnergyHandler find(IComputerAccess computer, String name) throws ScriptException {
        var location = computer.getAvailablePeripheral(name);
        if (location == null) throw new ScriptException("Target '" + name + "' does not exist");

        var storage = extractHandler(location);
        if (storage == null) throw new ScriptException("Target '" + name + "' is not an energy storage");
        return storage;
    }

    public static @Nullable EnergyHandler extractHandler(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) return EquippedHandlers.energy(equipment);
        var object = peripheral.getTarget();
        if (object instanceof EnergyHandler storage) return storage;

        var direction = peripheral instanceof GenericPeripheral sided ? sided.side() : null;
        if (object instanceof BlockEntity blockEntity && !blockEntity.isRemoved() && blockEntity.getLevel() instanceof ServerLevel level) {
            return CapabilityUtil.getCapability(level, Capabilities.Energy.BLOCK, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
        }
        return null;
    }
}
