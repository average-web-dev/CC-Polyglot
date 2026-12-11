// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.peripheral.generic.methods;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.peripheral.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.IComputerAccess;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralType;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.shared.details.FluidBasicDetail;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Methods for interacting with tanks and other fluid storage blocks.
 *
 * @param <T> The type for fluid inventories.
 * @cc.module fluid_storage
 * @cc.since 1.94.0
 */
public abstract class AbstractFluidMethods<T> implements GenericPeripheral {
    @Override
    public final PeripheralType getType() {
        return PeripheralType.ofAdditional("fluid_storage");
    }

    @Override
    public final String id() {
        return CCPolyglotAPI.MOD_ID + ":fluid";
    }

    /**
     * Get all "tanks" in this fluid storage.
     * <p>
     * Each tank either contains some amount of fluid or is empty. Tanks with fluids inside will return some basic
     * information about the fluid, including its name and amount.
     * <p>
     * The returned map is keyed by tank (from 0) and only has entries for non-empty tanks.
     *
     * @param fluids The current fluid storage.
     * @return All tanks.
     * @cc-r.hide fluids
     */
    @ScriptFunction(mainThread = true)
    public abstract Map<@Index Integer, Detail<FluidBasicDetail>> tanks(T fluids) throws ScriptException;

    /**
     * Get every tank of this fluid storage, empty ones included, in order (the first entry is tank 0 of
     * {@link #tanks}).
     *
     * @param fluids The current fluid storage.
     * @return All tanks with their fluid, amount and capacity in millibuckets.
     * @cc-r.hide fluids
     */
    @ScriptFunction(mainThread = true)
    public abstract List<TankInfo> getTanks(T fluids) throws ScriptException;

    /**
     * Get the capacity of all tanks together.
     *
     * @param fluids The current fluid storage.
     * @return The capacity in millibuckets.
     * @cc-r.hide fluids
     */
    @ScriptFunction(mainThread = true)
    public abstract long getCapacity(T fluids) throws ScriptException;

    /**
     * Get what this storage allows for a fluid: whether fluids may go in and out at all, and how much of the fluid one
     * transfer would move right now.
     *
     * @param fluids    The current fluid storage.
     * @param fluidName The fluid to ask about. Defaults to the fluid of the first non-empty tank; without one,
     *                  {@code maxInsert} is 0.
     * @return The storage's limits for that fluid.
     * @throws ScriptException If the fluid does not exist.
     * @cc-r.hide fluids
     */
    @ScriptFunction(mainThread = true)
    public abstract FluidLimits getFluidLimits(T fluids, Optional<String> fluidName) throws ScriptException;

    /**
     * A tank of a fluid storage.
     *
     * @param name     The fluid's id, or {@code null} for an empty tank.
     * @param amount   The amount in millibuckets.
     * @param capacity The tank's capacity in millibuckets.
     */
    public record TankInfo(@Nullable String name, long amount, long capacity) {
    }

    /**
     * The limits of a fluid storage for one fluid.
     *
     * @param fluid      The fluid these limits are for, or {@code null} if the storage is empty and none was given.
     * @param canInsert  Whether fluids may be inserted at all.
     * @param canExtract Whether fluids may be extracted at all.
     * @param maxInsert  The amount of the fluid one transfer would insert now, in millibuckets.
     * @param maxExtract The amount of the fluid one transfer would extract now, in millibuckets.
     */
    public record FluidLimits(@Nullable String fluid, boolean canInsert, boolean canExtract, long maxInsert, long maxExtract) {
    }

    /**
     * Move a fluid from one fluid container to another connected one.
     * <p>
     * The other container is any device attached to the computer: next to it, or behind a wired modem.
     *
     * @param from      Container to move fluid from.
     * @param computer  The current computer.
     * @param toName    The id of the container to push to (its {@code id}, as {@code peripheral.wrap} takes it).
     * @param limit     The maximum amount of fluid to move.
     * @param fluidName The fluid to move. If not given, an arbitrary fluid will be chosen.
     * @return The amount of moved fluid.
     * @throws ScriptException If the peripheral to transfer to doesn't exist or isn't a fluid container.
     * @cc-r.hide from
     */
    @ScriptFunction(mainThread = true)
    public abstract int pushFluid(
        T from, IComputerAccess computer, String toName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException;

    /**
     * Move a fluid from a connected fluid container into this one.
     * <p>
     * The other container is any device attached to the computer: next to it, or behind a wired modem.
     *
     * @param to        Container to move fluid to.
     * @param computer  The current computer.
     * @param fromName  The id of the container to pull from (its {@code id}, as {@code peripheral.wrap} takes it).
     * @param limit     The maximum amount of fluid to move.
     * @param fluidName The fluid to move. If not given, an arbitrary fluid will be chosen.
     * @return The amount of moved fluid.
     * @throws ScriptException If the peripheral to transfer to doesn't exist or isn't a fluid container.
     * @cc-r.hide to
     */
    @ScriptFunction(mainThread = true)
    public abstract int pullFluid(
        T to, IComputerAccess computer, String fromName, Optional<Integer> limit, Optional<String> fluidName
    ) throws ScriptException;
}
