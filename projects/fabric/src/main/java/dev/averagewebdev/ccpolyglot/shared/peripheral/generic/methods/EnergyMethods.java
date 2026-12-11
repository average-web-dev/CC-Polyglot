// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.shared.equipment.EquipmentPeripheral;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelperImpl;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.EnergyStorageUtil;

import java.util.Optional;

/**
 * Energy methods for Tech Reborn Energy's {@link EnergyStorage}, which counts in the same units as FE.
 */
public final class EnergyMethods extends AbstractEnergyMethods<EnergyStorage> {
    @Override
    @ScriptFunction(mainThread = true)
    public int getEnergy(EnergyStorage energy) {
        return (int) Math.min(Integer.MAX_VALUE, energy.getAmount());
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int getEnergyCapacity(EnergyStorage energy) {
        return (int) Math.min(Integer.MAX_VALUE, energy.getCapacity());
    }

    @SuppressWarnings("NullAway") // The sideless lookup takes a null direction.
    public static @Nullable EnergyStorage extractStorage(Level level, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, @Nullable Direction direction) {
        var storage = EnergyStorage.SIDED.find(level, pos, state, blockEntity, null);
        if (storage == null && direction != null) storage = EnergyStorage.SIDED.find(level, pos, state, blockEntity, direction);
        return storage;
    }

    @Override
    @ScriptFunction(mainThread = true)
    public EnergyLimits getEnergyLimits(EnergyStorage energy) {
        long maxInsert, maxExtract;
        try (var transaction = Transaction.openOuter()) {
            maxInsert = energy.insert(Long.MAX_VALUE, transaction);
        }
        try (var transaction = Transaction.openOuter()) {
            maxExtract = energy.extract(Long.MAX_VALUE, transaction);
        }
        return new EnergyLimits(energy.supportsInsertion(), energy.supportsExtraction(), maxInsert, maxExtract);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pushEnergy(EnergyStorage from, IComputerAccess computer, String toName, Optional<Integer> limit) throws ScriptException {
        var actualLimit = checkLimit(limit);
        return move(from, find(computer, toName), actualLimit);
    }

    @Override
    @ScriptFunction(mainThread = true)
    public int pullEnergy(EnergyStorage to, IComputerAccess computer, String fromName, Optional<Integer> limit) throws ScriptException {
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
    @SuppressWarnings("NullAway") // EnergyStorageUtil.move takes a null transaction for a new outer one.
    public static int move(EnergyStorage from, EnergyStorage to, long limit) {
        if (from == to) return 0;
        return (int) EnergyStorageUtil.move(from, to, limit, null);
    }

    private static EnergyStorage find(IComputerAccess computer, String name) throws ScriptException {
        var location = computer.getAvailablePeripheral(name);
        if (location == null) throw new ScriptException("Target '" + name + "' does not exist");

        var storage = extractHandler(location);
        if (storage == null) throw new ScriptException("Target '" + name + "' is not an energy storage");
        return storage;
    }

    public static @Nullable EnergyStorage extractHandler(IPeripheral peripheral) {
        if (peripheral instanceof EquipmentPeripheral equipment) {
            var item = PlatformHelperImpl.equippedItem(equipment);
            return item == null ? null : PlatformHelperImpl.itemEnergyStorage(item);
        }
        var object = peripheral.getTarget();
        if (object instanceof EnergyStorage storage) return storage;

        var direction = peripheral instanceof GenericPeripheral sided ? sided.side() : null;
        if (!(object instanceof BlockEntity blockEntity) || blockEntity.isRemoved()) return null;
        var level = blockEntity.getLevel();
        return level == null ? null : extractStorage(level, blockEntity.getBlockPos(), blockEntity.getBlockState(), blockEntity, direction);
    }
}
