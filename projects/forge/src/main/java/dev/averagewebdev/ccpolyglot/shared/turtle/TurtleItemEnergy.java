// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * The energy of a turtle as an item, so a charger charges and empties it at the placed turtle's rates. Changes the
 * stack in place, as NeoForge's item capabilities do.
 *
 * @param stack The turtle item, a stack of one.
 * @param item  Its item.
 */
public record TurtleItemEnergy(ItemStack stack, TurtleItem item) implements IEnergyStorage {
    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        var stored = getEnergyStored();
        var accepted = Math.min(Math.min(toReceive, item.getMaxChargeRate()), item.getEnergyCapacity() - stored);
        if (accepted <= 0) return 0;
        if (!simulate) TurtleItem.setEnergy(stack, stored + accepted);
        return accepted;
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        var stored = getEnergyStored();
        var extracted = Math.min(Math.min(toExtract, item.getMaxDischargeRate()), stored);
        if (extracted <= 0) return 0;
        if (!simulate) TurtleItem.setEnergy(stack, stored - extracted);
        return extracted;
    }

    @Override
    public int getEnergyStored() {
        return item.getEnergy(stack);
    }

    @Override
    public int getMaxEnergyStored() {
        return item.getEnergyCapacity();
    }

    @Override
    public boolean canExtract() {
        return item.getMaxDischargeRate() > 0;
    }

    @Override
    public boolean canReceive() {
        return item.getMaxChargeRate() > 0;
    }
}
