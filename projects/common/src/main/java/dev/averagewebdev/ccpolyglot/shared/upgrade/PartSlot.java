// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade;

import com.mojang.datafixers.util.Pair;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.function.IntPredicate;
import java.util.function.Predicate;

/**
 * A module or upgrade slot of a carrier's screen: one item, shown only while its page is up and the carrier has the
 * slot. An upgrade that keeps modules in their slots stays ({@link UpgradeSlotsContainer#mayTake}).
 */
public final class PartSlot extends Slot {
    public static final ResourceLocation MODULE_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/turtle_module_slot");
    public static final ResourceLocation UPGRADE_ICON = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "gui/turtle_upgrade_slot");

    private final IntPredicate shown;
    private final Predicate<ItemStack> fits;
    private final ResourceLocation icon;

    public PartSlot(Container container, int slot, int x, int y, IntPredicate shown, Predicate<ItemStack> fits, ResourceLocation icon) {
        super(container, slot, x, y);
        this.shown = shown;
        this.fits = fits;
        this.icon = icon;
    }

    @Override
    public boolean isActive() {
        return shown.test(getContainerSlot());
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return isActive() && fits.test(stack) && container.canPlaceItem(getContainerSlot(), stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        if (!isActive()) return false;
        return !(container instanceof UpgradeSlotsContainer upgrades) || upgrades.mayTake(getContainerSlot());
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public @Nullable Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return Pair.of(InventoryMenu.BLOCK_ATLAS, icon);
    }
}
