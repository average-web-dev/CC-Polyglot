// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.peripheral.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralType;

import java.util.Optional;

/**
 * Methods for interacting with blocks which store energy.
 * <p>
 * This works with energy storage blocks, as well as generators and machines which consume energy.
 * <p>
 * > [!NOTE]
 * > Due to limitations with Forge's energy API, it is not possible to measure throughput (i.e. FE used/generated per
 * > tick).
 *
 * @param <T> The type for energy storage.
 * @cc.module energy_storage
 * @cc.since 1.94.0
 */
public abstract class AbstractEnergyMethods<T> implements GenericPeripheral {
    @Override
    public final PeripheralType getType() {
        return PeripheralType.ofAdditional("energy_storage");
    }

    @Override
    public final String id() {
        return CCPolyglotAPI.MOD_ID + ":energy";
    }

    /**
     * Get the energy of this block.
     *
     * @param energy The current energy storage.
     * @return The energy stored in this block, in FE.
     * @cc-r.hide energy
     */
<<<<<<< HEAD
    @ScriptFunction(mainThread = true)
    public abstract int getEnergy(T energy) throws ScriptException;
=======
    @LuaFunction(mainThread = true)
    public abstract long getEnergy(T energy);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

    /**
     * Get the maximum amount of energy this block can store.
     *
     * @param energy The current energy storage.
     * @return The energy capacity of this block.
     * @cc-r.hide energy
     */
<<<<<<< HEAD
    @ScriptFunction(mainThread = true)
    public abstract int getEnergyCapacity(T energy) throws ScriptException;

    /**
     * Get what this storage allows: whether energy may go in and out at all, and how much one transfer would move
     * right now (as far as the free space and the stored energy allow).
     *
     * @param energy The current energy storage.
     * @return The storage's limits.
     * @cc-r.hide energy
     */
    @ScriptFunction(mainThread = true)
    public abstract EnergyLimits getEnergyLimits(T energy) throws ScriptException;

    /**
     * The limits of an energy storage.
     *
     * @param canInsert  Whether energy may be inserted at all.
     * @param canExtract Whether energy may be extracted at all.
     * @param maxInsert  The energy one transfer would insert now.
     * @param maxExtract The energy one transfer would extract now.
     */
    public record EnergyLimits(boolean canInsert, boolean canExtract, long maxInsert, long maxExtract) {
    }

    /**
     * Move energy from this storage to another connected one.
     * <p>
     * Both storages must be devices of this computer: next to it, or on the same wired network. A computer itself
     * holds no energy, so it can only move energy between devices.
     *
     * @param from     The storage to move energy from.
     * @param computer The current computer.
     * @param toName   The id of the device to move energy to (its {@code id}, as {@code peripheral.wrap} takes it).
     * @param limit    The most energy to move. Both storages may move less at once.
     * @return The energy moved, 0 when none could move.
     * @throws ScriptException If the device to move energy to doesn't exist or isn't an energy storage, or the limit
     *                         is not positive.
     * @cc-r.hide from
     */
    @ScriptFunction(mainThread = true)
    public abstract int pushEnergy(T from, IComputerAccess computer, String toName, Optional<Integer> limit) throws ScriptException;

    /**
     * Move energy from another connected storage into this one.
     *
     * @param to       The storage to move energy to.
     * @param computer The current computer.
     * @param fromName The id of the device to move energy from (its {@code id}, as {@code peripheral.wrap} takes it).
     * @param limit    The most energy to move. Both storages may move less at once.
     * @return The energy moved, 0 when none could move.
     * @throws ScriptException If the device to move energy from doesn't exist or isn't an energy storage, or the
     *                         limit is not positive.
     * @cc-r.hide to
     * @see #pushEnergy(Object, IComputerAccess, String, Optional)
     */
    @ScriptFunction(mainThread = true)
    public abstract int pullEnergy(T to, IComputerAccess computer, String fromName, Optional<Integer> limit) throws ScriptException;

    /**
     * Check a transfer's limit.
     *
     * @param limit The limit given, if any.
     * @return The limit to use.
     * @throws ScriptException If the limit is not positive.
     */
    protected static int checkLimit(Optional<Integer> limit) throws ScriptException {
        int actualLimit = limit.orElse(Integer.MAX_VALUE);
        if (actualLimit <= 0) throw new ScriptException("Limit must be > 0");
        return actualLimit;
    }
=======
    @LuaFunction(mainThread = true)
    public abstract long getEnergyCapacity(T energy);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
}
