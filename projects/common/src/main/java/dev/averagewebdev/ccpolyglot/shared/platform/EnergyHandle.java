// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

/**
 * A loader-neutral view of an energy storage: a neighbouring block's, for turtles to push / pull energy, or an
 * equipped item's. Backed by NeoForge's {@code IEnergyStorage} and Tech Reborn Energy's {@code EnergyStorage} on
 * Fabric (the same unit).
 */
public interface EnergyHandle {
    /**
     * Insert energy into the storage.
     *
     * @param amount   The maximum amount to insert.
     * @param simulate If {@code true}, only report what would be inserted without changing anything.
     * @return The amount actually (or that would be) inserted.
     */
    int receiveEnergy(int amount, boolean simulate);

    /**
     * Extract energy from the storage.
     *
     * @param amount   The maximum amount to extract.
     * @param simulate If {@code true}, only report what would be extracted without changing anything.
     * @return The amount actually (or that would be) extracted.
     */
    int extractEnergy(int amount, boolean simulate);

    /**
     * The energy stored.
     *
     * @return The energy stored.
     */
    long getEnergyStored();

    /**
     * How much energy the storage holds at most.
     *
     * @return The capacity.
     */
    long getMaxEnergyStored();

    /**
     * Whether the storage accepts energy at all.
     *
     * @return Whether energy may be inserted.
     */
    boolean canReceive();

    /**
     * Whether the storage gives energy out at all.
     *
     * @return Whether energy may be extracted.
     */
    boolean canExtract();

    /**
     * Move energy from one storage to another, as much as both allow.
     *
     * @param from  The storage to take energy from.
     * @param to    The storage to put energy into.
     * @param limit The most to move.
     * @return The energy moved.
     */
    static int move(EnergyHandle from, EnergyHandle to, int limit) {
        var available = from.extractEnergy(limit, true);
        if (available <= 0) return 0;
        var accepted = to.receiveEnergy(available, true);
        if (accepted <= 0) return 0;
        var extracted = from.extractEnergy(accepted, false);
        return to.receiveEnergy(extracted, false);
    }
}
