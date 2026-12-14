// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket;

import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jspecify.annotations.Nullable;

import java.util.function.ToIntFunction;

/**
 * A pocket computer carrying an energy item is itself one: a charger charges and empties the equipped item. Changes
 * the pocket computer's stack in place, as NeoForge's item capabilities do.
 *
 * @param pocket The pocket computer's item, a stack of one.
 */
public record PocketItemEnergy(ItemStack pocket) implements IEnergyStorage {
    /**
     * The energy capability of a pocket computer's item.
     *
     * @param pocket The pocket computer's item.
     * @return The capability, or {@code null} if it carries no energy item.
     */
    public static @Nullable IEnergyStorage of(ItemStack pocket) {
        return pocket.getCount() == 1 && equipped(pocket) != null ? new PocketItemEnergy(pocket) : null;
    }

    // The first energy item, top before bottom. TODO(#97): temporary second pocket slot.
    private static PocketEquipment.@Nullable Equipped equipped(ItemStack pocket) {
        return PocketEquipment.equipped(pocket, item -> item.getCapability(Capabilities.EnergyStorage.ITEM) != null);
    }

    private int change(boolean simulate, ToIntFunction<IEnergyStorage> action) {
        var equipped = equipped(pocket);
        if (equipped == null) return 0;
        var storage = equipped.item().getCapability(Capabilities.EnergyStorage.ITEM);
        if (storage == null) return 0;

        var moved = action.applyAsInt(storage);
        if (!simulate && moved > 0) PocketEquipment.setEquippedItem(pocket, equipped.side(), equipped.item());
        return moved;
    }

    private @Nullable IEnergyStorage inner() {
        var equipped = equipped(pocket);
        return equipped == null ? null : equipped.item().getCapability(Capabilities.EnergyStorage.ITEM);
    }

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        return change(simulate, storage -> storage.receiveEnergy(toReceive, simulate));
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        return change(simulate, storage -> storage.extractEnergy(toExtract, simulate));
    }

    @Override
    public int getEnergyStored() {
        var storage = inner();
        return storage == null ? 0 : storage.getEnergyStored();
    }

    @Override
    public int getMaxEnergyStored() {
        var storage = inner();
        return storage == null ? 0 : storage.getMaxEnergyStored();
    }

    @Override
    public boolean canExtract() {
        var storage = inner();
        return storage != null && storage.canExtract();
    }

    @Override
    public boolean canReceive() {
        var storage = inner();
        return storage != null && storage.canReceive();
    }
}
