// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jspecify.annotations.Nullable;

/**
 * Exposes a turtle's energy buffer as NeoForge's {@link EnergyHandler} on one face. Both directions are gated
 * by the turtle-relative per-side rates the script configures ({@code turtle.setChargeRate}/{@code setDischargeRate};
 * {@code 0} disables that direction). Charging is passive (a machine pushes in); discharging additionally happens
 * actively each tick (see {@code TurtleBrain.pushEnergy}, since FE machines push rather than pull), but a discharge
 * rate also permits pulling (e.g. another turtle's {@code absorbEnergy}).
 */
public class TurtleEnergyStorage extends SnapshotJournal<Integer> implements EnergyHandler {
    private final TurtleAccessInternal turtle;
    private final @Nullable Direction side;

    public TurtleEnergyStorage(TurtleAccessInternal turtle, @Nullable Direction side) {
        this.turtle = turtle;
        this.side = side;
    }

    /**
     * FE/t this face accepts, capped by the server max.
     * <p>
     * A {@code null} (unsided) query has no turtle-relative side whose charge rate could apply, so it may charge at the
     * server-configured {@code turtleMaxChargeRate}. This is deliberate: it lets mods which query the capability
     * without a side fill the turtle, and charging can never create energy. Discharging an unsided query is
     * never allowed (see {@link #dischargeRate()}). Both platform implementations behave identically.
     */
    private int chargeRate() {
        var requested = side == null ? Integer.MAX_VALUE : turtle.getChargeRate(DirectionUtil.toLocal(turtle.getDirection(), side));
        return Math.min(requested, Config.turtleMaxChargeRate);
    }

    /** FE/t this face emits when pulled. A {@code null} (unsided) query emits none. */
    private int dischargeRate() {
        if (side == null) return 0;
        return Math.min(turtle.getDischargeRate(DirectionUtil.toLocal(turtle.getDirection(), side)), Config.turtleMaxDischargeRate);
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        var accepted = Math.min(Math.min(amount, chargeRate()), turtle.getEnergyCapacity() - turtle.getEnergyLevel());
        if (accepted <= 0) return 0;
        updateSnapshots(transaction);
        turtle.addEnergy(accepted);
        return accepted;
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        var extracted = Math.min(Math.min(amount, dischargeRate()), turtle.getEnergyLevel());
        if (extracted <= 0) return 0;
        updateSnapshots(transaction);
        turtle.consumeEnergy(extracted);
        return extracted;
    }

    @Override
    public long getAmountAsLong() {
        return turtle.getEnergyLevel();
    }

    @Override
    public long getCapacityAsLong() {
        return turtle.getEnergyCapacity();
    }

    // NeoForge's EnergyHandler no longer asks whether a face takes or gives energy at all: a face whose rate is 0
    // simply moves none.

    @Override
    protected Integer createSnapshot() {
        return turtle.getEnergyLevel();
    }

    @Override
    protected void revertToSnapshot(Integer snapshot) {
        turtle.setEnergyLevel(snapshot);
    }
}
