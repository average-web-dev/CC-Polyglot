// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;
import org.jspecify.annotations.Nullable;

/**
 * A fuel that stays in the furnace's fuel slot, like Blood Magic's Lava Crystal (#99). It only burns for a smelting
 * furnace, so a turtle has to ask for the burn time as one does.
 */
public class FuelCrystalItem extends Item {
    public static final int BURN_TIME = 200;

    public FuelCrystalItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getBurnTime(ItemStack stack, @Nullable RecipeType<?> recipeType, FuelValues fuelValues) {
        return recipeType == RecipeType.SMELTING ? BURN_TIME : 0;
    }

    @Override
    public ItemStackTemplate getCraftingRemainder(ItemInstance instance) {
        return switch (instance) {
            case ItemStack stack -> ItemStackTemplate.fromNonEmptyStack(stack.copyWithCount(1));
            case ItemStackTemplate template -> template.withCount(1);
            default -> new ItemStackTemplate(instance.typeHolder().value());
        };
    }
}
