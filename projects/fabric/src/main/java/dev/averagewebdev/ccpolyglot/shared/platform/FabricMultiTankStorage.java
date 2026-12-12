// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.MultiTankContents;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;

import static dev.averagewebdev.ccpolyglot.shared.platform.FabricFluidContainer.DROPLETS_PER_MB;

/**
 * Our multi-tank as Fabric's item fluid storage, over its {@link MultiTankContents} component: a view per fluid and one
 * for a new fluid ({@link MultiTankContents#tankCapacity}). It only takes plain fluids (without data components), in whole millibuckets. A change replaces the item in its
 * context.
 */
public final class FabricMultiTankStorage implements Storage<FluidVariant> {
    private final ContainerItemContext context;

    public FabricMultiTankStorage(ContainerItemContext context) {
        this.context = context;
    }

    private MultiTankContents contents() {
        var item = context.getItemVariant();
        return item.isOf(ModRegistry.Items.MULTI_TANK.get()) ? MultiTankContents.get(item.toStack()) : MultiTankContents.EMPTY;
    }

    /** Replace the item with one holding {@code contents}; whether the context took it. */
    private boolean update(MultiTankContents contents, TransactionContext transaction) {
        ItemStack stack = context.getItemVariant().toStack();
        MultiTankContents.set(stack, contents);
        return context.exchange(ItemVariant.of(stack), 1, transaction) == 1;
    }

    @Override
    public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        if (resource.isBlank() || !resource.getComponentsPatch().isEmpty() || context.getAmount() <= 0) return 0;
        if (!context.getItemVariant().isOf(ModRegistry.Items.MULTI_TANK.get())) return 0;

        var contents = contents();
        var fluid = resource.getFluid();
        var inserted = contents.insertable(fluid, (int) Math.min(Integer.MAX_VALUE, maxAmount / DROPLETS_PER_MB));
        if (inserted <= 0) return 0;
        return update(contents.with(fluid, contents.amountOf(fluid) + inserted), transaction) ? inserted * DROPLETS_PER_MB : 0;
    }

    @Override
    public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        if (resource.isBlank() || !resource.getComponentsPatch().isEmpty() || context.getAmount() <= 0) return 0;

        var contents = contents();
        var fluid = resource.getFluid();
        var held = contents.amountOf(fluid);
        var extracted = (int) Math.min(held, maxAmount / DROPLETS_PER_MB);
        if (extracted <= 0) return 0;
        return update(contents.with(fluid, held - extracted), transaction) ? extracted * DROPLETS_PER_MB : 0;
    }

    @Override
    public Iterator<StorageView<FluidVariant>> iterator() {
        var count = contents().tankCount();
        var views = new ArrayList<StorageView<FluidVariant>>(count);
        for (var i = 0; i < count; i++) views.add(new View(i));
        return views.iterator();
    }

    /** The fluid at one place of the multi-tank, as it is when asked. */
    private final class View implements StorageView<FluidVariant> {
        private final int index;

        View(int index) {
            this.index = index;
        }

        private @Nullable Fluid fluid() {
            var fluids = contents().fluids();
            return index < fluids.size() ? fluids.get(index).fluid() : null;
        }

        @Override
        public long extract(FluidVariant resource, long maxAmount, TransactionContext transaction) {
            var fluid = fluid();
            return fluid != null && resource.isOf(fluid) ? FabricMultiTankStorage.this.extract(resource, maxAmount, transaction) : 0;
        }

        @Override
        public boolean isResourceBlank() {
            return fluid() == null;
        }

        @Override
        public FluidVariant getResource() {
            var fluid = fluid();
            return fluid == null ? FluidVariant.blank() : FluidVariant.of(fluid);
        }

        @Override
        public long getAmount() {
            var fluids = contents().fluids();
            return index < fluids.size() ? fluids.get(index).amount() * DROPLETS_PER_MB : 0;
        }

        @Override
        public long getCapacity() {
            return contents().tankCapacity(index) * DROPLETS_PER_MB;
        }
    }
}
