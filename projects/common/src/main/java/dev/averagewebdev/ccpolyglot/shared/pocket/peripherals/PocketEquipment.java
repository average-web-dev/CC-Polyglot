// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.peripherals;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.pocket.equipment.PocketEquipmentCarrier;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

/**
 * Any item that holds items, fluids or energy, equipped on the back of a pocket computer: a shulker box, a tank,
 * another mod's battery. Its device is a {@linkplain PocketEquipmentCarrier pocket_equipment} device; the item is kept
 * whole in the pocket computer's upgrade, as on a turtle ({@link TurtleEquipment}).
 */
public final class PocketEquipment implements IPocketUpgrade {
    private final Ingredient ingredient;
    private final Component adjective = Component.translatable(TurtleEquipment.ADJECTIVE);

    public PocketEquipment(Ingredient ingredient) {
        this.ingredient = ingredient;
    }

    @Override
    public Component getAdjective() {
        return adjective;
    }

    @Override
    public Component getAdjective(ItemStack item) {
        return TurtleEquipment.itemAdjective(item, adjective);
    }

    @Override
    public ItemStack getCraftingItem() {
        var items = ingredient.getItems();
        return items.length == 0 ? ItemStack.EMPTY : items[0];
    }

    @Override
    public Ingredient getCraftingIngredient() {
        return ingredient;
    }

    @Override
    public boolean isUpgradeItem(ItemStack stack) {
        return !stack.isEmpty() && (ingredient.test(stack) || TurtleEquipment.holdsAnything(stack));
    }

    /**
     * Whether a pocket computer may equip an item: any item with an item, fluid or energy capability, one taken from a
     * stack, unless it is {@linkplain CCPolyglotTags.Items#POCKET_EQUIPMENT_EXCLUDED excluded} (turtles and pocket
     * computers). A bucket is a tank of 1000 mB.
     *
     * @param stack The item.
     * @return Whether it may be equipped.
     */
    @Override
    public boolean isItemSuitable(ItemStack stack) {
        return !stack.is(CCPolyglotTags.Items.POCKET_EQUIPMENT_EXCLUDED);
    }

    @Override
    public @Nullable IPeripheral createPeripheral(IPocketAccess access) {
        return PocketEquipmentCarrier.device(access);
    }

    /**
     * The item equipped on a pocket computer's item through this upgrade, for the pocket computer's own capabilities
     * (it is an energy item while it carries one).
     *
     * @param pocket The pocket computer's item.
     * @return A copy of the equipped item, or {@code null} if it carries none.
     */
    public static @Nullable ItemStack equippedItem(ItemStack pocket) {
        var upgrade = PocketComputerItem.getUpgradeWithData(pocket);
        return upgrade == null || !(upgrade.upgrade() instanceof PocketEquipment) ? null : upgrade.getUpgradeItem();
    }

    /**
     * Replace the equipped item on a pocket computer's item. The running computer takes it over on its next tick
     * ({@link dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain#updateFromItem(ItemStack)}).
     *
     * @param pocket The pocket computer's item, changed in place.
     * @param item   The new equipped item.
     */
    public static void setEquippedItem(ItemStack pocket, ItemStack item) {
        var upgrade = PocketComputerItem.getUpgradeWithData(pocket);
        if (upgrade == null) return;
        PocketComputerItem.setUpgrade(pocket, UpgradeData.of(upgrade.holder(), item, upgrade.data()));
    }

    @Override
    public UpgradeType<PocketEquipment> getType() {
        return ModRegistry.PocketUpgradeTypes.EQUIPMENT.get();
    }
}
