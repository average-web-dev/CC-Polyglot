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
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import dev.averagewebdev.ccpolyglot.shared.turtle.upgrades.TurtleEquipment;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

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
     * An item equipped on a pocket computer's item through this upgrade, and its slot.
     *
     * @param side The slot.
     * @param item A copy of the item.
     */
    public record Equipped(PocketSide side, ItemStack item) {
    }

    /**
     * The first item equipped on a pocket computer's item through this upgrade that matches, top before bottom, for
     * the pocket computer's own capabilities (it is an energy item while it carries one).
     * <p>
     * TODO(#97): temporary second pocket slot.
     *
     * @param pocket  The pocket computer's item.
     * @param matches Which item to take.
     * @return The equipped item, or {@code null} if it carries none that matches.
     */
    public static @Nullable Equipped equipped(ItemStack pocket, Predicate<ItemStack> matches) {
        for (var side : PocketSide.values()) {
            var upgrade = side.get(pocket);
            if (upgrade == null || !(upgrade.upgrade() instanceof PocketEquipment)) continue;
            var item = upgrade.getUpgradeItem();
            if (matches.test(item)) return new Equipped(side, item);
        }
        return null;
    }

    /**
     * Every item equipped on a pocket computer's item through this upgrade that matches, top first.
     * <p>
     * TODO(#97): temporary second pocket slot.
     *
     * @param pocket  The pocket computer's item.
     * @param matches Which items to take.
     * @return The equipped items.
     */
    public static List<Equipped> equippedAll(ItemStack pocket, Predicate<ItemStack> matches) {
        var all = new ArrayList<Equipped>(2);
        for (var side : PocketSide.values()) {
            var upgrade = side.get(pocket);
            if (upgrade == null || !(upgrade.upgrade() instanceof PocketEquipment)) continue;
            var item = upgrade.getUpgradeItem().copy();
            if (matches.test(item)) all.add(new Equipped(side, item));
        }
        return all;
    }

    /**
     * Replace the equipped item on a pocket computer's item. The running computer takes it over on its next tick
     * ({@link dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain#updateFromItem(ItemStack)}).
     *
     * @param pocket The pocket computer's item, changed in place.
     * @param side   The slot of the equipped item.
     * @param item   The new equipped item.
     */
    public static void setEquippedItem(ItemStack pocket, PocketSide side, ItemStack item) {
        var upgrade = side.get(pocket);
        if (upgrade == null) return;
        side.set(pocket, UpgradeData.of(upgrade.holder(), item.copy(), upgrade.data()));
    }

    @Override
    public UpgradeType<PocketEquipment> getType() {
        return ModRegistry.PocketUpgradeTypes.EQUIPMENT.get();
    }
}
