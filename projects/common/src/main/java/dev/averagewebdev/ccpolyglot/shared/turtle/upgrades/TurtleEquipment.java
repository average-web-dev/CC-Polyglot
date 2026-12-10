// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.AbstractTurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleUpgradeType;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.turtle.equipment.EquipmentPeripheral;
import net.minecraft.world.item.Item;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Any item that holds items, fluids or energy, equipped on a turtle: a shulker box, a tank, another mod's battery. Its
 * device is an {@link EquipmentPeripheral}. The item is kept whole (with its contents) in the turtle's upgrade.
 * <p>
 * Upgrades that name an item themselves (tools, modems, the compass, …) win over this one. The crafting ingredient
 * only lists the items shown in recipe viewers and the creative tab; any item with a capability qualifies.
 */
public final class TurtleEquipment extends AbstractTurtleUpgrade.StackAware {
    public static final String ADJECTIVE = "upgrade.cc_polyglot.equipment.adjective";

    /** Every shulker box, in the order of their (legacy) upgrade ids. */
    public static final List<Item> SHULKER_BOXES = List.of(
        Items.SHULKER_BOX,
        Items.WHITE_SHULKER_BOX, Items.ORANGE_SHULKER_BOX, Items.MAGENTA_SHULKER_BOX, Items.LIGHT_BLUE_SHULKER_BOX,
        Items.YELLOW_SHULKER_BOX, Items.LIME_SHULKER_BOX, Items.PINK_SHULKER_BOX, Items.GRAY_SHULKER_BOX,
        Items.LIGHT_GRAY_SHULKER_BOX, Items.CYAN_SHULKER_BOX, Items.PURPLE_SHULKER_BOX, Items.BLUE_SHULKER_BOX,
        Items.BROWN_SHULKER_BOX, Items.GREEN_SHULKER_BOX, Items.RED_SHULKER_BOX, Items.BLACK_SHULKER_BOX
    );

    public TurtleEquipment(Ingredient ingredient) {
        super(TurtleUpgradeType.PERIPHERAL, ADJECTIVE, ingredient);
    }

    /**
     * The turtle is named after its item ("Fluid Tank Turtle"), unless the name is empty or longer than this: then it is
     * an "Equipped Turtle".
     */
    static final int MAX_NAME_LENGTH = 24;

    @Override
    public Component getAdjective(ItemStack item) {
        return itemAdjective(item, getAdjective());
    }

    /**
     * The adjective of an upgrade named after its item: the item's name, or {@code fallback} for an empty name or one
     * over {@value MAX_NAME_LENGTH} characters.
     *
     * @param item     The upgrade's item.
     * @param fallback The upgrade's own adjective.
     * @return The adjective.
     */
    static Component itemAdjective(ItemStack item, Component fallback) {
        if (item.isEmpty()) return fallback;
        var name = item.getHoverName();
        var text = name.getString().strip();
        return text.isEmpty() || text.length() > MAX_NAME_LENGTH ? fallback : name;
    }

    /**
     * Whether an item holds items, fluids or energy, so that it can be the item of this upgrade. This does not change
     * while the item is equipped.
     *
     * @param stack The item.
     * @return Whether it has an item, fluid or energy capability.
     */
    @Override
    public boolean isUpgradeItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        // The listed items (our tank, the shulker boxes) count even where no capabilities are registered (datagen).
        if (getCraftingIngredient().test(stack)) return true;
        var reference = new ReadOnlyReference(stack.copyWithCount(1));
        var platform = PlatformHelper.get();
        return platform.getContainer(reference) != null
            || platform.getFluidContainer(reference) != null
            || platform.getEnergyStorage(reference) != null;
    }

    /**
     * Whether a turtle may equip an item: any item with an item, fluid or energy capability, from a stack too (a
     * turtle takes one item of it), unless it is {@linkplain CCPolyglotTags.Items#TURTLE_EQUIPMENT_EXCLUDED excluded}
     * (buckets) or a {@linkplain GenericTurtleTool#isTool tool} (an energy drill is equipped as a tool).
     *
     * @param stack The item.
     * @return Whether it may be equipped.
     */
    @Override
    public boolean isItemSuitable(ItemStack stack) {
        return !stack.is(CCPolyglotTags.Items.TURTLE_EQUIPMENT_EXCLUDED) && !GenericTurtleTool.isTool(stack);
    }

    @Override
    public @Nullable IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        return EquipmentPeripheral.create(turtle, side);
    }

    @Override
    public UpgradeType<TurtleEquipment> getType() {
        return ModRegistry.TurtleUpgradeTypes.EQUIPMENT.get();
    }

    private static final class ReadOnlyReference implements PlatformHelper.ItemReference {
        private final ItemStack stack;

        private ReadOnlyReference(ItemStack stack) {
            this.stack = stack;
        }

        @Override
        public ItemStack get() {
            return stack;
        }

        @Override
        public void set(ItemStack stack) {
        }
    }
}
