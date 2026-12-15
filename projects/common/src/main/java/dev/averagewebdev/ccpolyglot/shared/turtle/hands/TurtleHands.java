// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.hands;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleBrain;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Blocks;

import java.util.List;

/**
 * A turtle's two hands (#97), which the mechanical hand upgrade brings: each holds one stack, as a player's hand does,
 * and the turtle acts on the world with it ({@link HandAction}). The right hand is the main hand.
 */
public final class TurtleHands {
    private static final TagKey<Item> TOOLS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools"));
    private static final TagKey<Item> MINING_TOOLS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "tools/mining_tool"));

    private final TurtleBrain brain;
    private ItemStack left = ItemStack.EMPTY;
    private ItemStack right = ItemStack.EMPTY;

    public TurtleHands(TurtleBrain brain) {
        this.brain = brain;
    }

    /**
     * Whether the turtle has hands: one of its upgrades runs the hands hook.
     *
     * @return Whether it has hands.
     */
    public boolean present() {
        return brain.getUpgradeSlots().hasHook(ModRegistry.UpgradeHooks.HANDS.get());
    }

    /**
     * The item in a hand. Changes to it must be stored with {@link #set}.
     *
     * @param hand The hand.
     * @return Its item, or an empty stack.
     */
    public ItemStack get(TurtleSide hand) {
        return hand == TurtleSide.LEFT ? left : right;
    }

    /**
     * Put an item into a hand, replacing what it held.
     *
     * @param hand  The hand.
     * @param stack The item, or an empty stack.
     */
    public void set(TurtleSide hand, ItemStack stack) {
        if (hand == TurtleSide.LEFT) {
            left = stack;
        } else {
            right = stack;
        }
        brain.handsChanged();
    }

    /** Whether both hands are empty. */
    public boolean isEmpty() {
        return left.isEmpty() && right.isEmpty();
    }

    /**
     * Whether a hand may hold an item at all: not one that needs aiming (a bow, a crossbow, a trident, anything thrown
     * or shot), nor one of {@link CCPolyglotTags.Items#TURTLE_HAND_CANNOT_HOLD}.
     *
     * @param stack The item.
     * @return Whether a hand can hold it.
     */
    public static boolean canHold(ItemStack stack) {
        if (stack.isEmpty()) return true;
        var animation = stack.getUseAnimation();
        return animation != UseAnim.BOW && animation != UseAnim.CROSSBOW && animation != UseAnim.SPEAR
            && !(stack.getItem() instanceof ProjectileWeaponItem) && !(stack.getItem() instanceof ProjectileItem)
            && !stack.is(CCPolyglotTags.Items.TURTLE_HAND_CANNOT_HOLD);
    }

    /**
     * Whether an item is a tool: it has the {@code minecraft:tool} component (pickaxes, swords, shears) or is in
     * {@code c:tools} (a mace, another mod's drill).
     *
     * @param stack The item.
     * @return Whether it is a tool.
     */
    public static boolean isTool(ItemStack stack) {
        return stack.has(DataComponents.TOOL) || stack.is(TOOLS);
    }

    /**
     * Whether a tool digs what a pickaxe digs: it is a pickaxe ({@code minecraft:pickaxes}), a mining tool
     * ({@code c:tools/mining_tool}), or its {@code minecraft:tool} component harvests stone.
     *
     * @param stack The item.
     * @return Whether it is a mining tool.
     */
    public static boolean isMiningTool(ItemStack stack) {
        if (stack.is(ItemTags.PICKAXES) || stack.is(MINING_TOOLS)) return true;
        var tool = stack.get(DataComponents.TOOL);
        return tool != null && tool.isCorrectForDrops(Blocks.STONE.defaultBlockState());
    }

    /**
     * The hands' items, as the turtle item keeps them: left, then right.
     *
     * @return The contents.
     */
    public ItemContainerContents contents() {
        return isEmpty() ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(List.of(left.copy(), right.copy()));
    }

    /**
     * Load the hands' items.
     *
     * @param contents The contents, as {@link #contents()} gives them.
     */
    public void load(ItemContainerContents contents) {
        var items = NonNullList.withSize(2, ItemStack.EMPTY);
        contents.copyInto(items);
        left = items.get(0);
        right = items.get(1);
    }
}
