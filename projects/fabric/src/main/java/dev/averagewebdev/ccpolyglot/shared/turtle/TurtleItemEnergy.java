// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;
import team.reborn.energy.api.EnergyStorage;

/**
 * The energy of a turtle as an item, so a charger charges and empties it at the placed turtle's rates. Writes the
 * new energy back by exchanging the item in its context.
 *
 * @param context The item's context, holding one turtle.
 * @param item    Its item.
 */
public record TurtleItemEnergy(ContainerItemContext context, TurtleItem item) implements EnergyStorage {
    @Override
    public long insert(long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notNegative(maxAmount);
        var stored = getAmount();
        var inserted = Math.min(Math.min(maxAmount, item.getMaxChargeRate()), (long) item.getEnergyCapacity() - stored);
        if (inserted <= 0 || !exchange(stored + inserted, transaction)) return 0;
        return inserted;
    }

    @Override
    public long extract(long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notNegative(maxAmount);
        var stored = getAmount();
        var extracted = Math.min(Math.min(maxAmount, item.getMaxDischargeRate()), stored);
        if (extracted <= 0 || !exchange(stored - extracted, transaction)) return 0;
        return extracted;
    }

    @Override
    public long getAmount() {
        var variant = context.getItemVariant();
        return variant.isOf(item) ? item.getEnergy(variant.toStack()) : 0;
    }

    @Override
    public long getCapacity() {
        return item.getEnergyCapacity();
    }

    @Override
    public boolean supportsInsertion() {
        return item.getMaxChargeRate() > 0;
    }

    @Override
    public boolean supportsExtraction() {
        return item.getMaxDischargeRate() > 0;
    }

    private boolean exchange(long energy, TransactionContext transaction) {
        var variant = context.getItemVariant();
        if (!variant.isOf(item) || context.getAmount() != 1) return false;
        ItemStack stack = variant.toStack();
        TurtleItem.setEnergy(stack, (int) energy);
        return context.exchange(ItemVariant.of(stack), 1, transaction) == 1;
    }
}
