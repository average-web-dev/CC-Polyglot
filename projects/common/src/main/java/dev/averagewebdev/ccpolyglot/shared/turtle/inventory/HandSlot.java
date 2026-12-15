// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import com.mojang.datafixers.util.Pair;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.BooleanSupplier;

/**
 * One of the turtle's hands in its screen, at the top of the side tab. It is there only while the turtle has hands,
 * and takes a stack of anything a hand can hold.
 * <p>
 * The client's container is a plain one, so the slot asks {@link TurtleHands#canHold} itself; {@link HandsContainer}
 * refuses the same on the server.
 *
 * @see TurtleMenu
 */
public final class HandSlot extends Slot {
    public static final ResourceLocation LEFT_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/turtle_hand_left");
    public static final ResourceLocation RIGHT_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/turtle_hand_right");

    private final BooleanSupplier shown;

    HandSlot(Container container, int slot, int x, int y, BooleanSupplier shown) {
        super(container, slot, x, y);
        this.shown = shown;
    }

    @Override
    public boolean isActive() {
        return shown.getAsBoolean();
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return isActive() && TurtleHands.canHold(stack) && container.canPlaceItem(getContainerSlot(), stack);
    }

    @Override
    public @Nullable Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return Pair.of(InventoryMenu.BLOCK_ATLAS, getContainerSlot() == HandsContainer.LEFT ? LEFT_ICON : RIGHT_ICON);
    }
}
