// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeBase;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Utilities for recipe mod plugins (such as JEI).
 */
public final class RecipeModHelpers {
    static final List<Supplier<TurtleItem>> TURTLES = List.of(ModRegistry.Items.TURTLE_NORMAL, ModRegistry.Items.TURTLE_ADVANCED);
    static final List<Supplier<PocketComputerItem>> POCKET_COMPUTERS = List.of(ModRegistry.Items.POCKET_COMPUTER_NORMAL, ModRegistry.Items.POCKET_COMPUTER_ADVANCED);

    private RecipeModHelpers() {
    }

    /**
     * Determine if a recipe should be hidden. This should be used in conjunction with {@link UpgradeRecipeGenerator}
     * to hide our upgrade crafting recipes.
     *
     * @param id The recipe ID.
     * @return Whether it should be removed.
     */
    public static boolean shouldRemoveRecipe(Identifier id) {
        if (!id.getNamespace().equals(CCPolyglotAPI.MOD_ID)) return false;

        var path = id.getPath();
        return isTurtleUpgradeRecipe(id) || path.startsWith("pocket_normal/") || path.startsWith("pocket_advanced/");
    }

    /**
     * Determine if a recipe is one of the generated recipes which add an upgrade to a turtle.
     *
     * @param id The recipe ID.
     * @return Whether it is a turtle upgrade recipe.
     */
    public static boolean isTurtleUpgradeRecipe(ResourceLocation id) {
        if (!id.getNamespace().equals(CCPolyglotAPI.MOD_ID)) return false;

        var path = id.getPath();
        return path.startsWith("turtle_normal/") || path.startsWith("turtle_advanced/");
    }

    /**
     * Get additional CC: Polyglot-related items which are not in a creative tab: a turtle for each upgrade. The creative
     * tab only has turtles without upgrades, but every pocket computer variant.
     *
     * @param registries The currently available registries.
     * @return The additional stacks to show.
     */
    public static List<ItemStack> getExtraStacks(HolderLookup.Provider registries) {
        var upgrades = turtleUpgrades(registries);
        List<ItemStack> upgradeItems = new ArrayList<>();
        for (var turtle : TURTLES) {
            for (var upgrade : upgrades) upgradeItems.add(turtle(turtle.get(), null, upgrade));
        }
<<<<<<< HEAD
=======

        for (var pocketSupplier : POCKET_COMPUTERS) {
            var pocket = pocketSupplier.get();
            forEachRegistry(registries, IPocketUpgrade.REGISTRY, upgrade ->
                upgradeItems.add(DataComponentUtil.createStack(pocket, ModRegistry.DataComponents.BACK_POCKET_UPGRADE.get(), UpgradeData.ofDefault(upgrade)))
            );
        }

>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        return upgradeItems;
    }

    /**
     * Every turtle upgrade with its default item, sorted by id.
     *
     * @param registries The currently available registries.
     * @return The upgrades.
     */
    public static List<UpgradeData<ITurtleUpgrade>> turtleUpgrades(HolderLookup.Provider registries) {
        return defaultUpgrades(registries, ITurtleUpgrade.REGISTRY);
    }

    /**
     * Every pocket upgrade with its default item, sorted by id.
     *
     * @param registries The currently available registries.
     * @return The upgrades.
     */
    public static List<UpgradeData<IPocketUpgrade>> pocketUpgrades(HolderLookup.Provider registries) {
        return defaultUpgrades(registries, IPocketUpgrade.REGISTRY);
    }

    private static <T extends UpgradeBase> List<UpgradeData<T>> defaultUpgrades(HolderLookup.Provider registries, ResourceKey<Registry<T>> registry) {
        List<Holder.Reference<T>> holders = new ArrayList<>();
        forEachRegistry(registries, registry, holders::add);
        holders.sort(Comparator.comparing(x -> x.key().location()));
        return holders.stream().map(UpgradeData::ofDefault).toList();
    }

    /**
     * The upgrades an upgrade's crafting ingredient stands for, one for each of its items. Most upgrades have one item;
     * the equipment upgrade lists the tank and the shulker boxes.
     *
     * @param upgrade The upgrade.
     * @param <T>     The type of upgrade.
     * @return The upgrade with each item of its ingredient.
     */
    public static <T extends UpgradeBase> List<UpgradeData<T>> withEachItem(UpgradeData<T> upgrade) {
        var holder = upgrade.holder();
        var items = holder.value().getCraftingIngredient().getItems();
        if (items.length == 0) return List.of(upgrade);
        return Arrays.stream(items)
            .map(x -> x.copyWithCount(1))
            .map(x -> UpgradeData.of(holder, x, holder.value().getUpgradeData(x)))
            .toList();
    }

    /**
     * Create a turtle with the given upgrades.
     *
     * @param turtle The turtle item.
     * @param left   The upgrade on its left side.
     * @param right  The upgrade on its right side.
     * @return The turtle stack.
     */
    public static ItemStack turtle(TurtleItem turtle, @Nullable UpgradeData<ITurtleUpgrade> left, @Nullable UpgradeData<ITurtleUpgrade> right) {
        var stack = new ItemStack(turtle);
        stack.set(ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get(), left);
        stack.set(ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get(), right);
        return stack;
    }

    static <T> void forEachRegistry(HolderLookup.Provider registries, ResourceKey<Registry<T>> registry, Consumer<Holder.Reference<T>> consumer) {
        registries.lookup(registry).map(HolderLookup::listElements).orElse(Stream.empty()).forEach(consumer);
    }
}
