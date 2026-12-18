// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.core.util.Colour;
import dev.averagewebdev.ccpolyglot.data.recipe.ShapedSpecBuilder;
import dev.averagewebdev.ccpolyglot.data.recipe.ShapelessSpecBuilder;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketModuleContents;
import dev.averagewebdev.ccpolyglot.shared.common.ClearColourRecipe;
import dev.averagewebdev.ccpolyglot.shared.common.ColourableRecipe;
import dev.averagewebdev.ccpolyglot.shared.media.recipes.DiskRecipe;
import dev.averagewebdev.ccpolyglot.shared.media.recipes.PrintoutRecipe;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.platform.RecipeIngredients;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.pocket.recipes.PocketComputerUpgradeRecipe;
import dev.averagewebdev.ccpolyglot.shared.recipe.ImpostorShapedRecipe;
import dev.averagewebdev.ccpolyglot.shared.recipe.ImpostorShapelessRecipe;
import dev.averagewebdev.ccpolyglot.shared.recipe.TransformShapedRecipe;
import dev.averagewebdev.ccpolyglot.shared.recipe.TransformShapelessRecipe;
import dev.averagewebdev.ccpolyglot.shared.recipe.function.CopyComponents;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleUpgrade;
import dev.averagewebdev.ccpolyglot.shared.turtle.recipes.TurtleUpgradeRecipe;
import dev.averagewebdev.ccpolyglot.shared.util.ColourUtils;
import dev.averagewebdev.ccpolyglot.shared.util.DataComponentUtil;
import dev.averagewebdev.ccpolyglot.shared.util.RegistryHelper;
import net.minecraft.advancements.Criterion;
import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SmithingTransformRecipeBuilder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ItemLike;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

import static dev.averagewebdev.ccpolyglot.api.CCPolyglotTags.Items.COMPUTER;
import static dev.averagewebdev.ccpolyglot.api.CCPolyglotTags.Items.WIRED_MODEM;

final class RecipeProvider extends net.minecraft.data.recipes.RecipeProvider {
    private final RecipeIngredients ingredients = PlatformHelper.get().getRecipeIngredients();

    private final CompletableFuture<HolderLookup.Provider> registries;

    RecipeProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> registries) {
        super(output, registries);
        this.registries = registries;
    }

    private HolderLookup.Provider registries() {
        try {
            return registries.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("Interrupted");
        } catch (ExecutionException e) {
            var cause = e.getCause();
            throw cause instanceof RuntimeException rt ? rt : new RuntimeException("Unexpected error", cause);
        }
    }

    @Override
    public void buildRecipes(RecipeOutput add) {
        var registries = registries();

        basicRecipes(add);
        diskColours(add);
        pocketUpgrades(add, registries);
        turtleUpgrades(add, registries);
        turtleHands(add, registries);
        turtleCrafting(add, registries);
        turtleOverlays(add, registries);

        addSpecial(add, new DiskRecipe(CraftingBookCategory.MISC));
        addSpecial(add, new ColourableRecipe(CraftingBookCategory.MISC));
        addSpecial(add, new ClearColourRecipe(CraftingBookCategory.MISC));
        addSpecial(add, new TurtleUpgradeRecipe(CraftingBookCategory.MISC));
        addSpecial(add, new PocketComputerUpgradeRecipe(CraftingBookCategory.MISC));
    }

    /**
     * Register a crafting recipe for a disk of every dye colour.
     *
     * @param output The callback to add recipes.
     */
    private void diskColours(RecipeOutput output) {
        for (var colour : Colour.VALUES) {
            ShapelessSpecBuilder
                .shapeless(RecipeCategory.REDSTONE, DataComponentUtil.createStack(ModRegistry.Items.DISK.get(), DataComponents.DYED_COLOR, new DyedItemColor(colour.getHex(), false)))
                .requires(ingredients.redstone())
                .requires(Items.PAPER)
                .requires(DyeItem.byColor(ofColour(colour)))
                .group("cc_polyglot:disk")
                .unlockedBy("has_drive", inventoryChange(ModRegistry.Items.DISK_DRIVE.get()))
                .build(ImpostorShapelessRecipe::new)
                .save(output, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "disk_" + (colour.ordinal() + 1)));
        }
    }

    private static List<TurtleItem> turtleItems() {
        return List.of(ModRegistry.Items.TURTLE_NORMAL.get(), ModRegistry.Items.TURTLE_ADVANCED.get(), ModRegistry.Items.TURTLE_NETHERITE.get());
    }

    /**
     * Register a recipe-book example for each turtle module: the module crafted into a bare turtle.
     *
     * @param add        The callback to add recipes.
     * @param registries The currently available registries.
     */
    private void turtleUpgrades(RecipeOutput add, HolderLookup.Provider registries) {
        for (var turtleItem : turtleItems()) {
            var name = RegistryHelper.getKeyOrThrow(BuiltInRegistries.ITEM, turtleItem);

            registries.lookupOrThrow(ITurtleUpgrade.REGISTRY).listElements().forEach(upgradeHolder -> {
                var upgrade = upgradeHolder.value();
                if (!(upgrade instanceof TurtleModuleUpgrade)) return;
                var modules = new TurtleModuleContents(List.of(new TurtleModuleContents.Entry(0, UpgradeData.ofDefault(upgradeHolder))));
                ShapedSpecBuilder
                    .shaped(RecipeCategory.REDSTONE, DataComponentUtil.createStack(turtleItem, ModRegistry.DataComponents.TURTLE_MODULES.get(), modules))
                    .group(name.toString())
                    .pattern("#T")
                    .define('T', turtleItem)
                    .define('#', upgrade.getCraftingItem().getItem())
                    .unlockedBy("has_items", inventoryChange(turtleItem, upgrade.getCraftingItem().getItem()))
                    .build(ImpostorShapedRecipe::new)
                    .save(
                        add,
                        name.withSuffix(String.format("/%s/%s", upgradeHolder.key().location().getNamespace(), upgradeHolder.key().location().getPath()))
                    );
            });
        }
    }

    /**
     * Register recipe-book examples for the hands: the mechanical hand crafted into a bare turtle ("Handy Turtle"), and
     * with a tool beside it, which goes into the left hand ("Mining Turtle" & co.). They are not named like the module
     * examples, so recipe mods show them as they are.
     *
     * @param add        The callback to add recipes.
     * @param registries The currently available registries.
     */
    private void turtleHands(RecipeOutput add, HolderLookup.Provider registries) {
        var hand = ModRegistry.Items.MECHANICAL_HAND.get();
        for (var turtleItem : turtleItems()) {
            var name = RegistryHelper.getKeyOrThrow(BuiltInRegistries.ITEM, turtleItem);
            var handy = TurtleItem.withUpgrade(new ItemStack(turtleItem), registries, new ItemStack(hand));

            ShapedSpecBuilder
                .shaped(RecipeCategory.REDSTONE, handy)
                .group(name.toString())
                .pattern("#T")
                .define('T', turtleItem)
                .define('#', hand)
                .unlockedBy("has_items", inventoryChange(turtleItem, hand))
                .build(ImpostorShapedRecipe::new)
                .save(add, name.withSuffix("_hands/" + RegistryHelper.getKeyOrThrow(BuiltInRegistries.ITEM, hand).getPath()));

            for (var tool : List.of(Items.DIAMOND_PICKAXE, Items.DIAMOND_AXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_HOE, Items.DIAMOND_SWORD, Items.SHEARS)) {
                ShapedSpecBuilder
                    .shaped(RecipeCategory.REDSTONE, TurtleItem.withHand(handy, new ItemStack(tool)))
                    .group(name.toString())
                    .pattern("#TP")
                    .define('T', turtleItem)
                    .define('#', hand)
                    .define('P', tool)
                    .unlockedBy("has_items", inventoryChange(turtleItem, hand))
                    .build(ImpostorShapedRecipe::new)
                    .save(add, name.withSuffix("_hands/" + RegistryHelper.getKeyOrThrow(BuiltInRegistries.ITEM, tool).getPath()));
            }
        }
    }

    /**
     * Register a recipe-book example for the crafting upgrade: a crafting table crafted into a turtle goes into an
     * upgrade slot.
     *
     * @param add        The callback to add recipes.
     * @param registries The currently available registries.
     */
    private void turtleCrafting(RecipeOutput add, HolderLookup.Provider registries) {
        for (var turtleItem : turtleItems()) {
            var name = RegistryHelper.getKeyOrThrow(BuiltInRegistries.ITEM, turtleItem);
            ShapedSpecBuilder
                .shaped(RecipeCategory.REDSTONE, TurtleItem.withUpgrade(new ItemStack(turtleItem), registries, new ItemStack(Items.CRAFTING_TABLE)))
                .group(name.toString())
                .pattern("#T")
                .define('T', turtleItem)
                .define('#', Items.CRAFTING_TABLE)
                .unlockedBy("has_items", inventoryChange(turtleItem, Items.CRAFTING_TABLE))
                .build(ImpostorShapedRecipe::new)
                .save(add, name.withSuffix("/minecraft/crafting_table"));
        }
    }

    private static List<PocketComputerItem> pocketComputerItems() {
        return List.of(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get());
    }

    /**
     * Register a crafting recipe for each pocket upgrade.
     *
     * @param add        The callback to add recipes.
     * @param registries The currently available registries.
     */
    private void pocketUpgrades(RecipeOutput add, HolderLookup.Provider registries) {
        for (var pocket : pocketComputerItems()) {
            var name = RegistryHelper.getKeyOrThrow(BuiltInRegistries.ITEM, pocket).withPath(x -> x.replace("pocket_computer_", "pocket_"));

            registries.lookupOrThrow(IPocketUpgrade.REGISTRY).listElements().forEach(upgradeHolder -> {
                var upgrade = upgradeHolder.value();
                ShapedSpecBuilder
                    .shaped(RecipeCategory.REDSTONE, DataComponentUtil.createStack(pocket, ModRegistry.DataComponents.POCKET_MODULES.get(), PocketModuleContents.EMPTY.with(0, UpgradeData.ofDefault(upgradeHolder))))
                    .group(name.toString())
                    .pattern("#")
                    .pattern("P")
                    .define('P', pocket)
                    .define('#', upgrade.getCraftingItem().getItem())
                    .unlockedBy("has_items", inventoryChange(pocket, upgrade.getCraftingItem().getItem()))
                    .build(ImpostorShapedRecipe::new)
                    .save(
                        add,
                        name.withSuffix(String.format("/%s/%s", upgradeHolder.key().location().getNamespace(), upgradeHolder.key().location().getPath()))
                    );
            });
        }
    }

    private void turtleOverlays(RecipeOutput add, HolderLookup.Provider registries) {
        turtleOverlay(add, registries, TurtleOverlays.TRANS_FLAG, x -> x
            .unlockedBy("has_dye", inventoryChange(itemPredicate(ingredients.dye())))
            .requires(ColourUtils.getDyeTag(DyeColor.LIGHT_BLUE))
            .requires(ColourUtils.getDyeTag(DyeColor.PINK))
            .requires(ColourUtils.getDyeTag(DyeColor.WHITE))
            .requires(Items.STICK)
        );

        turtleOverlay(add, registries, TurtleOverlays.RAINBOW_FLAG, x -> x
            .unlockedBy("has_dye", inventoryChange(itemPredicate(ingredients.dye())))
            .requires(ColourUtils.getDyeTag(DyeColor.RED))
            .requires(ColourUtils.getDyeTag(DyeColor.ORANGE))
            .requires(ColourUtils.getDyeTag(DyeColor.YELLOW))
            .requires(ColourUtils.getDyeTag(DyeColor.GREEN))
            .requires(ColourUtils.getDyeTag(DyeColor.BLUE))
            .requires(ColourUtils.getDyeTag(DyeColor.PURPLE))
            .requires(Items.STICK)
        );
    }

    private void turtleOverlay(RecipeOutput add, HolderLookup.Provider registries, ResourceKey<TurtleOverlay> overlay, Consumer<ShapelessSpecBuilder> build) {
        var holder = registries.lookupOrThrow(overlay.registryKey()).getOrThrow(overlay);

        for (var turtleItem : turtleItems()) {
            var name = RegistryHelper.getKeyOrThrow(BuiltInRegistries.ITEM, turtleItem);

            var builder = ShapelessSpecBuilder
                .shapeless(RecipeCategory.REDSTONE, DataComponentUtil.createStack(turtleItem, ModRegistry.DataComponents.OVERLAY.get(), holder))
                .group(name.withSuffix("_overlay").toString())
                .unlockedBy("has_turtle", inventoryChange(turtleItem));
            build.accept(builder);
            builder
                .requires(turtleItem)
                .build(s -> new TransformShapelessRecipe(s, List.of(
                    CopyComponents.builder(turtleItem).exclude(ModRegistry.DataComponents.OVERLAY.get()).build()
                )))
                .save(add, name.withSuffix("_overlays/" + overlay.location().getPath()));
        }
    }


    private void basicRecipes(RecipeOutput add) {
        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.CABLE.get(), 6)
            .pattern(" # ")
            .pattern("#R#")
            .pattern(" # ")
            .define('#', Items.STONE)
            .define('R', ingredients.redstone())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .unlockedBy("has_modem", inventoryChange(WIRED_MODEM))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.COMPUTER_NORMAL.get())
            .pattern("###")
            .pattern("#R#")
            .pattern("#G#")
            .define('#', Items.STONE)
            .define('R', ingredients.redstone())
            .define('G', ingredients.glassPane())
            .unlockedBy("has_redstone", inventoryChange(itemPredicate(ingredients.redstone())))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.COMPUTER_ADVANCED.get())
            .pattern("###")
            .pattern("#R#")
            .pattern("#G#")
            .define('#', ingredients.goldIngot())
            .define('R', ingredients.redstone())
            .define('G', ingredients.glassPane())
            .unlockedBy("has_components", inventoryChange(itemPredicate(ingredients.redstone()), itemPredicate(ingredients.goldIngot())))
            .save(add);

        ShapedSpecBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.COMPUTER_ADVANCED.get())
            .pattern("###")
            .pattern("#C#")
            .pattern("# #")
            .define('#', ingredients.goldIngot())
            .define('C', ModRegistry.Items.COMPUTER_NORMAL.get())
            .unlockedBy("has_components", inventoryChange(itemPredicate(ModRegistry.Items.COMPUTER_NORMAL.get()), itemPredicate(ingredients.goldIngot())))
            .build(x -> new TransformShapedRecipe(x, List.of(new CopyComponents(ModRegistry.Items.COMPUTER_NORMAL.get()))))
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "computer_advanced_upgrade"));

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.COMPUTER_COMMAND.get())
            .pattern("###")
            .pattern("#R#")
            .pattern("#G#")
            .define('#', ingredients.goldIngot())
            .define('R', Items.COMMAND_BLOCK)
            .define('G', ingredients.glassPane())
            .unlockedBy("has_components", inventoryChange(Items.COMMAND_BLOCK))
            .save(add);

        ShapedSpecBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.TURTLE_NORMAL.get())
            .pattern("###")
            .pattern("#C#")
            .pattern("#I#")
            .define('#', ingredients.ironIngot())
            .define('C', ModRegistry.Items.COMPUTER_NORMAL.get())
            .define('I', ingredients.woodenChest())
            .unlockedBy("has_computer", inventoryChange(ModRegistry.Items.COMPUTER_NORMAL.get()))
            .build(x -> new TransformShapedRecipe(x, List.of(new CopyComponents(ModRegistry.Items.COMPUTER_NORMAL.get()))))
            .save(add);

        ShapedSpecBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.TURTLE_ADVANCED.get())
            .pattern("###")
            .pattern("#C#")
            .pattern("#I#")
            .define('#', ingredients.goldIngot())
            .define('C', ModRegistry.Items.COMPUTER_ADVANCED.get())
            .define('I', ingredients.woodenChest())
            .unlockedBy("has_computer", inventoryChange(ModRegistry.Items.COMPUTER_NORMAL.get()))
            .build(x -> new TransformShapedRecipe(x, List.of(new CopyComponents(ModRegistry.Items.COMPUTER_ADVANCED.get()))))
            .save(add);

        ShapedSpecBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.TURTLE_ADVANCED.get())
            .pattern("###")
            .pattern("#C#")
            .pattern(" B ")
            .define('#', ingredients.goldIngot())
            .define('C', ModRegistry.Items.TURTLE_NORMAL.get())
            .define('B', ingredients.goldBlock())
            .unlockedBy("has_components", inventoryChange(itemPredicate(ModRegistry.Items.TURTLE_NORMAL.get()), itemPredicate(ingredients.goldIngot())))
            .build(x -> new TransformShapedRecipe(x, List.of(new CopyComponents(ModRegistry.Items.TURTLE_NORMAL.get()))))
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_advanced_upgrade"));

        // As netherite gear: vanilla's smithing copies every component, so the turtle keeps its id, label, contents
        // and parts.
        SmithingTransformRecipeBuilder
            .smithing(
                Ingredient.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), Ingredient.of(ModRegistry.Items.TURTLE_ADVANCED.get()),
                Ingredient.of(Items.NETHERITE_INGOT), RecipeCategory.REDSTONE, ModRegistry.Items.TURTLE_NETHERITE.get()
            )
            .unlocks("has_netherite_ingot", inventoryChange(Items.NETHERITE_INGOT))
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "turtle_netherite_smithing"));

        SmithingTransformRecipeBuilder
            .smithing(
                Ingredient.of(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE), Ingredient.of(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get()),
                Ingredient.of(Items.NETHERITE_INGOT), RecipeCategory.REDSTONE, ModRegistry.Items.POCKET_COMPUTER_NETHERITE.get()
            )
            .unlocks("has_netherite_ingot", inventoryChange(Items.NETHERITE_INGOT))
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "pocket_computer_netherite_smithing"));

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.DISK_DRIVE.get())
            .pattern("###")
            .pattern("#R#")
            .pattern("#R#")
            .define('#', Items.STONE)
            .define('R', ingredients.redstone())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.MONITOR_NORMAL.get())
            .pattern("###")
            .pattern("#G#")
            .pattern("###")
            .define('#', Items.STONE)
            .define('G', ingredients.glassPane())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.MONITOR_ADVANCED.get(), 4)
            .pattern("###")
            .pattern("#G#")
            .pattern("###")
            .define('#', ingredients.goldIngot())
            .define('G', ingredients.glassPane())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            .pattern("###")
            .pattern("#A#")
            .pattern("#G#")
            .define('#', Items.STONE)
            .define('A', Items.GOLDEN_APPLE)
            .define('G', ingredients.glassPane())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .unlockedBy("has_apple", inventoryChange(Items.GOLDEN_APPLE))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            .pattern("###")
            .pattern("#A#")
            .pattern("#G#")
            .define('#', ingredients.goldIngot())
            .define('A', Items.GOLDEN_APPLE)
            .define('G', ingredients.glassPane())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .unlockedBy("has_apple", inventoryChange(Items.GOLDEN_APPLE))
            .save(add);

        ShapedSpecBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get())
            .pattern("###")
            .pattern("#C#")
            .pattern("# #")
            .define('#', ingredients.goldIngot())
            .define('C', ModRegistry.Items.POCKET_COMPUTER_NORMAL.get())
            .unlockedBy("has_components", inventoryChange(itemPredicate(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()), itemPredicate(ingredients.goldIngot())))
            .build(x -> new TransformShapedRecipe(x, List.of(new CopyComponents(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get()))))
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "pocket_computer_advanced_upgrade"));

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.PRINTER.get())
            .pattern("###")
            .pattern("#R#")
            .pattern("#D#")
            .define('#', Items.STONE)
            .define('R', ingredients.redstone())
            .define('D', ingredients.dye())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.TOOLS, ModRegistry.Items.TANK.get())
            .pattern("CGC")
            .pattern("GBG")
            .pattern("CGC")
            .define('C', Items.COPPER_INGOT)
            .define('G', Items.GLASS)
            .define('B', Items.BUCKET)
            .unlockedBy("has_bucket", inventoryChange(Items.BUCKET))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.TOOLS, ModRegistry.Items.MULTI_TANK.get())
            .pattern("GCG")
            .pattern("CTC")
            .pattern("GCG")
            .define('G', Items.GLASS)
            .define('C', Items.COPPER_INGOT)
            .define('T', ModRegistry.Items.TANK.get())
            .unlockedBy("has_tank", inventoryChange(ModRegistry.Items.TANK.get()))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.TOOLS, ModRegistry.Items.MECHANICAL_HAND.get())
            .pattern("III")
            .pattern("IPI")
            .pattern(" L ")
            .define('I', Items.IRON_INGOT)
            .define('P', Items.PISTON)
            .define('L', Items.LEVER)
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.TOOLS, ModRegistry.Items.POCKET_CHARGER.get())
            .pattern("CLC")
            .pattern(" R ")
            .define('C', Items.COPPER_INGOT)
            .define('L', Items.LIGHTNING_ROD)
            .define('R', Items.REDSTONE)
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.SPEAKER.get())
            .pattern("###")
            .pattern("#N#")
            .pattern("#R#")
            .define('#', Items.STONE)
            .define('N', Items.NOTE_BLOCK)
            .define('R', ingredients.redstone())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.WIRED_MODEM.get())
            .pattern("###")
            .pattern("#R#")
            .pattern("###")
            .define('#', Items.STONE)
            .define('R', ingredients.redstone())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .unlockedBy("has_cable", inventoryChange(ModRegistry.Items.CABLE.get()))
            .save(add);

        ShapelessRecipeBuilder
            .shapeless(RecipeCategory.REDSTONE, ModRegistry.Items.WIRED_MODEM_FULL.get())
            .requires(ModRegistry.Items.WIRED_MODEM.get())
            .unlockedBy("has_modem", inventoryChange(WIRED_MODEM))
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "wired_modem_full_from"));
        ShapelessRecipeBuilder
            .shapeless(RecipeCategory.REDSTONE, ModRegistry.Items.WIRED_MODEM.get())
            .requires(ModRegistry.Items.WIRED_MODEM_FULL.get())
            .unlockedBy("has_modem", inventoryChange(WIRED_MODEM))
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "wired_modem_full_to"));

        // A wireless modem has a compass needle inside: equipped, it tells turtles and pocket computers their facing (#93).
        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.WIRELESS_MODEM_NORMAL.get())
            .pattern("#C#")
            .pattern("#E#")
            .pattern("###")
            .define('#', Items.STONE)
            .define('C', Items.COMPASS)
            .define('E', ingredients.enderPearl())
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Items.WIRELESS_MODEM_ADVANCED.get())
            .pattern("#C#")
            .pattern("#E#")
            .pattern("###")
            .define('#', ingredients.goldIngot())
            .define('C', Items.COMPASS)
            .define('E', Items.ENDER_EYE)
            .unlockedBy("has_computer", inventoryChange(COMPUTER))
            .unlockedBy("has_wireless", inventoryChange(ModRegistry.Items.WIRELESS_MODEM_NORMAL.get()))
            .save(add);

        ShapelessSpecBuilder
            .shapeless(RecipeCategory.DECORATIONS, playerHead("Cloudhunter", "6d074736-b1e9-4378-a99b-bd8777821c9c"))
            .requires(ItemTags.SKULLS)
            .requires(ModRegistry.Items.MONITOR_NORMAL.get())
            .unlockedBy("has_monitor", inventoryChange(ModRegistry.Items.MONITOR_NORMAL.get()))
            .build()
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "skull_cloudy"));

        ShapelessSpecBuilder
            .shapeless(RecipeCategory.DECORATIONS, playerHead("dan200", "f3c8d69b-0776-4512-8434-d1b2165909eb"))
            .requires(ItemTags.SKULLS)
            .requires(ModRegistry.Items.COMPUTER_ADVANCED.get())
            .unlockedBy("has_computer", inventoryChange(ModRegistry.Items.COMPUTER_ADVANCED.get()))
            .build()
            .save(add, ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "skull_dan200"));

        var pages = Ingredient.of(
            ModRegistry.Items.PRINTED_PAGE.get(),
            ModRegistry.Items.PRINTED_PAGES.get(),
            Items.PAPER
        );

        ShapelessSpecBuilder
            .shapeless(RecipeCategory.REDSTONE, ModRegistry.Items.PRINTED_PAGES.get())
            .requires(ingredients.string())
            .unlockedBy("has_printer", inventoryChange(ModRegistry.Items.PRINTER.get()))
            .build(x -> new PrintoutRecipe(x, pages, 2))
            .save(add);

        ShapelessSpecBuilder
            .shapeless(RecipeCategory.REDSTONE, ModRegistry.Items.PRINTED_BOOK.get())
            .requires(ingredients.leather())
            .requires(ingredients.string())
            .unlockedBy("has_printer", inventoryChange(ModRegistry.Items.PRINTER.get()))
            .build(x -> new PrintoutRecipe(x, pages, 1))
            .save(add);

        ShapedRecipeBuilder
            .shaped(RecipeCategory.REDSTONE, ModRegistry.Blocks.REDSTONE_RELAY.get())
            .pattern("SRS")
            .pattern("RCR")
            .pattern("SRS")
            .define('S', Items.STONE)
            .define('R', ingredients.redstone())
            .define('C', ModRegistry.Blocks.CABLE.get())
            .unlockedBy("has_cable", inventoryChange(ModRegistry.Blocks.CABLE.get()))
            .save(add);
    }

    private static DyeColor ofColour(Colour colour) {
        return DyeColor.byId(15 - colour.ordinal());
    }

    private static Criterion<InventoryChangeTrigger.TriggerInstance> inventoryChange(TagKey<Item> stack) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(itemPredicate(stack));
    }

    private static Criterion<InventoryChangeTrigger.TriggerInstance> inventoryChange(ItemLike... stack) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(stack);
    }

    private static Criterion<InventoryChangeTrigger.TriggerInstance> inventoryChange(ItemPredicate... items) {
        return InventoryChangeTrigger.TriggerInstance.hasItems(items);
    }

    private static ItemPredicate itemPredicate(ItemLike item) {
        return ItemPredicate.Builder.item().of(item).build();
    }

    private static ItemPredicate itemPredicate(TagKey<Item> item) {
        return ItemPredicate.Builder.item().of(item).build();
    }

    private static ItemPredicate itemPredicate(Ingredient ingredient) {
        var json = Ingredient.CODEC_NONEMPTY.encodeStart(JsonOps.INSTANCE, ingredient).getOrThrow();
        if (!(json instanceof JsonObject object)) throw new IllegalStateException("Unknown ingredient " + json);

        if (object.has("item")) {
            var item = ItemStack.SIMPLE_ITEM_CODEC.parse(JsonOps.INSTANCE, object).getOrThrow();
            return itemPredicate(item.getItem());
        } else if (object.has("tag")) {
            return itemPredicate(TagKey.create(Registries.ITEM, ResourceLocation.parse(GsonHelper.getAsString(object, "tag"))));
        } else {
            throw new IllegalArgumentException("Unknown ingredient " + json);
        }
    }

    private static ItemStack playerHead(String name, String uuid) {
        return DataComponentUtil.createStack(Items.PLAYER_HEAD, DataComponents.PROFILE, new ResolvableProfile(new GameProfile(UUID.fromString(uuid), name)));
    }

    private static void addSpecial(RecipeOutput add, Recipe<?> recipe) {
        add.accept(RegistryHelper.getKeyOrThrow(BuiltInRegistries.RECIPE_SERIALIZER, recipe.getSerializer()), recipe, null);
    }
}
