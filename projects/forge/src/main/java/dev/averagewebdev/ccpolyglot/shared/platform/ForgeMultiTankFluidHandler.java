// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.turtle.items.MultiTankContents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * Our multi-tank as NeoForge's item fluid handler, through its {@link ItemAccess}, over its
 * {@link MultiTankContents}: a tank per fluid and one for a new fluid ({@link MultiTankContents#tankCapacity}). It only
 * takes plain fluids (without data components), and only changes as a single item.
 */
public final class ForgeMultiTankFluidHandler implements ResourceHandler<FluidResource> {
    private final ItemAccess access;
    private final Item validItem;

    public ForgeMultiTankFluidHandler(ItemAccess access) {
        this.access = access;
        this.validItem = access.getResource().getItem();
    }

    private ItemStack stack() {
        var resource = access.getResource();
        return resource.is(validItem) ? resource.toStack() : ItemStack.EMPTY;
    }

    private MultiTankContents contents() {
        var stack = stack();
        return stack.isEmpty() ? MultiTankContents.EMPTY : MultiTankContents.get(stack);
    }

    private boolean canChange() {
        return access.getAmount() == 1 && access.getResource().is(validItem);
    }

    @Override
    public int size() {
        return contents().tankCount();
    }

    @Override
    public FluidResource getResource(int index) {
        var fluids = contents().fluids();
        return index < 0 || index >= fluids.size() ? FluidResource.EMPTY : FluidResource.of(fluids.get(index).fluid());
    }

    @Override
    public long getAmountAsLong(int index) {
        var fluids = contents().fluids();
        return index < 0 || index >= fluids.size() ? 0 : fluids.get(index).amount();
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        if (!resource.isEmpty() && !isValid(index, resource)) return 0;
        return contents().tankCapacity(index);
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        return resource.isComponentsPatchEmpty() && contents().insertable(resource.getFluid(), 1) > 0;
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        // Each fluid has its one tank; a new fluid goes into the tank after them.
        var fluids = contents().fluids();
        if (index < fluids.size() ? fluids.get(index).fluid() != resource.getFluid() : contents().amountOf(resource.getFluid()) > 0) {
            return 0;
        }
        return insert(resource, amount, transaction);
    }

    @Override
    public int insert(FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (!canChange() || !resource.isComponentsPatchEmpty()) return 0;

        var stack = stack();
        var inserted = MultiTankContents.insert(stack, resource.getFluid(), amount, false);
        return inserted > 0 && access.exchange(ItemResource.of(stack), 1, transaction) == 1 ? inserted : 0;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        var fluids = contents().fluids();
        if (index < 0 || index >= fluids.size() || fluids.get(index).fluid() != resource.getFluid()) return 0;
        return extract(resource, amount, transaction);
    }

    @Override
    public int extract(FluidResource resource, int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
        if (!canChange() || !resource.isComponentsPatchEmpty()) return 0;

        var stack = stack();
        var extracted = (int) MultiTankContents.extract(stack, resource.getFluid(), amount, false).amount();
        return extracted > 0 && access.exchange(ItemResource.of(stack), 1, transaction) == 1 ? extracted : 0;
    }
}
