// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.transfer.RangedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.Iterator;
import java.util.Objects;

public final class ForgeItemContainer implements ItemContainer {
    private final ResourceHandler<ItemResource> handler;

    public ForgeItemContainer(ResourceHandler<ItemResource> handler) {
        this.handler = handler;
    }

    @Override
    public int size() {
        return handler.size();
    }

    @Override
    public Iterator<ItemStack> contents() {
        class ContentsIterator implements Iterator<ItemStack> {
            private int slot;
            private final int size;
            private final ResourceHandler<ItemResource> handler;

            ContentsIterator(ResourceHandler<ItemResource> handler) {
                this.handler = handler;
                this.size = handler.size();
            }

            @Override
            public boolean hasNext() {
                return slot < size;
            }

            @Override
            public ItemStack next() {
                return stackIn(handler, this.slot++);
            }
        }

        return new ContentsIterator(handler);
    }

    @Override
    public ItemStack getItem(int slot) {
        return stackIn(handler, slot);
    }

    private static ItemStack stackIn(ResourceHandler<ItemResource> handler, int slot) {
        var resource = handler.getResource(slot);
        return resource.isEmpty() ? ItemStack.EMPTY : resource.toStack(handler.getAmountAsInt(slot));
    }

    @Override
    public int getCapacity(int slot) {
        // The capacity is 0 for an empty (or invalid) resource, so an empty slot asks for dirt, as upstream does.
        var item = handler.getResource(slot);
        return handler.getCapacityAsInt(slot, item.isEmpty() ? ItemResource.of(Items.DIRT) : item);
    }

    @Override
    public ItemContainer singleSlot(int slot) {
        Objects.checkIndex(slot, size());
        return handler instanceof RangedResourceHandler<ItemResource> && size() == 1
            ? this
            : new ForgeItemContainer(RangedResourceHandler.ofSingleIndex(handler, slot));
    }

    @Override
    public int moveTo(ItemContainer destination, int maxAmount) {
        var hasItems = false;
        var destHandler = ((ForgeItemContainer) destination).handler;
        for (int fromSlot = 0, fromSize = handler.size(); fromSlot < fromSize; fromSlot++) {
            var result = move(handler, fromSlot, destHandler, maxAmount);
            if (result >= 0) return result;

            if (result == NO_SPACE) hasItems = true;
        }

        return hasItems ? NO_SPACE : NO_ITEMS;
    }

    @Override
    public int moveTo(int fromSlot, ItemContainer destination, int maxAmount) {
        return move(handler, fromSlot, ((ForgeItemContainer) destination).handler, maxAmount);
    }

    public static int move(ResourceHandler<ItemResource> from, int fromSlot, ResourceHandler<ItemResource> to, int maxAmount) {
        var resource = from.getResource(fromSlot);
        if (resource.isEmpty() || maxAmount <= 0) return NO_ITEMS;

        // Never move more than a stack at once.
        if (resource.getMaxStackSize() < maxAmount) maxAmount = resource.getMaxStackSize();

        try (var transaction = Transaction.openRoot()) {
            // How much could be extracted at all.
            int available;
            try (var simulation = Transaction.open(transaction)) {
                available = from.extract(fromSlot, resource, maxAmount, simulation);
            }
            if (available <= 0) return NO_ITEMS;

            // Insert into the destination's slots in order, then take what went in out of the source.
            var inserted = to.insert(resource, available, transaction);
            if (inserted <= 0) return NO_SPACE;

            // We failed to extract as much as we inserted: roll everything back. This should never happen.
            if (from.extract(fromSlot, resource, inserted, transaction) < inserted) return NO_SPACE;

            transaction.commit();
            return inserted;
        }
    }

    /**
     * A handler whose slots are another's, in another order.
     */
    private static final class RotatedHandler implements ResourceHandler<ItemResource> {
        private final ResourceHandler<ItemResource> handler;
        private final int offset;

        RotatedHandler(ResourceHandler<ItemResource> handler, int offset) {
            this.handler = handler;
            this.offset = offset;
        }

        private int mapSlot(int slot) {
            var size = size();
            Objects.checkIndex(slot, size);

            var actualSlot = slot + offset;
            return actualSlot >= size ? actualSlot - size : actualSlot;
        }

        @Override
        public int size() {
            return handler.size();
        }

        @Override
        public ItemResource getResource(int index) {
            return handler.getResource(mapSlot(index));
        }

        @Override
        public long getAmountAsLong(int index) {
            return handler.getAmountAsLong(mapSlot(index));
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            return handler.getCapacityAsLong(mapSlot(index), resource);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return handler.isValid(mapSlot(index), resource);
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            return handler.insert(mapSlot(index), resource, amount, transaction);
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            return handler.extract(mapSlot(index), resource, amount, transaction);
        }
    }

    /**
     * The handler of an item that holds items, refusing items which may not go into another item (shulker boxes), as
     * NeoForge's handler of a shulker box item did up to 1.21.1 and vanilla does ({@code canFitInsideContainerItems}).
     * The transfer API's {@code ItemAccessItemHandler} takes any item.
     */
    private static final class HeldItemsHandler implements ResourceHandler<ItemResource> {
        private final ResourceHandler<ItemResource> handler;

        HeldItemsHandler(ResourceHandler<ItemResource> handler) {
            this.handler = handler;
        }

        private static boolean fits(ItemResource resource) {
            return resource.getItem().canFitInsideContainerItems();
        }

        @Override
        public int size() {
            return handler.size();
        }

        @Override
        public ItemResource getResource(int index) {
            return handler.getResource(index);
        }

        @Override
        public long getAmountAsLong(int index) {
            return handler.getAmountAsLong(index);
        }

        @Override
        public long getCapacityAsLong(int index, ItemResource resource) {
            return handler.getCapacityAsLong(index, resource);
        }

        @Override
        public boolean isValid(int index, ItemResource resource) {
            return fits(resource) && handler.isValid(index, resource);
        }

        @Override
        public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) {
            return fits(resource) ? handler.insert(index, resource, amount, transaction) : 0;
        }

        @Override
        public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            return handler.extract(index, resource, amount, transaction);
        }
    }

    /**
     * The container of an item that holds items.
     *
     * @param handler The item's handler.
     * @return The container.
     */
    static ItemContainer heldBy(ResourceHandler<ItemResource> handler) {
        return new ForgeItemContainer(new HeldItemsHandler(handler));
    }

    static ItemContainer rotated(ResourceHandler<ItemResource> handler, int offset) {
        return new ForgeItemContainer(new RotatedHandler(handler, offset));
    }
}
