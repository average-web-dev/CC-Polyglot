// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

import java.util.function.Consumer;

/**
 * A tank for several fluids at once, only as an item: equipped on a turtle (or a pocket computer) it is a device with a
 * {@code fluid_storage}. Its fluids are the {@link MultiTankContents} component, and the loaders' fluid APIs see it as
 * an item fluid container with a tank per fluid.
 */
public class MultiTankItem extends Item {
    public MultiTankItem(Properties settings) {
        super(settings);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        var contents = MultiTankContents.get(stack);
        if (contents.isEmpty()) {
            tooltip.accept(Component.translatable(getDescriptionId() + ".empty", MultiTankContents.CAPACITY, MultiTankContents.MAX_FLUIDS)
                .withStyle(ChatFormatting.GRAY));
            return;
        }
        for (var fluid : contents.fluids()) {
            tooltip.accept(Component.translatable(getDescriptionId() + ".fluid", TankItem.fluidName(fluid.fluid()), fluid.amount())
                .withStyle(ChatFormatting.GRAY));
        }
        tooltip.accept(Component.translatable(getDescriptionId() + ".total", contents.total(), MultiTankContents.CAPACITY)
            .withStyle(ChatFormatting.GRAY));
    }
}
