// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Tags provided by CC: Polyglot.
 */
public class CCPolyglotTags {
    public static class Items {
        public static final TagKey<Item> COMPUTER = make("computer");
        public static final TagKey<Item> TURTLE = make("turtle");
        public static final TagKey<Item> WIRED_MODEM = make("wired_modem");
        public static final TagKey<Item> MONITOR = make("monitor");

        /**
         * Floppy disks.
         *
         * @since 1.116.0
         */
        public static final TagKey<Item> DISKS = make("disks");

        /**
         * All pocket computers.
         *
         * @since 1.116.0
         */
        public static final TagKey<Item> POCKET_COMPUTERS = make("pocket_computers");

        /**
         * Items which can be {@linkplain Item#use(Level, Player, InteractionHand) used} when calling
         * {@code turtle.place()}.
         * <p>
         * This does not cover items who handle placing inside {@link Item#useOn(UseOnContext)}, as that is always
         * called.
         */
        public static final TagKey<Item> TURTLE_CAN_PLACE = make("turtle_can_place");

        /**
         * Items which can be dyed.
         * <p>
         * This is similar to {@link ItemTags#DYEABLE}, but allows cleaning the item with a sponge, rather than in a
         * cauldron.
         */
        public static final TagKey<Item> DYEABLE = make("dyeable");

        /**
         * Items which are never turtle equipment, although they have an item, fluid or energy capability (turtles and
         * pocket computers, which hold energy as items).
         */
        public static final TagKey<Item> TURTLE_EQUIPMENT_EXCLUDED = make("turtle_equipment_excluded");

        /**
         * Items which are never pocket computer equipment, although they have an item, fluid or energy capability:
         * turtles and pocket computers.
         */
        public static final TagKey<Item> POCKET_EQUIPMENT_EXCLUDED = make("pocket_equipment_excluded");

        /**
         * Items which a turtle never equips as a tool, although they are one (they have the {@code minecraft:tool}
         * component or are in {@code c:tools}). An excluded item with an item, fluid or energy capability is still
         * turtle equipment.
         */
        public static final TagKey<Item> TURTLE_TOOL_EXCLUDED = make("turtle_tool_excluded");

        /**
         * Items a turtle's mechanical hand refuses to use, as one has to aim them, in addition to bows, crossbows,
         * tridents and anything thrown or shot (ender pearls, fishing rods).
         */
        public static final TagKey<Item> TURTLE_HAND_CANNOT_USE = make("turtle_hand_cannot_use");

        private static TagKey<Item> make(String name) {
            return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name));
        }
    }

    public static class Blocks {
        public static final TagKey<Block> COMPUTER = make("computer");
        public static final TagKey<Block> TURTLE = make("turtle");
        public static final TagKey<Block> WIRED_MODEM = make("wired_modem");
        public static final TagKey<Block> MONITOR = make("monitor");

        /**
         * Blocks which should be ignored by a {@code peripheral_hub} peripheral.
         * <p>
         * This should include blocks which themselves expose a peripheral hub (such as {@linkplain #WIRED_MODEM wired
         * modems}).
         */
        public static final TagKey<Block> PERIPHERAL_HUB_IGNORE = make("peripheral_hub_ignore");

        /**
         * Blocks which can be broken by any turtle tool.
         */
        public static final TagKey<Block> TURTLE_ALWAYS_BREAKABLE = make("turtle_always_breakable");

        /**
         * Blocks which can be broken by the default shovel tool.
         */
        public static final TagKey<Block> TURTLE_SHOVEL_BREAKABLE = make("turtle_shovel_harvestable");

        /**
         * Blocks which can be broken with the default sword tool.
         */
        public static final TagKey<Block> TURTLE_SWORD_BREAKABLE = make("turtle_sword_harvestable");

        /**
         * Blocks which can be broken with the default hoe tool.
         */
        public static final TagKey<Block> TURTLE_HOE_BREAKABLE = make("turtle_hoe_harvestable");

        /**
         * Blocks which can be broken with the default shears tool.
         */
        public static final TagKey<Block> TURTLE_SHEARS_BREAKABLE = make("turtle_shears_harvestable");

        /**
         * Block which can be {@linkplain BlockState#useItemOn(ItemStack, Level, Player, InteractionHand, BlockHitResult) used}
         * when calling {@code turtle.place()}.
         */
        public static final TagKey<Block> TURTLE_CAN_USE = make("turtle_can_use");

        /**
         * Blocks a turtle's mechanical hand does not interact with when calling {@code turtle.use()} (a bed, a respawn
         * anchor): it still uses the selected item against them.
         */
        public static final TagKey<Block> TURTLE_HAND_CANNOT_USE = make("turtle_hand_cannot_use");

        private static TagKey<Block> make(String name) {
            return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name));
        }
    }

    public static class ItemComponents {
        /**
         * Item components that scripts never see in an item's {@code components} (keys, loot seeds, custom data, the
         * data of an entity or block an item places): the detailed item information leaves them out.
         */
        public static final TagKey<DataComponentType<?>> HIDDEN = make("hidden_item_components");

        private static TagKey<DataComponentType<?>> make(String name) {
            return TagKey.create(Registries.DATA_COMPONENT_TYPE, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name));
        }
    }
}
