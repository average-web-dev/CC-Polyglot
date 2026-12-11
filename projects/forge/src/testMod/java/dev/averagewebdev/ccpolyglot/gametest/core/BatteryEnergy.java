// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * The energy of a {@code cctest:battery}, {@code cctest:energy_cell} or {@code cctest:energy_drill}, kept in the stack's custom data. Changes the stack in place, as NeoForge's
 * item capabilities do.
 */
record BatteryEnergy(ItemStack stack) implements IEnergyStorage {
    static final int CAPACITY = 10_000;
    private static final String ENERGY = "energy";

    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        var received = Math.min(toReceive, CAPACITY - getEnergyStored());
        if (!simulate && received > 0) setEnergy(getEnergyStored() + received);
        return Math.max(received, 0);
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        var extracted = Math.min(toExtract, getEnergyStored());
        if (!simulate && extracted > 0) setEnergy(getEnergyStored() - extracted);
        return Math.max(extracted, 0);
    }

    @Override
    public int getEnergyStored() {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt(ENERGY);
    }

    @Override
    public int getMaxEnergyStored() {
        return CAPACITY;
    }

    @Override
    public boolean canExtract() {
        return true;
    }

    @Override
    public boolean canReceive() {
        return true;
    }

    void setEnergy(int energy) {
        var tag = new CompoundTag();
        tag.putInt(ENERGY, energy);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
