// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.integration;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.PocketUpgrades;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jspecify.annotations.Nullable;

import java.util.*;

import static dev.averagewebdev.ccpolyglot.shared.integration.RecipeModHelpers.*;

/**
 * Provides dynamic recipe and usage information for upgraded turtle and pocket computers. This is intended to be
 * consumed by our recipe mod plugins (for example JEI).
 *
 * @param <T> The type the recipe mod uses for recipes.
 * @see RecipeModHelpers
 */
public class UpgradeRecipeGenerator<T> {
    private final RecipeFactory<T> recipeFactory;
    private final HolderLookup.Provider registries;

    private @Nullable List<UpgradeData<ITurtleUpgrade>> turtleUpgrades;
    private @Nullable List<UpgradeData<IPocketUpgrade>> pocketUpgrades;

    public UpgradeRecipeGenerator(RecipeFactory<T> recipeFactory, HolderLookup.Provider registries) {
        this.recipeFactory = recipeFactory;
        this.registries = registries;
    }

    private List<UpgradeData<ITurtleUpgrade>> turtleUpgrades() {
        var upgrades = turtleUpgrades;
        return upgrades != null ? upgrades : (turtleUpgrades = RecipeModHelpers.turtleUpgrades(registries));
    }

    private List<UpgradeData<IPocketUpgrade>> pocketUpgrades() {
        var upgrades = pocketUpgrades;
        return upgrades != null ? upgrades : (pocketUpgrades = RecipeModHelpers.pocketUpgrades(registries));
    }

    /**
     * Check if this item is usable as a turtle or pocket computer upgrade. This asks the same question as the crafting
     * recipes, so any item the equipment or generic tool upgrades take counts.
     *
     * @param stack The stack to check.
     * @return Whether the item is an upgrade.
     */
    public boolean isUpgrade(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof TurtleItem || stack.getItem() instanceof PocketComputerItem) {
            return false;
        }

        return TurtleUpgrades.instance().get(registries, stack) != null || PocketUpgrades.instance().get(registries, stack) != null;
    }

    /**
     * Find all usages of the given stack.
     *
     * @param stack The stack to find usages of.
     * @return All upgrade recipes which take the current stack as an input.
     */
    public List<T> findRecipesWithInput(ItemStack stack) {
        if (stack.getItem() instanceof TurtleItem) {
            // Suggest possible upgrades which can be applied to this turtle
            var left = TurtleItem.getUpgradeWithData(stack, TurtleSide.LEFT);
            var right = TurtleItem.getUpgradeWithData(stack, TurtleSide.RIGHT);
            if (left != null && right != null) return List.of();

            List<T> recipes = new ArrayList<>();
            var ingredient = ItemStackTemplate.fromNonEmptyStack(stack);
            for (var upgrade : turtleUpgrades()) {
                var item = template(upgrade);

                // The turtle is facing towards us, so upgrades on the left are actually crafted on the right.
                if (left == null) recipes.add(turtle(ingredient, item, turtleWith(stack, upgrade, right)));
                if (right == null) recipes.add(turtle(item, ingredient, turtleWith(stack, left, upgrade)));
            }

            return Collections.unmodifiableList(recipes);
        } else if (stack.getItem() instanceof PocketComputerItem) {
            // Suggest possible upgrades which can be applied to this pocket computer
            var back = PocketComputerItem.getUpgradeWithData(stack, PocketSide.BACK);
            var bottom = PocketComputerItem.getUpgradeWithData(stack, PocketSide.BOTTOM);
            if (back != null && bottom != null) return List.of();

            List<T> recipes = new ArrayList<>();
            var ingredient = ItemStackTemplate.fromNonEmptyStack(stack);
            for (var upgrade : pocketUpgrades()) {
                var item = template(upgrade);
                if (back == null) recipes.add(pocket(item, ingredient, pocketWith(stack, upgrade, bottom)));
                if (bottom == null) recipes.add(pocket(ingredient, item, pocketWith(stack, back, upgrade)));
            }

            return Collections.unmodifiableList(recipes);
        } else if (!stack.isEmpty()) {
            // If this item is usable as an upgrade, show it on a turtle and a pocket computer without upgrades, chosen as
            // the crafting recipes choose (TurtleUpgradeRecipe, PocketComputerUpgradeRecipe).
            List<T> recipes = new ArrayList<>(4);

            var turtleUpgrade = TurtleUpgrades.instance().get(registries, stack);
            if (turtleUpgrade != null) {
                var item = template(turtleUpgrade);
                for (var turtle : TURTLES) {
                    // Right upgrade, crafted on the left.
                    recipes.add(turtle(item, new ItemStackTemplate(turtle.get()), ItemStackTemplate.fromNonEmptyStack(RecipeModHelpers.turtle(turtle.get(), null, turtleUpgrade))));
                }
            }

            var pocketUpgrade = PocketUpgrades.instance().get(registries, stack);
            if (pocketUpgrade != null) {
                var item = template(pocketUpgrade);
                for (var pocket : POCKET_COMPUTERS) {
                    recipes.add(pocket(item, new ItemStackTemplate(pocket.get()), pocketWith(new ItemStack(pocket.get()), pocketUpgrade, null)));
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

            var left = TurtleItem.getUpgradeWithData(stack, TurtleSide.LEFT);
            var right = TurtleItem.getUpgradeWithData(stack, TurtleSide.RIGHT);

            // The turtle is facing towards us, so upgrades on the left are actually crafted on the right.
            if (left != null) {
                recipes.add(turtle(
                    turtleWith(stack, null, right),
                    template(left),
                    ItemStackTemplate.fromNonEmptyStack(stack)
                ));
            }

            if (right != null) {
                recipes.add(turtle(
                    template(right),
                    turtleWith(stack, left, null),
                    ItemStackTemplate.fromNonEmptyStack(stack)
                ));
            }

            return Collections.unmodifiableList(recipes);
        } else if (stack.getItem() instanceof PocketComputerItem) {
            List<T> recipes = new ArrayList<>(0);

            var back = PocketComputerItem.getUpgradeWithData(stack, PocketSide.BACK);
            var bottom = PocketComputerItem.getUpgradeWithData(stack, PocketSide.BOTTOM);
            if (back != null) {
                recipes.add(pocket(
                    template(back),
                    pocketWith(stack, null, bottom),
                    ItemStackTemplate.fromNonEmptyStack(stack)
                ));
            }

            if (bottom != null) {
                recipes.add(pocket(
                    pocketWith(stack, back, null),
                    template(bottom),
                    ItemStackTemplate.fromNonEmptyStack(stack)
                ));
            }

            return Collections.unmodifiableList(recipes);
        } else {
            return List.of();
        }
    }

    private static ItemStackTemplate turtleWith(ItemStack stack, @Nullable UpgradeData<ITurtleUpgrade> left, @Nullable UpgradeData<ITurtleUpgrade> right) {
        var newStack = stack.copyWithCount(1);
        newStack.set(ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get(), left);
        newStack.set(ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get(), right);
        return ItemStackTemplate.fromNonEmptyStack(newStack);
    }

    private static ItemStackTemplate pocketWith(ItemStack stack, @Nullable UpgradeData<IPocketUpgrade> back, @Nullable UpgradeData<IPocketUpgrade> bottom) {
        var newStack = stack.copyWithCount(1);
        newStack.set(ModRegistry.DataComponents.BACK_POCKET_UPGRADE.get(), back);
        newStack.set(ModRegistry.DataComponents.BOTTOM_POCKET_UPGRADE.get(), bottom);
        return ItemStackTemplate.fromNonEmptyStack(newStack);
    }

    private T pocket(ItemStackTemplate top, ItemStackTemplate bottom, ItemStackTemplate result) {
        return recipeFactory.create(1, 2, List.of(top, bottom), result);
    }

    private T turtle(ItemStackTemplate left, ItemStackTemplate right, ItemStackTemplate result) {
        return recipeFactory.create(2, 1, List.of(left, right), result);
    }

    private static ItemStackTemplate template(UpgradeData<?> upgrade) {
        return ItemStackTemplate.fromNonEmptyStack(upgrade.getUpgradeItem());
    }

    public interface RecipeFactory<T> {
        T create(int width, int height, List<ItemStackTemplate> ingredients, ItemStackTemplate result);
    }
}
