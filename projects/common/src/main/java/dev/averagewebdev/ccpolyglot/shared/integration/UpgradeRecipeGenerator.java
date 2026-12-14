// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.modules.TurtleModuleContents;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.function.Function;

import static dev.averagewebdev.ccpolyglot.shared.integration.RecipeModHelpers.*;

/**
 * Provides dynamic recipe and usage information for upgraded turtle and pocket computers. This is intended to be
 * consumed by our recipe mod plugins (for example JEI).
 *
 * @param <T> The type the recipe mod uses for recipes.
 * @see RecipeModHelpers
 */
public class UpgradeRecipeGenerator<T> {
    private final Function<ShapedRecipe, T> wrap;
    private final HolderLookup.Provider registries;

    private @Nullable List<UpgradeData<ITurtleUpgrade>> turtleModules;
    private @Nullable List<UpgradeData<IPocketUpgrade>> pocketUpgrades;

    public UpgradeRecipeGenerator(Function<ShapedRecipe, T> wrap, HolderLookup.Provider registries) {
        this.wrap = wrap;
        this.registries = registries;
    }

    private List<UpgradeData<ITurtleUpgrade>> turtleModules() {
        var modules = turtleModules;
        return modules != null ? modules : (turtleModules = RecipeModHelpers.turtleModules(registries));
    }

    private List<UpgradeData<IPocketUpgrade>> pocketUpgrades() {
        var upgrades = pocketUpgrades;
        return upgrades != null ? upgrades : (pocketUpgrades = RecipeModHelpers.pocketUpgrades(registries));
    }

    /**
     * Check if this item is usable as a turtle module or pocket computer upgrade. This asks the same question as the
     * crafting recipes, so any item the equipment upgrade takes counts.
     *
     * @param stack The stack to check.
     * @return Whether the item is an upgrade.
     */
    public boolean isUpgrade(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof TurtleItem || stack.getItem() instanceof PocketComputerItem) {
            return false;
        }

        return TurtleModules.moduleOf(registries, stack) != null || PocketUpgrades.instance().get(registries, stack) != null;
    }

    /**
     * Find all usages of the given stack.
     *
     * @param stack The stack to find usages of.
     * @return All upgrade recipes which take the current stack as an input.
     */
    public List<T> findRecipesWithInput(ItemStack stack) {
        if (stack.getItem() instanceof TurtleItem) {
            // Suggest the modules this turtle may take, crafted on its left.
            List<T> recipes = new ArrayList<>();
            var ingredient = Ingredient.of(stack);
            for (var module : turtleModules()) {
                var result = TurtleItem.withModule(stack, registries, module);
                if (!result.isEmpty()) recipes.add(turtle(Ingredient.of(module.getUpgradeItem()), ingredient, result));
            }

            return Collections.unmodifiableList(recipes);
        } else if (stack.getItem() instanceof PocketComputerItem) {
            // Suggest possible upgrades which can be applied to this pocket computer
            if (PocketComputerItem.getUpgrade(stack) != null) return List.of();

            List<T> recipes = new ArrayList<>();
            var ingredient = Ingredient.of(stack);
            for (var upgrade : pocketUpgrades()) {
                recipes.add(pocket(Ingredient.of(upgrade.getUpgradeItem()), ingredient, pocketWith(stack, upgrade)));
            }

            return Collections.unmodifiableList(recipes);
        } else if (!stack.isEmpty()) {
            // If this item is usable as an upgrade, show it on a turtle and a pocket computer without upgrades, chosen as
            // the crafting recipes choose (TurtleUpgradeRecipe, PocketComputerUpgradeRecipe).
            List<T> recipes = new ArrayList<>(4);

            var module = TurtleModules.moduleOf(registries, stack);
            if (module != null) {
                var item = Ingredient.of(module.getUpgradeItem());
                for (var turtle : TURTLES) {
                    recipes.add(turtle(item, Ingredient.of(new ItemStack(turtle.get())), RecipeModHelpers.turtle(turtle.get(), module)));
                }
            }

            var pocketUpgrade = PocketUpgrades.instance().get(registries, stack);
            if (pocketUpgrade != null) {
                var item = Ingredient.of(pocketUpgrade.getUpgradeItem());
                for (var pocket : POCKET_COMPUTERS) {
                    recipes.add(pocket(item, Ingredient.of(pocket.get()), pocketWith(new ItemStack(pocket.get()), pocketUpgrade)));
                }
            }

            return Collections.unmodifiableList(recipes);
        } else {
            return List.of();
        }
    }

    /**
     * Find all recipes for the given stack.
     *
     * @param stack The stack to find recipes of.
     * @return All upgrade recipes which produce the stack as an output.
     */
    public List<T> findRecipesWithOutput(ItemStack stack) {
        // Find which upgrade this item currently has, and so how we could build it.
        if (stack.getItem() instanceof TurtleItem) {
            List<T> recipes = new ArrayList<>(0);

            // Any module that crafting would have put last, into the first free slot.
            var contents = stack.getOrDefault(ModRegistry.DataComponents.TURTLE_MODULES.get(), TurtleModuleContents.EMPTY);
            for (var entry : contents.modules()) {
                var without = stack.copyWithCount(1);
                without.set(ModRegistry.DataComponents.TURTLE_MODULES.get(), new TurtleModuleContents(
                    contents.modules().stream().filter(x -> x != entry).toList()
                ));
                if (ItemStack.isSameItemSameComponents(TurtleItem.withModule(without, registries, entry.module()), stack)) {
                    recipes.add(turtle(Ingredient.of(entry.module().getUpgradeItem()), Ingredient.of(without), stack));
                }
            }

            return Collections.unmodifiableList(recipes);
        } else if (stack.getItem() instanceof PocketComputerItem) {
            List<T> recipes = new ArrayList<>(0);

            // TODO(#97): temporary second pocket slot: the bottom upgrade was crafted on last.
            var bottom = PocketSide.BOTTOM.get(stack);
            var back = PocketComputerItem.getUpgradeWithData(stack);
            if (bottom != null) {
                var without = stack.copyWithCount(1);
                PocketSide.BOTTOM.set(without, null);
                recipes.add(pocket(Ingredient.of(bottom.getUpgradeItem()), Ingredient.of(without), stack));
            } else if (back != null) {
                recipes.add(pocket(Ingredient.of(back.getUpgradeItem()), Ingredient.of(pocketWith(stack, null)), stack));
            }

            return Collections.unmodifiableList(recipes);
        } else {
            return List.of();
        }
    }

    private static ItemStack pocketWith(ItemStack stack, @Nullable UpgradeData<IPocketUpgrade> back) {
        var newStack = stack.copyWithCount(1);
        newStack.set(ModRegistry.DataComponents.POCKET_UPGRADE.get(), back);
        return newStack;
    }

    private T pocket(Ingredient upgrade, Ingredient pocketComputer, ItemStack result) {
        return wrap.apply(new ShapedRecipe(
            "", CraftingBookCategory.MISC,
            new ShapedRecipePattern(1, 2, NonNullList.of(Ingredient.EMPTY, upgrade, pocketComputer), Optional.empty()),
            result
        ));
    }

    private T turtle(Ingredient left, Ingredient right, ItemStack result) {
        return wrap.apply(new ShapedRecipe(
            "", CraftingBookCategory.MISC,
            new ShapedRecipePattern(2, 1, NonNullList.of(Ingredient.EMPTY, left, right), Optional.empty()),
            result
        ));
    }
}
