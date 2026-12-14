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

import java.util.List;
import java.util.Random;

/**
 * Crafting a module into a bare turtle (the item to the left of the turtle), cycling through every item the module
 * takes (the equipment module: a tank, the shulker boxes …); the slots cycle together, as EMI has no recipes generated
 * for a focused stack.
 */
final class TurtleModuleEmiRecipe extends EmiPatternCraftingRecipe {
    private final TurtleItem turtle;
    private final List<UpgradeData<ITurtleUpgrade>> modules;

    private TurtleModuleEmiRecipe(TurtleItem turtle, List<UpgradeData<ITurtleUpgrade>> modules, ResourceLocation id) {
        super(
            List.of(
                EmiIngredient.of(modules.stream().map(x -> EmiStack.of(x.getUpgradeItem())).toList()),
                EmiStack.of(turtle)
            ),
            EmiStack.of(RecipeModHelpers.turtle(turtle, modules.getFirst())), id
        );
        this.turtle = turtle;
        this.modules = modules;
    }

    /**
     * Create the recipe crafting a module into a turtle.
     *
     * @param turtle The turtle item.
     * @param module The module, with its default item.
     * @return The recipe.
     */
    static TurtleModuleEmiRecipe of(TurtleItem turtle, UpgradeData<ITurtleUpgrade> module) {
        var turtleId = BuiltInRegistries.ITEM.getKey(turtle);
        var moduleId = module.holder().key().location();
        var id = ResourceLocation.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, String.format(
            "/%s/%s/%s", turtleId.getPath(), moduleId.getNamespace(), moduleId.getPath()
        ));
        return new TurtleModuleEmiRecipe(turtle, RecipeModHelpers.withEachItem(module), id);
    }

    @Override
    public List<EmiStack> getOutputs() {
        return modules.stream().map(x -> EmiStack.of(RecipeModHelpers.turtle(turtle, x))).toList();
    }

    /** The module shown. Every slot of the recipe draws from a random generator seeded alike, so they pick the same. */
    private UpgradeData<ITurtleUpgrade> pick(Random random) {
        return modules.get(random.nextInt(modules.size()));
    }

    @Override
    public SlotWidget getInputWidget(int slot, int x, int y) {
        return switch (slot) {
            case 0 -> new GeneratedSlotWidget(r -> EmiStack.of(pick(r).getUpgradeItem()), unique, x, y);
            case 1 -> new SlotWidget(EmiStack.of(turtle), x, y);
            default -> new SlotWidget(EmiStack.EMPTY, x, y);
        };
    }

    @Override
    public SlotWidget getOutputWidget(int x, int y) {
        return new GeneratedSlotWidget(r -> EmiStack.of(RecipeModHelpers.turtle(turtle, pick(r))), unique, x, y);
    }
}
