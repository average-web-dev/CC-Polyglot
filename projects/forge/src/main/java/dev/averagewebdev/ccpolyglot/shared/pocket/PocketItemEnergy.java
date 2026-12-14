// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket;

import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketEnergy;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jspecify.annotations.Nullable;

/**
 * A pocket computer carrying batteries is itself an energy item, with their summed energy (#133): a charger charges
 * and empties them, shared by capacity ({@link PocketEnergy#itemStores}). Changes the pocket computer's stack in place,
 * as NeoForge's item capabilities do.
 *
 * @param pocket The pocket computer's item, a stack of one.
 */
public record PocketItemEnergy(ItemStack pocket) implements IEnergyStorage {
    /**
     * The energy capability of a pocket computer's item.
     *
     * @param pocket The pocket computer's item.
     * @return The capability, or {@code null} if it carries no battery.
     */
    public static @Nullable IEnergyStorage of(ItemStack pocket) {
        return pocket.getCount() == 1 && !PocketEnergy.itemStores(pocket).isEmpty() ? new PocketItemEnergy(pocket) : null;
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        return EnergyPool.clamp(EnergyPool.receive(PocketEnergy.itemStores(pocket), toReceive, simulate));
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        return EnergyPool.clamp(EnergyPool.extract(PocketEnergy.itemStores(pocket), toExtract, simulate));
    }

    @Override
    public int getEnergyStored() {
        return EnergyPool.clamp(EnergyPool.stored(PocketEnergy.itemStores(pocket)));
    }

    @Override
    public int getMaxEnergyStored() {
        return EnergyPool.clamp(EnergyPool.capacity(PocketEnergy.itemStores(pocket)));
    }

    @Override
    public boolean canExtract() {
        return !PocketEnergy.itemStores(pocket).isEmpty();
    }

    @Override
    public boolean canReceive() {
        return !PocketEnergy.itemStores(pocket).isEmpty();
    }
}
