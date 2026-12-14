// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.integration.emi;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.integration.RecipeModHelpers;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketSide;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.Comparison;
import dev.emi.emi.api.stack.EmiStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiPredicate;

@EmiEntrypoint
public class EMICCPolyglot implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        registry.setDefaultComparison(ModRegistry.Items.TURTLE_NORMAL.get(), turtleComparison);
        registry.setDefaultComparison(ModRegistry.Items.TURTLE_ADVANCED.get(), turtleComparison);

        registry.setDefaultComparison(ModRegistry.Items.POCKET_COMPUTER_NORMAL.get(), pocketComparison);
        registry.setDefaultComparison(ModRegistry.Items.POCKET_COMPUTER_ADVANCED.get(), pocketComparison);

        var registries = Minecraft.getInstance().level.registryAccess();
        for (var stack : RecipeModHelpers.getExtraStacks(registries)) {
            registry.addEmiStack(EmiStack.of(stack));
        }

        // EMI cannot generate recipes for a focused stack (as JEI and REI do), so replace the turtle upgrade recipes
        // (one upgrade on a bare turtle) with one recipe per upgrade which also cycles through the other side.
        registry.removeRecipes(recipe -> recipe.getId() != null && RecipeModHelpers.isTurtleUpgradeRecipe(recipe.getId()));
        var upgrades = RecipeModHelpers.turtleUpgrades(registries);
        for (var turtle : List.of(ModRegistry.Items.TURTLE_NORMAL.get(), ModRegistry.Items.TURTLE_ADVANCED.get())) {
            for (var upgrade : upgrades) registry.addRecipe(TurtleUpgradeEmiRecipe.of(turtle, upgrade, upgrades));
        }
    }

    private static final Comparison turtleComparison = compareStacks((left, right)
        -> TurtleItem.getUpgrade(left, TurtleSide.LEFT) == TurtleItem.getUpgrade(right, TurtleSide.LEFT)
        && TurtleItem.getUpgrade(left, TurtleSide.RIGHT) == TurtleItem.getUpgrade(right, TurtleSide.RIGHT));

    // TODO(#97): temporary second pocket slot.
    private static final Comparison pocketComparison = compareStacks((left, right)
        -> PocketComputerItem.getUpgrade(left) == PocketComputerItem.getUpgrade(right)
        && upgradeOf(PocketSide.BOTTOM.get(left)) == upgradeOf(PocketSide.BOTTOM.get(right)));

    private static @Nullable IPocketUpgrade upgradeOf(@Nullable UpgradeData<IPocketUpgrade> upgrade) {
        return upgrade == null ? null : upgrade.upgrade();
    }

    private static Comparison compareStacks(BiPredicate<ItemStack, ItemStack> test) {
        return Comparison.of((left, right) -> {
            ItemStack leftStack = left.getItemStack(), rightStack = right.getItemStack();
            return leftStack.getItem() == rightStack.getItem() && test.test(leftStack, rightStack);
        });
    }
}
