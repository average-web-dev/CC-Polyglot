// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle;

import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricEnergyStores;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import team.reborn.energy.api.EnergyStorage;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.ToLongFunction;

/**
 * The energy of a turtle as an item, with its batteries' (#133), so a charger charges and empties it as the placed
 * turtle ({@link TurtleItem#energyStores}). Writes the new energy back by exchanging the item in its context.
 *
 * @param context The item's context, holding one turtle.
 * @param item    Its item.
 */
public record TurtleItemEnergy(ContainerItemContext context, TurtleItem item) implements EnergyStorage {
    @Override
    public long insert(long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notNegative(maxAmount);
        return change(transaction, stores -> EnergyPool.receive(stores, maxAmount, false));
    }

    @Override
    public long extract(long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notNegative(maxAmount);
        return change(transaction, stores -> EnergyPool.extract(stores, maxAmount, false));
    }

    private long change(TransactionContext transaction, ToLongFunction<List<EnergyPool.Store>> action) {
        var variant = context.getItemVariant();
        if (!variant.isOf(item) || context.getAmount() != 1) return 0;
        var stack = variant.toStack();

        try (var nested = transaction.openNested()) {
            var stores = new ArrayList<EnergyPool.Store>(3);
            stores.add(item.ownEnergyStore(stack));
            var chargeRate = item.getMaxChargeRate(stack);
            var dischargeRate = item.getMaxDischargeRate(stack);
            var batteries = new EnumMap<TurtleSide, FabricEnergyStores.Battery>(TurtleSide.class);
            for (var side : TurtleSide.values()) {
                var battery = TurtleItem.getBattery(stack, side);
                if (battery.isEmpty()) continue;
                var slot = new FabricEnergyStores.Battery(battery);
                var energy = slot.energy();
                if (energy == null) continue;
                stores.add(EnergyPool.capped(FabricEnergyStores.store(energy, nested), chargeRate, dischargeRate));
                batteries.put(side, slot);
            }

            var moved = action.applyAsLong(stores);
            if (moved <= 0) return 0;
            batteries.forEach((side, slot) -> TurtleItem.setBattery(stack, side, slot.getStack()));
            if (context.exchange(ItemVariant.of(stack), 1, nested) != 1) return 0;
            nested.commit();
            return moved;
        }
    }

    private List<EnergyPool.Store> stores() {
        var variant = context.getItemVariant();
        return variant.isOf(item) && context.getAmount() == 1 ? item.energyStores(variant.toStack()) : List.of();
    }

    @Override
    public long getAmount() {
        return EnergyPool.stored(stores());
    }

    @Override
    public long getCapacity() {
        return EnergyPool.capacity(stores());
    }

    @Override
    public boolean supportsInsertion() {
        return item.getMaxChargeRate(context.getItemVariant().toStack()) > 0 || stores().size() > 1;
    }

    @Override
    public boolean supportsExtraction() {
        return item.getMaxDischargeRate(context.getItemVariant().toStack()) > 0 || stores().size() > 1;
    }
}
