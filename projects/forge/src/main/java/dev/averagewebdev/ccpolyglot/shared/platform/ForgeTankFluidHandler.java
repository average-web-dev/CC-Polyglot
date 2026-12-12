// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.shared.tank.TankBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Objects;

/**
 * Our tank as NeoForge's fluid handler, over its {@link TankContents}: the placed tank's ({@link Block}), or an
 * item's ({@link Item}). It only takes plain fluids (without data components).
 */
public final class ForgeTankFluidHandler {
    private ForgeTankFluidHandler() {
    }

    static FluidResource resource(TankContents contents) {
        return contents.isEmpty() ? FluidResource.EMPTY : FluidResource.of(contents.fluid());
    }

    static boolean isValid(FluidResource resource) {
        return TankContents.accepts(resource.getFluid()) && resource.isComponentsPatchEmpty();
    }

    /**
     * A placed tank. One per tank ({@link TankBlockEntity#fluidStorage}), as the snapshots are kept per handler; changes
     * within a transaction are only announced once it commits.
     */
    public static final class Block extends SnapshotJournal<TankContents> implements ResourceHandler<FluidResource> {
        private final TankBlockEntity tank;
        private final TankContents.Holder uncommitted;

        public Block(TankBlockEntity tank) {
            this.tank = tank;
            uncommitted = new TankContents.Holder() {
                @Override
                public TankContents getContents() {
                    return tank.getContents();
                }

                @Override
                public void setContents(TankContents contents) {
                    tank.setContentsQuietly(contents);
                }
            };
        }

        @Override
        public int size() {
            return 1;
        }

        @Override
        public FluidResource getResource(int index) {
            Objects.checkIndex(index, 1);
            return resource(tank.getContents());
        }

        @Override
        public long getAmountAsLong(int index) {
            Objects.checkIndex(index, 1);
            return tank.getContents().amount();
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            Objects.checkIndex(index, 1);
            return resource.isEmpty() || ForgeTankFluidHandler.isValid(resource) ? TankContents.CAPACITY : 0;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            Objects.checkIndex(index, 1);
            return ForgeTankFluidHandler.isValid(resource);
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, 1);
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!ForgeTankFluidHandler.isValid(resource)) return 0;

            var inserted = TankContents.insert(tank, resource.getFluid(), amount, true);
            if (inserted <= 0) return 0;

            updateSnapshots(transaction);
            TankContents.insert(uncommitted, resource.getFluid(), inserted, false);
            return inserted;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, 1);
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!resource.isComponentsPatchEmpty()) return 0;

            var extracted = (int) TankContents.extract(tank, resource.getFluid(), amount, true).amount();
            if (extracted <= 0) return 0;

            updateSnapshots(transaction);
            TankContents.extract(uncommitted, resource.getFluid(), extracted, false);
            return extracted;
        }

        @Override
        protected TankContents createSnapshot() {
            return tank.getContents();
        }

        @Override
        protected void revertToSnapshot(TankContents snapshot) {
            tank.setContentsQuietly(snapshot);
        }

        @Override
        protected void onRootCommit(TankContents originalState) {
            tank.contentsChanged();
        }

        @Override
        public String toString() {
            return "ForgeTankFluidHandler.Block[" + tank.getBlockPos() + ", " + tank.getContents() + "]";
        }
    }

    /**
     * A tank item, through its {@link ItemAccess}. It only changes as a single item.
     */
    public static final class Item implements ResourceHandler<FluidResource> {
        private final ItemAccess access;
        private final net.minecraft.world.item.Item validItem;

        public Item(ItemAccess access) {
            this.access = access;
            this.validItem = access.getResource().getItem();
        }

        private ItemStack stack() {
            var resource = access.getResource();
            return resource.is(validItem) ? resource.toStack() : ItemStack.EMPTY;
        }

        private boolean canChange() {
            return access.getAmount() == 1 && access.getResource().is(validItem);
        }

        @Override
        public int size() {
            return 1;
        }

        @Override
        public FluidResource getResource(int index) {
            Objects.checkIndex(index, 1);
            return resource(TankContents.get(stack()));
        }

        @Override
        public long getAmountAsLong(int index) {
            Objects.checkIndex(index, 1);
            return TankContents.get(stack()).amount();
        }

        @Override
        public long getCapacityAsLong(int index, FluidResource resource) {
            Objects.checkIndex(index, 1);
            return resource.isEmpty() || ForgeTankFluidHandler.isValid(resource) ? TankContents.CAPACITY : 0;
        }

        @Override
        public boolean isValid(int index, FluidResource resource) {
            Objects.checkIndex(index, 1);
            return ForgeTankFluidHandler.isValid(resource);
        }

        @Override
        public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, 1);
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!canChange() || !ForgeTankFluidHandler.isValid(resource)) return 0;

            var stack = stack();
            var inserted = TankContents.insert(TankContents.of(stack), resource.getFluid(), amount, false);
            return inserted > 0 && access.exchange(ItemResource.of(stack), 1, transaction) == 1 ? inserted : 0;
        }

        @Override
        public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
            Objects.checkIndex(index, 1);
            TransferPreconditions.checkNonEmptyNonNegative(resource, amount);
            if (!canChange() || !resource.isComponentsPatchEmpty()) return 0;

            var stack = stack();
            var extracted = (int) TankContents.extract(TankContents.of(stack), resource.getFluid(), amount, false).amount();
            return extracted > 0 && access.exchange(ItemResource.of(stack), 1, transaction) == 1 ? extracted : 0;
        }
    }
}
