// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.recipes;

import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.turtle.core.TurtleModules;
import dev.averagewebdev.ccpolyglot.shared.turtle.hands.TurtleHands;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TurtleItem;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.upgrade.UpgradeDefinition;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Comparator;

/**
 * A turtle with one or two items beside it in a row (#97): an upgrade for turtles goes into the next free upgrade slot,
 * a tool into the first empty hand (the left one first) of a turtle with hands, anything else that is a module into the
 * next free module slot. Upgrades go in first, so that the mechanical hand and a tool can be crafted on together.
 */
public final class TurtleUpgradeRecipe extends CustomRecipe {
    public TurtleUpgradeRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean canCraftInDimensions(int x, int y) {
        return x >= 3 && y >= 1;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registryAccess) {
        return new ItemStack(ModRegistry.Items.TURTLE_NORMAL.get());
    }

    @Override
    public boolean matches(CraftingInput inventory, Level world) {
        return !assemble(inventory, world.registryAccess()).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput inventory, HolderLookup.Provider registryAccess) {
        // Scan the grid for a row containing a turtle and 1 or 2 items
        var leftItem = ItemStack.EMPTY;
        var turtle = ItemStack.EMPTY;
        var rightItem = ItemStack.EMPTY;

        for (var y = 0; y < inventory.height(); y++) {
            if (turtle.isEmpty()) {
                // Search this row for potential turtles
                var finishedRow = false;
                for (var x = 0; x < inventory.width(); x++) {
                    var item = inventory.getItem(x, y);
                    if (!item.isEmpty()) {
                        if (finishedRow) {
                            return ItemStack.EMPTY;
                        }

                        if (item.getItem() instanceof TurtleItem) {
                            // Item is a turtle
                            if (turtle.isEmpty()) {
                                turtle = item;
                            } else {
                                return ItemStack.EMPTY;
                            }
                        } else {
                            // Item is not a turtle
                            if (turtle.isEmpty() && leftItem.isEmpty()) {
                                leftItem = item;
                            } else if (!turtle.isEmpty() && rightItem.isEmpty()) {
                                rightItem = item;
                            } else {
                                return ItemStack.EMPTY;
                            }
                        }
                    } else {
                        // Item is empty
                        if (!leftItem.isEmpty() || !turtle.isEmpty()) {
                            finishedRow = true;
                        }
                    }
                }

                // If we found anything, check we found a turtle too
                if (turtle.isEmpty() && (!leftItem.isEmpty() || !rightItem.isEmpty())) {
                    return ItemStack.EMPTY;
                }
            } else {
                // Turtle is already found, just check this row is empty
                for (var x = 0; x < inventory.width(); x++) {
                    var item = inventory.getItem(x, y);
                    if (!item.isEmpty()) {
                        return ItemStack.EMPTY;
                    }
                }
            }
        }

        // See if we found a turtle + one or more items
        if (turtle.isEmpty() || leftItem.isEmpty() && rightItem.isEmpty()) {
            return ItemStack.EMPTY;
        }

        var items = new ArrayList<ItemStack>(2);
        for (var item : new ItemStack[]{ leftItem, rightItem }) {
            if (!item.isEmpty()) items.add(item);
        }
        items.sort(Comparator.comparing(x -> !isUpgrade(registryAccess, x)));

        var result = turtle;
        for (var item : items) {
            if (isUpgrade(registryAccess, item)) {
                result = TurtleItem.withUpgrade(result, registryAccess, item);
            } else if (TurtleHands.isTool(item) && TurtleItem.hasHands(result)) {
                result = TurtleItem.withHand(result, item);
            } else {
                var module = TurtleModules.moduleOf(registryAccess, item);
                if (module == null) return ItemStack.EMPTY;
                result = TurtleItem.withModule(result, registryAccess, module);
            }
            if (result.isEmpty()) return ItemStack.EMPTY;
        }
        return result;
    }

    private static boolean isUpgrade(HolderLookup.Provider registries, ItemStack item) {
        return UpgradeDefinition.find(registries, item, CarrierKind.TURTLE) != null;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRegistry.RecipeSerializers.TURTLE_UPGRADE.get();
    }
}
