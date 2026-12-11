// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.integration.emi;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.shared.integration.RecipeModHelpers;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.emi.emi.api.recipe.EmiPatternCraftingRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.GeneratedSlotWidget;
import dev.emi.emi.api.widget.SlotWidget;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Adding one upgrade to a turtle, on its right side (the item is crafted to the left of the turtle). The turtle cycles
 * through every upgrade on its left side, and none, so one recipe per upgrade covers every two-sided turtle; the slots
 * cycle together, as EMI has no recipes generated for a focused stack.
 */
final class TurtleUpgradeEmiRecipe extends EmiPatternCraftingRecipe {
    private final TurtleItem turtle;
    private final List<@Nullable UpgradeData<ITurtleUpgrade>> lefts;
    private final List<UpgradeData<ITurtleUpgrade>> rights;
    private final List<EmiStack> outputs;

    private TurtleUpgradeEmiRecipe(
        TurtleItem turtle, List<@Nullable UpgradeData<ITurtleUpgrade>> lefts, List<UpgradeData<ITurtleUpgrade>> rights,
        List<EmiStack> outputs, ResourceLocation id
    ) {
        super(
            List.of(
                EmiIngredient.of(rights.stream().map(x -> EmiStack.of(x.getUpgradeItem())).toList()),
                EmiIngredient.of(lefts.stream().map(x -> EmiStack.of(RecipeModHelpers.turtle(turtle, x, null))).toList())
            ),
            outputs.getFirst(), id
        );
        this.turtle = turtle;
        this.lefts = lefts;
        this.rights = rights;
        this.outputs = outputs;
    }

    /**
     * Create the recipe adding an upgrade to a turtle.
     *
     * @param turtle   The turtle item.
     * @param upgrade  The upgrade to add, with its default item.
     * @param upgrades Every turtle upgrade, the ones the turtle may already have on its left side.
     * @return The recipe.
     */
    static TurtleUpgradeEmiRecipe of(TurtleItem turtle, UpgradeData<ITurtleUpgrade> upgrade, List<UpgradeData<ITurtleUpgrade>> upgrades) {
        List<@Nullable UpgradeData<ITurtleUpgrade>> lefts = new ArrayList<>(upgrades.size() + 1);
        lefts.add(null);
        lefts.addAll(upgrades);
        var rights = RecipeModHelpers.withEachItem(upgrade);

        // Every turtle this recipe can make, so that looking up the recipes of any of them finds it.
        List<EmiStack> outputs = new ArrayList<>(lefts.size() * rights.size());
        for (var right : rights) {
            for (var left : lefts) outputs.add(EmiStack.of(RecipeModHelpers.turtle(turtle, left, right)));
        }

        var turtleId = BuiltInRegistries.ITEM.getKey(turtle);
        var upgradeId = upgrade.holder().key().location();
        var id = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, String.format(
            "/%s/%s/%s", turtleId.getPath(), upgradeId.getNamespace(), upgradeId.getPath()
        ));
        return new TurtleUpgradeEmiRecipe(turtle, lefts, rights, outputs, id);
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    /**
     * Pick the turtle and the item shown. Every slot of the recipe draws from a random generator seeded alike, so they
     * pick the same.
     */
    private Pick pick(Random random) {
        var left = lefts.get(random.nextInt(lefts.size()));
        var right = rights.get(random.nextInt(rights.size()));
        return new Pick(left, right);
    }

    @Override
    public SlotWidget getInputWidget(int slot, int x, int y) {
        return switch (slot) {
            case 0 -> new GeneratedSlotWidget(r -> EmiStack.of(pick(r).right().getUpgradeItem()), unique, x, y);
            case 1 -> new GeneratedSlotWidget(r -> EmiStack.of(RecipeModHelpers.turtle(turtle, pick(r).left(), null)), unique, x, y);
            default -> new SlotWidget(EmiStack.EMPTY, x, y);
        };
    }

    @Override
    public SlotWidget getOutputWidget(int x, int y) {
        return new GeneratedSlotWidget(r -> {
            var pick = pick(r);
            return EmiStack.of(RecipeModHelpers.turtle(turtle, pick.left(), pick.right()));
        }, unique, x, y);
    }

    private record Pick(@Nullable UpgradeData<ITurtleUpgrade> left, UpgradeData<ITurtleUpgrade> right) {
    }
}
