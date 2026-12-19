// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.upgrade.crafting;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The 3 × 3 crafting grid the crafting upgrade brings (#97 P3), shared by its carriers. Scripts and players put the
 * items of a recipe into it; crafting uses them up there, and the recipe's remainders (an empty bucket) stay in the
 * grid where there is room.
 */
public final class CraftingGrid extends SimpleContainer implements CraftingContainer {
    public static final int WIDTH = 3;
    public static final int HEIGHT = 3;
    public static final int SIZE = WIDTH * HEIGHT;

    public CraftingGrid() {
        super(SIZE);
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    /**
     * The grid's items, as its carrier's item keeps them.
     *
     * @return The contents.
     */
    public ItemContainerContents contents() {
        return isEmpty() ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(getItems());
    }

    /**
     * Replace the grid's items, when the carrier is loaded or placed. Listeners are not told.
     *
     * @param contents The items, as {@link #contents()} gives them.
     */
    public void load(ItemContainerContents contents) {
        var items = getItems();
        Collections.fill(items, ItemStack.EMPTY);
        contents.copyInto(items);
    }

    /**
     * The recipe the grid's items make.
     *
     * @param level The level.
     * @return The recipe, or {@code null} if none matches.
     */
    public @Nullable RecipeHolder<CraftingRecipe> findRecipe(Level level) {
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, asCraftInput(), level).orElse(null);
    }

    /**
     * Craft with the grid's items, as often as the recipe still matches.
     *
     * @param level    The level.
     * @param maxCount The most crafts; {@code 0} only checks that a recipe matches.
     * @return The results, and remainders that found no room in the grid; {@code null} if no recipe matches.
     */
    public @Nullable List<ItemStack> craft(ServerLevel level, int maxCount) {
        var holder = findRecipe(level);
        if (holder == null) return null;
        if (maxCount == 0) return List.of();

        var recipe = holder.value();
        var results = new ArrayList<ItemStack>();
        for (var i = 0; i < maxCount; i++) {
            var positioned = asPositionedCraftInput();
            var input = positioned.input();
            if (!recipe.matches(input, level)) break;

            var result = recipe.assemble(input, level.registryAccess());
            if (result.isEmpty()) break;
            result.onCraftedBySystem(level);
            results.add(result);

            useUp(positioned, recipe.getRemainingItems(input), results);
        }

        setChanged();
        return Collections.unmodifiableList(results);
    }

    /** Take one of each ingredient and put the remainders where they were, else into the results. */
    private void useUp(CraftingInput.Positioned positioned, List<ItemStack> remainders, List<ItemStack> results) {
        var input = positioned.input();
        for (var y = 0; y < input.height(); y++) {
            for (var x = 0; x < input.width(); x++) {
                var slot = positioned.left() + x + (positioned.top() + y) * WIDTH;
                var existing = getItems().get(slot);
                if (!existing.isEmpty()) {
                    existing.shrink(1);
                    if (existing.isEmpty()) getItems().set(slot, existing = ItemStack.EMPTY);
                }

                var remainder = remainders.get(x + y * input.width());
                if (remainder.isEmpty()) continue;
                if (existing.isEmpty()) {
                    getItems().set(slot, remainder);
                } else if (ItemStack.isSameItemSameComponents(existing, remainder) && existing.getCount() + remainder.getCount() <= existing.getMaxStackSize()) {
                    existing.grow(remainder.getCount());
                } else {
                    results.add(remainder);
                }
            }
        }
    }
}
