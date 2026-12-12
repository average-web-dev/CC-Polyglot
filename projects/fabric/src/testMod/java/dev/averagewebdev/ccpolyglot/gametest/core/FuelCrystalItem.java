// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

/**
 * A fuel that stays in the furnace's fuel slot, like Blood Magic's Lava Crystal (#99). Its burn time is registered
 * with Fabric's fuel registry.
 */
public class FuelCrystalItem extends Item {
    public static final int BURN_TIME = 200;

    public FuelCrystalItem(Properties properties) {
        super(properties);
    }

    @Override
    public ItemStackTemplate getCraftingRemainder(ItemStack stack) {
        return ItemStackTemplate.fromNonEmptyStack(stack.copyWithCount(1));
    }
}
