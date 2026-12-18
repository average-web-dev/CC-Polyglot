// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.client.gui.GuiSprites;
import dev.averagewebdev.ccpolyglot.client.gui.TurtleScreen;
import dev.averagewebdev.ccpolyglot.client.model.LecternPocketModel;
import dev.averagewebdev.ccpolyglot.client.model.LecternPrintoutModel;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLook;
import dev.averagewebdev.ccpolyglot.client.turtle.look.TurtleLooks;
import dev.averagewebdev.ccpolyglot.data.client.ExtraModelsProvider;
import dev.averagewebdev.ccpolyglot.data.client.TurtleLookProvider;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.BurnerSlot;
import dev.averagewebdev.ccpolyglot.shared.turtle.inventory.HandSlot;
import dev.averagewebdev.ccpolyglot.shared.upgrade.PartSlot;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import net.minecraft.Util;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSources;
import net.minecraft.client.renderer.texture.atlas.sources.PalettedPermutations;
import net.minecraft.client.renderer.texture.atlas.sources.SingleFile;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.data.registries.RegistryPatchGenerator;
import net.minecraft.data.tags.TagsProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.TagFile;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * All data providers for CC: Polyglot. We require a mod-loader abstraction {@link GeneratorSink} (instead of
 * {@link PackOutput})to handle the slight differences between how Forge and Fabric expose Minecraft's data providers.
 */
public final class DataProviders {
    private DataProviders() {
    }

    public static void add(GeneratorSink generator) {
        var fullRegistryPatch = RegistryPatchGenerator.createLookup(
            generator.registries(),
            Util.make(new RegistrySetBuilder(), builder -> {
                builder.add(ITurtleUpgrade.REGISTRY, TurtleUpgradeProvider::addUpgrades);
                builder.add(IPocketUpgrade.REGISTRY, PocketUpgradeProvider::addUpgrades);
                builder.add(TurtleOverlay.REGISTRY, TurtleOverlays::register);
                builder.add(UpgradeDefinition.REGISTRY, UpgradeDefinitionProvider::register);
            }));
        var fullRegistries = fullRegistryPatch.thenApply(RegistrySetBuilder.PatchedRegistries::full);

        generator.registries(fullRegistryPatch);
        generator.add(out -> new RecipeProvider(out, fullRegistries));
        generator.add(ConversionRecipeProvider::new);

        var blockTags = generator.blockTags(TagProvider::blockTags);
        generator.itemTags(TagProvider::itemTags, blockTags);
        generator.addFromCodec(
            "Item component tags", PackType.SERVER_DATA, Registries.tagsDirPath(Registries.DATA_COMPONENT_TYPE), TagFile.CODEC,
            TagProvider::itemComponentTags
        );

        generator.add(out -> new net.minecraft.data.loot.LootTableProvider(out, Set.of(), LootTableProvider.getTables(), fullRegistries));

        generator.add(out -> new ModelProvider(out, BlockModelProvider::addBlockModels, ItemModelProvider::addItemModels));

        generator.add(out -> new LanguageProvider(out, fullRegistries));

        generator.addFromCodec("Block atlases", PackType.CLIENT_RESOURCES, "atlases", SpriteSources.FILE_CODEC, out -> {
            out.accept(ResourceLocation.withDefaultNamespace("blocks"), makeSprites(Stream.of(
                PartSlot.MODULE_ICON,
                PartSlot.UPGRADE_ICON,
                HandSlot.LEFT_ICON, HandSlot.RIGHT_ICON,
                BurnerSlot.EMPTY_ICON,
                LecternPrintoutModel.TEXTURE,
                LecternPocketModel.TEXTURE_NORMAL, LecternPocketModel.TEXTURE_ADVANCED, LecternPocketModel.TEXTURE_NETHERITE,
                LecternPocketModel.TEXTURE_COLOUR, LecternPocketModel.TEXTURE_FRAME, LecternPocketModel.TEXTURE_LIGHT
            )));
            var gui = new ArrayList<>(makeSprites(
                // Computers
                GuiSprites.COMPUTER_NORMAL.textures(),
                GuiSprites.COMPUTER_ADVANCED.textures(),
                GuiSprites.COMPUTER_COMMAND.textures(),
                GuiSprites.COMPUTER_COLOUR.textures(),
                GuiSprites.COMPUTER_NETHERITE.textures()
            ));
            // The turtle's burner: vanilla's flame without its grey background.
            gui.add(palettedPermutation(List.of(TurtleScreen.FLAME_TEXTURE, TurtleScreen.FURNACE_TEXTURE), TurtleScreen.FLAME_SUFFIX, TurtleScreen.FLAME_PALETTE));
            out.accept(ResourceLocation.withDefaultNamespace("gui"), gui);
        });

        generator.add(ResourceMetadataProvider::new);

        generator.addFromCodec("Turtle looks", PackType.CLIENT_RESOURCES, TurtleLooks.DIRECTORY, TurtleLook.CODEC, TurtleLookProvider::addLooks);

        generator.add(pack -> new ExtraModelsProvider(pack, fullRegistries) {
            @Override
            public Stream<ResourceLocation> getModels(HolderLookup.Provider registries) {
                return registries.lookupOrThrow(TurtleOverlay.REGISTRY).listElements().map(x -> x.value().model());
            }
        });
    }

    private static SpriteSource palettedPermutation(List<ResourceLocation> sources, String suffix, ResourceLocation palette) {
        // The constructor is private: go through the codec.
        var json = new JsonObject();
        var textures = new JsonArray();
        for (var texture : sources) textures.add(texture.toString());
        json.add("textures", textures);
        json.addProperty("palette_key", TurtleScreen.FLAME_PALETTE_KEY.toString());
        var permutations = new JsonObject();
        permutations.addProperty(suffix, palette.toString());
        json.add("permutations", permutations);
        return PalettedPermutations.CODEC.codec().parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    @SafeVarargs
    @SuppressWarnings("varargs")
    private static List<SpriteSource> makeSprites(final Stream<ResourceLocation>... files) {
        return Arrays.stream(files).flatMap(Function.identity()).<SpriteSource>map(x -> new SingleFile(x, Optional.empty())).toList();
    }

    public interface GeneratorSink {
        CompletableFuture<HolderLookup.Provider> registries();

        <T extends DataProvider> T add(DataProvider.Factory<T> factory);

        <T> void addFromCodec(String name, PackType type, String directory, Codec<T> codec, Consumer<BiConsumer<ResourceLocation, T>> output);

        TagsProvider<Block> blockTags(Consumer<TagProvider.TagConsumer<Block>> tags);

        TagsProvider<Item> itemTags(Consumer<TagProvider.ItemTagConsumer> tags, TagsProvider<Block> blocks);

        /**
         * Build new dynamic registries and save them to a pack.
         *
         * @param registries The patched registries to write.
         */
        void registries(CompletableFuture<RegistrySetBuilder.PatchedRegistries> registries);
    }
}
