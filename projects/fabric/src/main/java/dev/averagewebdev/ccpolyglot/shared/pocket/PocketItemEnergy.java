// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket;

import dev.averagewebdev.ccpolyglot.shared.pocket.peripherals.PocketEquipment;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StoragePreconditions;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleStackStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

import java.util.function.ToLongBiFunction;

/**
 * A pocket computer carrying an energy item is itself one: a charger charges and empties the equipped item. The
 * equipped item changes in a slot of its own, and the pocket computer's item is exchanged in the same transaction.
 *
 * @param context The pocket computer's item.
 */
public record PocketItemEnergy(ContainerItemContext context) implements EnergyStorage {
    /**
     * The energy storage of a pocket computer's item.
     *
     * @param pocket  The pocket computer's item.
     * @param context Where it is.
     * @return The storage, or {@code null} if it carries no energy item.
     */
    public static @Nullable EnergyStorage of(ItemStack pocket, ContainerItemContext context) {
        return context.getAmount() == 1 && inner(pocket) != null ? new PocketItemEnergy(context) : null;
    }

    private static @Nullable EnergyStorage inner(ItemStack pocket) {
        var item = PocketEquipment.equippedItem(pocket);
        return item == null ? null : EnergyStorage.ITEM.find(item, ContainerItemContext.withConstant(item));
    }

    private @Nullable EnergyStorage inner() {
        return context.getAmount() == 1 ? inner(context.getItemVariant().toStack()) : null;
    }

    private long change(TransactionContext transaction, ToLongBiFunction<EnergyStorage, TransactionContext> action) {
        if (context.getAmount() != 1) return 0;
        var pocket = context.getItemVariant().toStack();
        var item = PocketEquipment.equippedItem(pocket);
        if (item == null) return 0;

        var slot = new Slot(item);
        var storage = EnergyStorage.ITEM.find(item, ContainerItemContext.ofSingleSlot(slot));
        if (storage == null) return 0;

        try (var nested = transaction.openNested()) {
            var moved = action.applyAsLong(storage, nested);
            if (moved <= 0) return 0;

            PocketEquipment.setEquippedItem(pocket, slot.getStack());
            if (context.exchange(ItemVariant.of(pocket), 1, nested) != 1) return 0;
            nested.commit();
            return moved;
        }
    }

    @Override
    public long insert(long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notNegative(maxAmount);
        return change(transaction, (storage, nested) -> storage.insert(maxAmount, nested));
    }

    @Override
    public long extract(long maxAmount, TransactionContext transaction) {
        StoragePreconditions.notNegative(maxAmount);
        return change(transaction, (storage, nested) -> storage.extract(maxAmount, nested));
    }

    @Override
    public long getAmount() {
        var storage = inner();
        return storage == null ? 0 : storage.getAmount();
    }

    @Override
    public long getCapacity() {
        var storage = inner();
        return storage == null ? 0 : storage.getCapacity();
    }

    @Override
    public boolean supportsInsertion() {
        var storage = inner();
        return storage != null && storage.supportsInsertion();
    }

    @Override
    public boolean supportsExtraction() {
        var storage = inner();
        return storage != null && storage.supportsExtraction();
    }

    private static final class Slot extends SingleStackStorage {
        private ItemStack stack;

        Slot(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        protected ItemStack getStack() {
            return stack;
        }

        @Override
        protected void setStack(ItemStack stack) {
            this.stack = stack;
        }
    }
}
