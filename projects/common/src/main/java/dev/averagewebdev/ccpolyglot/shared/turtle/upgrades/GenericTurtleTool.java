// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.upgrades;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.peripheral.IPeripheral;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.impl.upgrades.TurtleToolSpec;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.equipment.TurtleEquipmentCarrier;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Any other tool, equipped on a turtle: an item with the {@code minecraft:tool} component or in {@code c:tools} (another
 * mod's drill, the mace), unless it is {@linkplain CCPolyglotTags.Items#TURTLE_TOOL_EXCLUDED excluded}. It digs, attacks
 * and uses as the built-in tools do, with the damage of a pickaxe, and keeps the whole item, so an energy tool keeps its
 * charge.
 * <p>
 * Tools with an upgrade of their own (every vanilla tier, shears) win over this one, and this one wins over
 * {@link TurtleEquipment}. The crafting ingredient only lists the items shown in recipe viewers.
 */
public final class GenericTurtleTool extends TurtleTool {
    public static final String ADJECTIVE = "upgrade.cc_polyglot.tool.adjective";

    private static final TagKey<Item> TOOLS = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", "tools"));

    public GenericTurtleTool(Ingredient ingredient) {
        super(new TurtleToolSpec(
            Component.translatable(ADJECTIVE), Items.AIR.builtInRegistryHolder(), TurtleToolSpec.DEFAULT_DAMAGE_MULTIPLIER, true, Optional.empty(), Optional.empty()
        ), ingredient);
    }

    /**
     * Whether this upgrade takes an item: it has the {@code minecraft:tool} component or is in {@code c:tools}, and is
     * not {@linkplain CCPolyglotTags.Items#TURTLE_TOOL_EXCLUDED excluded}.
     *
     * @param stack The item.
     * @return Whether it is a tool for this upgrade.
     */
    public static boolean isTool(ItemStack stack) {
        return (stack.has(DataComponents.TOOL) || stack.is(TOOLS)) && !stack.is(CCPolyglotTags.Items.TURTLE_TOOL_EXCLUDED);
    }

    /** The turtle is named after its tool ("Mace Turtle"), or a "Tooled Turtle" for a long name. */
    @Override
    public Component getAdjective(ItemStack item) {
        return TurtleEquipment.itemAdjective(item, getAdjective());
    }

    /**
     * Any item may stay this upgrade's item: whether it is a tool is checked when it is equipped
     * ({@link #isItemSuitable}), as that depends on tags.
     */
    @Override
    public boolean isUpgradeItem(ItemStack stack) {
        return !stack.isEmpty();
    }

    @Override
    public boolean isItemSuitable(ItemStack stack) {
        return isTool(stack) && super.isItemSuitable(stack);
    }

    @Override
    public DataComponentPatch getUpgradeData(ItemStackTemplate stack) {
        return DataComponentPatch.EMPTY;
    }

    @Override
    protected ItemStack getToolStack(ITurtleAccess turtle, TurtleSide side) {
        var upgrade = turtle.getUpgradeWithData(side);
        return upgrade == null ? ItemStack.EMPTY : upgrade.getUpgradeItem();
    }

    @Override
    protected void storeToolStack(ITurtleAccess turtle, TurtleSide side, ItemStack stack) {
        var handle = turtle.getUpgradeHandle(side);
        if (handle != null) handle.setItem(stack.copy());
    }

    /**
     * A tool that also holds items, fluids or energy (an energy drill, a tool with a pouch or a tank) is a
     * {@code turtle_equipment} device as well, with the methods of what it holds (#107); any other tool is none.
     */
    @Override
    public @Nullable IPeripheral createPeripheral(ITurtleAccess turtle, TurtleSide side) {
        return TurtleEquipmentCarrier.holdingDevice(turtle, side);
    }

    @Override
    public UpgradeType<GenericTurtleTool> getType() {
        return ModRegistry.TurtleUpgradeTypes.GENERIC_TOOL.get();
    }
}
