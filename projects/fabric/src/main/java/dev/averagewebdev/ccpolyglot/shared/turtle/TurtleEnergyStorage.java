// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleAccessInternal;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleEnergy;
import dev.averagewebdev.ccpolyglot.shared.util.DirectionUtil;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;
import net.minecraft.core.Direction;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/**
 * Exposes a turtle's energy buffer as a Tech Reborn {@link EnergyStorage} on one face — the Fabric counterpart
 * of the NeoForge capability. Insertion is gated by the per-side charge rate and extraction by the per-side
 * discharge rate ({@code turtle.setChargeRate}/{@code setDischargeRate}; {@code 0} disables a direction).
 * Discharging also happens actively via {@code TurtleBrain.pushEnergy}, but the discharge rate equally permits
 * being pulled (e.g. another turtle's {@code absorbEnergy}).
 *
 * <p>Extends {@link SnapshotParticipant} so an aborted transaction rolls the turtle's energy back, its batteries'
 * included (their items are written on the turtle's next tick, outside any transaction).
 */
public class TurtleEnergyStorage extends SnapshotParticipant<TurtleEnergy.State> implements EnergyStorage {
    private final TurtleAccessInternal turtle;
    private final @Nullable Direction side;

    public TurtleEnergyStorage(TurtleAccessInternal turtle, @Nullable Direction side) {
        this.turtle = turtle;
        this.side = side;
    }

    /**
     * FE/t this face accepts, capped by the turtle's maximum.
     * <p>
     * A {@code null} (unsided) query has no turtle-relative side whose charge rate could apply, so it may charge at the
     * turtle's {@code getMaxChargeRate()}. This is deliberate: it lets mods which query the capability
     * without a side fill the turtle, and charging can never create energy. Discharging an unsided query is
     * never allowed (see {@link #dischargeRate()}). Both platform implementations behave identically.
     */
    private int chargeRate() {
        var requested = side == null ? Integer.MAX_VALUE : turtle.getChargeRate(DirectionUtil.toLocal(turtle.getDirection(), side));
        return Math.min(requested, turtle.getMaxChargeRate());
    }

    /** FE/t this face emits when pulled. A {@code null} (unsided) query emits none. */
    private int dischargeRate() {
        if (side == null) return 0;
        return Math.min(turtle.getDischargeRate(DirectionUtil.toLocal(turtle.getDirection(), side)), turtle.getMaxDischargeRate());
    }

    @Override
    public long insert(long maxAmount, TransactionContext transaction) {
        var accepted = turtle.receiveEnergy((int) Math.min(maxAmount, chargeRate()), true);
        if (accepted <= 0) return 0;
        updateSnapshots(transaction);
        return turtle.receiveEnergy(accepted, false);
    }

    @Override
    public long extract(long maxAmount, TransactionContext transaction) {
        var extracted = turtle.extractEnergy((int) Math.min(maxAmount, dischargeRate()), true);
        if (extracted <= 0) return 0;
        updateSnapshots(transaction);
        return turtle.extractEnergy(extracted, false);
    }

    @Override
    public long getAmount() {
        return turtle.getEnergyLevel();
    }

    @Override
    public long getCapacity() {
        return turtle.getEnergyCapacity();
    }

    @Override
    public boolean supportsInsertion() {
        return chargeRate() > 0;
    }

    @Override
    public boolean supportsExtraction() {
        return dischargeRate() > 0;
    }

    @Override
    protected TurtleEnergy.State createSnapshot() {
        return turtle.getEnergy().snapshot();
    }

    @Override
    protected void readSnapshot(TurtleEnergy.State snapshot) {
        turtle.getEnergy().restore(snapshot);
    }
}
