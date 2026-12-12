// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

import java.util.function.Consumer;

/**
 * A fluid tank: equipped on a turtle it is a {@code turtle_equipment} device with a {@code fluid_storage}, placed it
 * is a {@link dev.averagewebdev.ccpolyglot.shared.tank.TankBlock}. Its fluid is the {@link TankContents} component,
 * and the loaders' fluid APIs see it as an item fluid container.
 */
public class TankItem extends BlockItem {
    public TankItem(Block block, Properties settings) {
        super(block, settings);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        var contents = TankContents.get(stack);
        tooltip.accept((contents.isEmpty()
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
