// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.platform;

import dev.averagewebdev.ccpolyglot.test.shared.WithMinecraft;
import dev.averagewebdev.ccpolyglot.test.shared.platform.ItemContainerContract;
import net.fabricmc.fabric.api.transfer.v1.item.InventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;

import static dev.averagewebdev.ccpolyglot.test.shared.ItemStackMatcher.isStack;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@WithMinecraft
@SuppressWarnings("UnstableApiUsage")
public class FabricItemContainerTest implements ItemContainerContract {
    @Override
    public ItemContainer wrap(Container container) {
        return new FabricItemContainer(InventoryStorage.of(container, null));
    }

    @Override
    public ItemContainer wrapSlot(Container container, int slot) {
        return new FabricItemContainer(InventoryStorage.of(container, null).getSlot(slot));
    }

    @Override
    public ItemContainer wrapRotated(Container container, int offset) {
        return FabricItemContainer.rotated(InventoryStorage.of(container, null), offset);
    }

    /** A storage without slots (as a bundle's): its views are treated as slots. */
    private static ItemContainer wrapUnslotted(Container container) {
        List<SingleSlotStorage<ItemVariant>> slots = InventoryStorage.of(container, null).getSlots();
        return new FabricItemContainer(new CombinedStorage<>(slots));
    }

    @Test
    public void testUnslottedReadsViewsAsSlots() {
        var inv = new SimpleContainer(3);
        inv.setItem(2, new ItemStack(Items.DIRT, 7));

        var container = wrapUnslotted(inv);
        assertEquals(3, container.size());
        assertThat(container.getItem(2), isStack(Items.DIRT, 7));
        assertNull(container.singleSlot(0), "No single-slot view without slots");
    }

    @Test
    public void testUnslottedMoves() {
        var source = new SimpleContainer(2);
        source.setItem(1, new ItemStack(Items.DIRT, 10));
        var destination = new SimpleContainer(2);

        assertEquals(10, wrapUnslotted(source).moveTo(1, wrap(destination), 64));
        assertThat(destination.getItem(0), isStack(Items.DIRT, 10));

        assertEquals(4, wrap(destination).moveTo(0, wrapUnslotted(source), 4));
        assertThat(source.getItem(0), isStack(Items.DIRT, 4));
    }
}
