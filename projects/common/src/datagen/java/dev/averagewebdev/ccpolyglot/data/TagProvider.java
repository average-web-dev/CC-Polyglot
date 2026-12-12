// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotTags;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.integration.ExternalModTags;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.util.RegistryHelper;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.tags.ItemTagsProvider;
=======
import net.minecraft.data.tags.TagAppender;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.tags.BlockTags;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
<<<<<<< HEAD
import net.minecraft.tags.TagBuilder;
import net.minecraft.tags.TagEntry;
import net.minecraft.tags.TagFile;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.stream.Stream;

/**
 * Generators for block and item tags.
 * <p>
 * We cannot trivially extend {@link TagsProvider}, as Forge requires an {@code ExistingFileHelper} as a constructor
 * argument. Instead, we write our tags to the wrapper interface {@link TagConsumer}.
 */
class TagProvider {
    /**
     * Tags of item component types, written as plain tag files as both loaders' tag providers only cover blocks and
     * items here.
     */
    public static void itemComponentTags(BiConsumer<ResourceLocation, TagFile> out) {
        // Secrets and the data of what an item places: never shown in an item's components.
        out.accept(CCPolyglotTags.ItemComponents.HIDDEN.location(), new TagFile(Stream.of(
            DataComponents.LOCK, DataComponents.CONTAINER_LOOT, DataComponents.CUSTOM_DATA, DataComponents.DEBUG_STICK_STATE,
            DataComponents.ENTITY_DATA, DataComponents.BUCKET_ENTITY_DATA, DataComponents.BLOCK_ENTITY_DATA
        ).map(type -> TagEntry.element(Objects.requireNonNull(BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(type)))).toList(), false));
    }

    public static void blockTags(TagConsumer<Block> tags) {
        itemAndBlockTags((b, i) -> tags.tag(b));
        tags.tag(CCPolyglotTags.Blocks.WIRED_MODEM).add(ModRegistry.Blocks.CABLE.get(), ModRegistry.Blocks.WIRED_MODEM_FULL.get());

        tags.tag(CCPolyglotTags.Blocks.PERIPHERAL_HUB_IGNORE).addTag(CCPolyglotTags.Blocks.WIRED_MODEM);

        tags.tag(CCPolyglotTags.Blocks.TURTLE_ALWAYS_BREAKABLE).addTag(BlockTags.LEAVES).add(
            Blocks.BAMBOO, Blocks.BAMBOO_SAPLING // Bamboo isn't instabreak for some odd reason.
        );

        tags.tag(CCPolyglotTags.Blocks.TURTLE_SHOVEL_BREAKABLE).addTag(BlockTags.MINEABLE_WITH_SHOVEL).add(
            Blocks.MELON,
            Blocks.PUMPKIN,
            Blocks.CARVED_PUMPKIN,
            Blocks.JACK_O_LANTERN
        );

        tags.tag(CCPolyglotTags.Blocks.TURTLE_HOE_BREAKABLE).addTag(BlockTags.CROPS).addTag(BlockTags.MINEABLE_WITH_HOE).add(
            Blocks.CACTUS,
            Blocks.MELON,
            Blocks.PUMPKIN,
            Blocks.CARVED_PUMPKIN,
            Blocks.JACK_O_LANTERN
        );

        tags.tag(CCPolyglotTags.Blocks.TURTLE_SWORD_BREAKABLE).addTag(BlockTags.WOOL).add(Blocks.COBWEB);

        // What shears harvest, dropping the block itself.
        tags.tag(CCPolyglotTags.Blocks.TURTLE_SHEARS_BREAKABLE).addTag(BlockTags.LEAVES).addTag(BlockTags.WOOL).add(
            Blocks.COBWEB, Blocks.VINE, Blocks.GLOW_LICHEN, Blocks.SHORT_GRASS, Blocks.TALL_GRASS, Blocks.FERN,
            Blocks.LARGE_FERN, Blocks.DEAD_BUSH, Blocks.SEAGRASS, Blocks.TALL_SEAGRASS, Blocks.HANGING_ROOTS,
            Blocks.NETHER_SPROUTS, Blocks.TWISTING_VINES, Blocks.WEEPING_VINES
        );

        tags.tag(CCPolyglotTags.Blocks.TURTLE_CAN_USE);

        // A turtle's fake player must not sleep or blow itself up.
        tags.tag(CCPolyglotTags.Blocks.TURTLE_HAND_CANNOT_USE).addTag(BlockTags.BEDS).add(Blocks.RESPAWN_ANCHOR);

        // Make all blocks aside from command computer mineable.
        tags.tag(BlockTags.MINEABLE_WITH_PICKAXE).add(
            ModRegistry.Blocks.COMPUTER_NORMAL.get(),
            ModRegistry.Blocks.COMPUTER_ADVANCED.get(),
            ModRegistry.Blocks.TURTLE_NORMAL.get(),
            ModRegistry.Blocks.TURTLE_ADVANCED.get(),
            ModRegistry.Blocks.SPEAKER.get(),
            ModRegistry.Blocks.DISK_DRIVE.get(),
            ModRegistry.Blocks.PRINTER.get(),
            ModRegistry.Blocks.MONITOR_NORMAL.get(),
            ModRegistry.Blocks.MONITOR_ADVANCED.get(),
            ModRegistry.Blocks.WIRELESS_MODEM_NORMAL.get(),
            ModRegistry.Blocks.WIRELESS_MODEM_ADVANCED.get(),
            ModRegistry.Blocks.WIRED_MODEM_FULL.get(),
            ModRegistry.Blocks.CABLE.get(),
            ModRegistry.Blocks.REDSTONE_RELAY.get()
        );

        tags.tag(BlockTags.MINEABLE_WITH_AXE).add(ModRegistry.Blocks.LECTERN.get());

        tags.tag(BlockTags.WITHER_IMMUNE).add(ModRegistry.Blocks.COMPUTER_COMMAND.get());

        tags.tag(ExternalModTags.Blocks.CREATE_BRITTLE).add(
            ModRegistry.Blocks.CABLE.get(),
            ModRegistry.Blocks.WIRELESS_MODEM_NORMAL.get(),
            ModRegistry.Blocks.WIRELESS_MODEM_ADVANCED.get()
        );
    }

    public static void itemTags(TagConsumer<Item> tags) {
        itemAndBlockTags((b, i) -> tags.tag(i).map(Block::asItem));
        tags.tag(CCPolyglotTags.Items.WIRED_MODEM).add(ModRegistry.Items.WIRED_MODEM.get(), ModRegistry.Items.WIRED_MODEM_FULL.get());
<<<<<<< HEAD
        tags.copy(CCPolyglotTags.Blocks.MONITOR, CCPolyglotTags.Items.MONITOR);
        tags.tag(CCPolyglotTags.Items.DISKS).add(ModRegistry.Items.DISK.get());
=======
        tags.tag(CCPolyglotTags.Items.DISKS).add(ModRegistry.Items.DISK.get(), ModRegistry.Items.TREASURE_DISK.get());
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        tags.tag(CCPolyglotTags.Items.POCKET_COMPUTERS).add(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get());

        tags.tag(CCPolyglotTags.Items.DYEABLE)
            .addTag(CCPolyglotTags.Items.TURTLE)
            .add(ModRegistry.Items.DISK.get(), ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get());

        tags.tag(ItemTags.PIGLIN_LOVED).add(
            ModRegistry.Items.COMPUTER_ADVANCED.get(), ModRegistry.Items.TURTLE_ADVANCED.get(),
            ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(),
            ModRegistry.Items.MONITOR_ADVANCED.get()
        );

        tags.tag(ItemTags.CAULDRON_CAN_REMOVE_DYE).addTag(CCPolyglotTags.Items.TURTLE);

        // Allow printed books to be placed in bookshelves.
        tags.tag(ItemTags.BOOKSHELF_BOOKS).add(ModRegistry.Items.PRINTED_BOOK.get());

        tags.tag(CCPolyglotTags.Items.TURTLE_CAN_PLACE)
            .add(Items.GLASS_BOTTLE)
            .addTag(ItemTags.BOATS);

        // A bucket is a fluid container, but a turtle places and fills buckets with turtle.place().
        tags.tag(CCPolyglotTags.Items.TURTLE_EQUIPMENT_EXCLUDED)
            .add(Items.BUCKET, Items.WATER_BUCKET, Items.LAVA_BUCKET, Items.MILK_BUCKET, Items.POWDER_SNOW_BUCKET)
            .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "buckets"));

        // Items in c:tools a turtle cannot wield (it neither aims nor blocks): ranged weapons, fishing rods and shields.
        tags.tag(CCPolyglotTags.Items.TURTLE_TOOL_EXCLUDED)
            .add(Items.BOW, Items.CROSSBOW, Items.TRIDENT, Items.FISHING_ROD, Items.SHIELD)
            .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "tools/ranged_weapon"))
            .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "tools/bow"))
            .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "tools/crossbow"))
            .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "tools/spear"))
            .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "tools/fishing_rod"))
            .addOptionalTag(ResourceLocation.fromNamespaceAndPath("c", "tools/shield"));

        // Aimed or thrown items the mechanical hand refuses besides bows, crossbows, tridents and projectiles.
        tags.tag(CCPolyglotTags.Items.TURTLE_HAND_CANNOT_USE).add(Items.ENDER_PEARL, Items.FISHING_ROD);
    }

    private static void itemAndBlockTags(BlockItemTagConsumer tags) {
        tags.tag(CCPolyglotTags.Blocks.COMPUTER, CCPolyglotTags.Items.COMPUTER).add(
            ModRegistry.Blocks.COMPUTER_NORMAL.get(),
            ModRegistry.Blocks.COMPUTER_ADVANCED.get(),
            ModRegistry.Blocks.COMPUTER_COMMAND.get()
        );
        tags.tag(CCPolyglotTags.Blocks.TURTLE, CCPolyglotTags.Items.TURTLE).add(
            ModRegistry.Blocks.TURTLE_NORMAL.get(),
            ModRegistry.Blocks.TURTLE_ADVANCED.get()
        );
        tags.tag(CCPolyglotTags.Blocks.MONITOR, CCPolyglotTags.Items.MONITOR).add(
            ModRegistry.Blocks.MONITOR_NORMAL.get(),
            ModRegistry.Blocks.MONITOR_ADVANCED.get()
        );
    }

    /**
     * A wrapper over {@link TagsProvider}.
     *
     * @param <T> The type of object we're providing tags for.
     */
    public interface TagConsumer<T> {
        TagAppender<T, T> tag(TagKey<T> tag);
    }

<<<<<<< HEAD
    public record TagAppender<T>(Registry<T> registry, TagBuilder builder) {
        public TagAppender<T> add(T object) {
            builder.addElement(RegistryHelper.getKeyOrThrow(registry, object));
            return this;
        }

        @SafeVarargs
        public final TagAppender<T> add(T... objects) {
            for (var object : objects) add(object);
            return this;
        }

        public TagAppender<T> addTag(TagKey<T> tag) {
            builder.addTag(tag.location());
            return this;
        }

        public TagAppender<T> addOptionalTag(ResourceLocation tag) {
            builder.addOptionalTag(tag);
            return this;
        }
    }

    /**
     * A wrapper over {@link ItemTagsProvider}.
     */
    public interface ItemTagConsumer extends TagConsumer<Item> {
        void copy(TagKey<Block> block, TagKey<Item> item);
=======
    private interface BlockItemTagConsumer {
        TagAppender<Block, ?> tag(TagKey<Block> blockTag, TagKey<Item> itemTag);
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }
}
