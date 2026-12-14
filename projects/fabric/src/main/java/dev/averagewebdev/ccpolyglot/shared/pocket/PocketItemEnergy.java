// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket;

import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricEnergyStores;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketEnergy;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.ToLongFunction;

/**
 * A pocket computer carrying batteries is itself an energy item, with their summed energy (#133): a charger charges
 * and empties them, shared by capacity ({@link PocketEnergy#itemStores}). Each battery changes in a slot of its own,
 * and the pocket computer's item is exchanged in the same transaction.
 *
 * @param context The pocket computer's item.
 */
public record PocketItemEnergy(ContainerItemContext context) implements EnergyStorage {
    /**
     * The energy storage of a pocket computer's item.
     *
     * @param pocket  The pocket computer's item.
     * @param context Where it is.
     * @return The storage, or {@code null} if it carries no battery.
     */
    public static @Nullable EnergyStorage of(ItemStack pocket, ContainerItemContext context) {
        return context.getAmount() == 1 && !PocketEnergy.itemStores(pocket).isEmpty() ? new PocketItemEnergy(context) : null;
    }

    private List<EnergyPool.Store> stores() {
        return context.getAmount() == 1 ? PocketEnergy.itemStores(context.getItemVariant().toStack()) : List.of();
    }

    private long change(TransactionContext transaction, ToLongFunction<List<EnergyPool.Store>> action) {
        if (context.getAmount() != 1) return 0;
        var pocket = context.getItemVariant().toStack();

        try (var nested = transaction.openNested()) {
            var stores = new ArrayList<EnergyPool.Store>(2);
            var batteries = new EnumMap<PocketSide, FabricEnergyStores.Battery>(PocketSide.class);
            for (var equipped : PocketEquipment.equippedAll(pocket, PocketEnergy::mayBeBattery)) {
                var slot = new FabricEnergyStores.Battery(equipped.item());
                var energy = slot.energy();
                if (energy == null) continue;
                stores.add(FabricEnergyStores.store(energy, nested));
                batteries.put(equipped.side(), slot);
            }

            var moved = action.applyAsLong(stores);
            if (moved <= 0) return 0;
            batteries.forEach((side, slot) -> PocketEquipment.setEquippedItem(pocket, side, slot.getStack()));
            if (context.exchange(ItemVariant.of(pocket), 1, nested) != 1) return 0;
            nested.commit();
            return moved;
        }
    }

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
        return !stores().isEmpty();
    }

    @Override
    public boolean supportsExtraction() {
        return !stores().isEmpty();
    }
}
