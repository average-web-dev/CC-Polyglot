// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleVariantItemStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;

import static dev.averagewebdev.ccpolyglot.shared.platform.FabricFluidContainer.DROPLETS_PER_MB;

/**
 * Our tank item as Fabric's item fluid storage, over its {@link TankContents} component. It only takes plain fluids
 * (without data components), in whole millibuckets.
 */
public final class FabricTankStorage extends SingleVariantItemStorage<FluidVariant> {
    public FabricTankStorage(ContainerItemContext context) {
        super(context);
    }

    @Override
    protected FluidVariant getBlankResource() {
        return FluidVariant.blank();
    }

    @Override
    protected FluidVariant getResource(ItemVariant currentVariant) {
        var contents = TankContents.get(currentVariant.toStack());
        return contents.isEmpty() ? FluidVariant.blank() : FluidVariant.of(contents.fluid());
    }

    @Override
    protected long getAmount(ItemVariant currentVariant) {
        return TankContents.get(currentVariant.toStack()).amount() * DROPLETS_PER_MB;
    }

    @Override
    protected long getCapacity(FluidVariant variant) {
        return TankContents.CAPACITY * DROPLETS_PER_MB;
    }

    @Override
    protected ItemVariant getUpdatedVariant(ItemVariant currentVariant, FluidVariant newResource, long newAmount) {
        var stack = currentVariant.toStack();
        TankContents.set(stack, TankContents.of(newResource.getFluid(), (int) (newAmount / DROPLETS_PER_MB)));
        return ItemVariant.of(stack);
    }

    @Override
    protected boolean canInsert(FluidVariant resource) {
        return TankContents.accepts(resource.getFluid()) && resource.getComponentsPatch().isEmpty();
    }

    @Override
    public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        return super.insert(resource, maxAmount - maxAmount % DROPLETS_PER_MB, transaction);
    }

    @Override
    public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        return super.extract(resource, maxAmount - maxAmount % DROPLETS_PER_MB, transaction);
    }
}
