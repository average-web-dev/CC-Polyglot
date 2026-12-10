// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.inventory;

import com.mojang.datafixers.util.Pair;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A slot in the turtle UI which holds the turtle's current upgrade.
 *
 * @see TurtleMenu
 */
public class UpgradeSlot extends Slot {
    public static final ResourceLocation LEFT_UPGRADE = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/turtle_upgrade_left");
    public static final ResourceLocation RIGHT_UPGRADE = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/turtle_upgrade_right");

    private final HolderLookup.Provider registries;
    private final TurtleSide side;

    public UpgradeSlot(Container container, HolderLookup.Provider registries, TurtleSide side, int slot, int xPos, int yPos) {
        super(container, slot, xPos, yPos);
        this.registries = registries;
        this.side = side;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return TurtleUpgrades.instance().get(registries, stack) != null;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Nullable
    @Override
    public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return Pair.of(InventoryMenu.BLOCK_ATLAS, side == TurtleSide.LEFT ? LEFT_UPGRADE : RIGHT_UPGRADE);
    }
}
