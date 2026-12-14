// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import com.mojang.datafixers.util.Pair;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.shared.turtle.burner.TurtleBurner;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * The burner's slot in the turtle's screen: fuel and items that hold energy only.
 *
 * @see TurtleMenu
 */
public class BurnerSlot extends Slot {
    public static final ResourceLocation EMPTY_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/turtle_burner");

    public BurnerSlot(Container container, int xPos, int yPos) {
        super(container, 0, xPos, yPos);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        // The client's container is a plain one and cannot ask the turtle's fuel handlers.
        return container instanceof BurnerContainer ? container.canPlaceItem(0, stack) : TurtleBurner.mayHold(stack);
    }

    @Override
    public @Nullable Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY_ICON);
    }
}
