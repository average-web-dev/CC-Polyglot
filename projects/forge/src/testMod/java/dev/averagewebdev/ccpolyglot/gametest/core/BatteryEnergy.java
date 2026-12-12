// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * The energy of a {@code cctest:battery}, {@code cctest:energy_cell} or {@code cctest:energy_drill}, kept in the
 * stack's custom data: one value for the whole stack, as before NeoForge's transfer API. Changes go through the item's
 * {@link ItemAccess}.
 */
final class BatteryEnergy implements EnergyHandler {
    static final int CAPACITY = 10_000;
    private static final String ENERGY = "energy";

    private final ItemAccess access;
    private final Item validItem;

    BatteryEnergy(ItemAccess access) {
        this.access = access;
        this.validItem = access.getResource().getItem();
    }

    private int energy() {
        var resource = access.getResource();
        return resource.is(validItem) ? get(resource.toStack()) : 0;
    }

    @Override
    public long getAmountAsLong() {
        return energy();
    }

    @Override
    public long getCapacityAsLong() {
        return access.getResource().is(validItem) ? CAPACITY : 0;
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        var stored = energy();
        var received = Math.min(amount, CAPACITY - stored);
        return received > 0 && change(stored + received, transaction) ? received : 0;
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        var stored = energy();
        var extracted = Math.min(amount, stored);
        return extracted > 0 && change(stored - extracted, transaction) ? extracted : 0;
    }

    private boolean change(int energy, TransactionContext transaction) {
        var resource = access.getResource();
        if (!resource.is(validItem)) return false;
        var stack = resource.toStack();
        set(stack, energy);
        var count = access.getAmount();
        return count > 0 && access.exchange(ItemResource.of(stack), count, transaction) == count;
    }

    static int get(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr(ENERGY, 0);
    }

    static void set(ItemStack stack, int energy) {
        var tag = new CompoundTag();
        tag.putInt(ENERGY, energy);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
