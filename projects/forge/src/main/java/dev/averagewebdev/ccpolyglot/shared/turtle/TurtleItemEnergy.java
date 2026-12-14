// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * The energy of a turtle as an item, with its batteries' (#133), so a charger charges and empties it as the placed
 * turtle ({@link TurtleItem#energyStores}). Changes the stack in place, as NeoForge's item capabilities do.
 *
 * @param stack The turtle item, a stack of one.
 * @param item  Its item.
 */
public record TurtleItemEnergy(ItemStack stack, TurtleItem item) implements IEnergyStorage {
    @Override
    public int receiveEnergy(int toReceive, boolean simulate) {
        return EnergyPool.clamp(EnergyPool.receive(item.energyStores(stack), toReceive, simulate));
    }

    @Override
    public int extractEnergy(int toExtract, boolean simulate) {
        return EnergyPool.clamp(EnergyPool.extract(item.energyStores(stack), toExtract, simulate));
    }

    @Override
    public int getEnergyStored() {
        return EnergyPool.clamp(EnergyPool.stored(item.energyStores(stack)));
    }

    @Override
    public int getMaxEnergyStored() {
        return EnergyPool.clamp(EnergyPool.capacity(item.energyStores(stack)));
    }

    @Override
    public boolean canExtract() {
        return item.getMaxDischargeRate(stack) > 0 || item.energyStores(stack).size() > 1;
    }

    @Override
    public boolean canReceive() {
        return item.getMaxChargeRate(stack) > 0 || item.energyStores(stack).size() > 1;
    }
}
