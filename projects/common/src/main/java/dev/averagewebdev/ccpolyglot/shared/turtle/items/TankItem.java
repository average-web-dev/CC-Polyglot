// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.material.Fluid;

import java.util.List;

/**
 * A fluid tank: equipped on a turtle it is a {@code turtle_equipment} device with a {@code fluid_storage}. Its fluid is the {@link TankContents}
 * component, and the loaders' fluid APIs see it as an item fluid container.
 */
public class TankItem extends Item {
    public TankItem(Properties settings) {
        super(settings);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var contents = TankContents.get(stack);
        tooltip.add((contents.isEmpty()
            ? Component.translatable(getDescriptionId() + ".empty", TankContents.CAPACITY)
            : Component.translatable(getDescriptionId() + ".contents", fluidName(contents.fluid()), contents.amount(), TankContents.CAPACITY)
        ).withStyle(ChatFormatting.GRAY));
    }

    /**
     * The name of a fluid. Neither loader's name API is common, the fluid's block ("Water", "Lava") is.
     *
     * @param fluid The fluid.
     * @return Its name.
     */
    public static Component fluidName(Fluid fluid) {
        return fluid.defaultFluidState().createLegacyBlock().getBlock().getName();
    }
}
