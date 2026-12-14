// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.energy.EnergyPool;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.item.base.SingleStackStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import team.reborn.energy.api.EnergyStorage;

/**
 * Batteries kept inside another item (a turtle's, a pocket computer's), as {@link EnergyPool} stores that change
 * inside a transaction: each battery sits in a slot of its own, read back once the transaction's work is done.
 */
public final class FabricEnergyStores {
    private FabricEnergyStores() {
    }

    /** A battery in a slot of its own. */
    public static final class Battery extends SingleStackStorage {
        private ItemStack stack;
        private final @Nullable EnergyStorage energy;

        public Battery(ItemStack stack) {
            this.stack = stack;
            energy = EnergyStorage.ITEM.find(stack, ContainerItemContext.ofSingleSlot(this));
        }

        @Override
        public ItemStack getStack() {
            return stack;
        }

        @Override
        protected void setStack(ItemStack stack) {
            this.stack = stack;
        }

        public @Nullable EnergyStorage energy() {
            return energy;
        }
    }

    /**
     * A store over an energy storage, each call in a transaction nested in {@code transaction}.
     *
     * @param storage     The storage.
     * @param transaction The transaction the work belongs to.
     * @return The store.
     */
    public static EnergyPool.Store store(EnergyStorage storage, TransactionContext transaction) {
        return new EnergyPool.Store() {
            @Override
            public long stored() {
                return storage.getAmount();
            }

            @Override
            public long capacity() {
                return storage.getCapacity();
            }

            @Override
            public long receive(long amount, boolean simulate) {
                try (var nested = transaction.openNested()) {
                    var inserted = storage.insert(amount, nested);
                    if (!simulate) nested.commit();
                    return inserted;
                }
            }

            @Override
            public long extract(long amount, boolean simulate) {
                try (var nested = transaction.openNested()) {
                    var extracted = storage.extract(amount, nested);
                    if (!simulate) nested.commit();
                    return extracted;
                }
            }
        };
    }
}
