// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import dev.averagewebdev.ccpolyglot.annotations.FabricOverride;
import dev.averagewebdev.ccpolyglot.annotations.ForgeOverride;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.impl.UpgradeManager;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponents;
=======
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlock;
import net.minecraft.core.HolderLookup;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
<<<<<<< HEAD
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.LayeredCauldronBlock;
=======
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import org.jspecify.annotations.Nullable;

import java.util.List;

public class TurtleItem extends BlockItem {
    public TurtleItem(TurtleBlock block, Properties settings) {
        super(block, settings);
    }

    @Override
    public Component getName(ItemStack stack) {
<<<<<<< HEAD
        var baseString = getDescriptionId(stack);
        var left = getUpgradeWithData(stack, TurtleSide.LEFT);
        var right = getUpgradeWithData(stack, TurtleSide.RIGHT);
        if (left != null && right != null) {
            return Component.translatable(baseString + ".upgraded_twice", adjective(right), adjective(left));
        } else if (left != null) {
            return Component.translatable(baseString + ".upgraded", adjective(left));
        } else if (right != null) {
            return Component.translatable(baseString + ".upgraded", adjective(right));
        } else {
            return Component.translatable(baseString);
        }
=======
        return UpgradeManager.getName(getDescriptionId(), getUpgrade(stack, TurtleSide.LEFT), getUpgrade(stack, TurtleSide.RIGHT));
    }

    private static String getCreatorModId(ItemStack stack) {
        return TurtleUpgrades.instance().getOwner(getUpgradeWithData(stack, TurtleSide.LEFT), getUpgradeWithData(stack, TurtleSide.RIGHT));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }

    /** The translation key of the energy line in a turtle's tooltip. */
    public static final String ENERGY_TOOLTIP = "item.cc_polyglot.turtle.energy";

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        var energy = stack.get(ModRegistry.DataComponents.FUEL.get());
        if (energy != null) {
            // An item from before a lower capacity holds more; the turtle is capped to its capacity once placed.
            var capacity = getEnergyCapacity();
            tooltip.add(Component.translatable(ENERGY_TOOLTIP, Math.min(energy, capacity), capacity).withStyle(ChatFormatting.GRAY));
        }
    }

    /**
     * The energy a turtle of this kind holds at most.
     *
     * @return Its capacity, from the server config.
     */
    public int getEnergyCapacity() {
        return getBlock() == ModRegistry.Blocks.TURTLE_ADVANCED.get() ? Config.advancedTurtleEnergieLimit : Config.turtleEnergieLimit;
    }

    private static Component adjective(UpgradeData<ITurtleUpgrade> upgrade) {
        return upgrade.upgrade().getAdjective(upgrade.getUpgradeItem());
    }

    @ForgeOverride
    public String getCreatorModId(HolderLookup.Provider registries, ItemStack stack) {
        return getCreatorModId(stack);
    }

    @FabricOverride
    public String getCreatorNamespace(ItemStack stack) {
        return getCreatorModId(stack);
    }

    public static @Nullable ITurtleUpgrade getUpgrade(ItemStack stack, TurtleSide side) {
        var upgrade = getUpgradeWithData(stack, side);
        return upgrade == null ? null : upgrade.upgrade();
    }

    public static @Nullable UpgradeData<ITurtleUpgrade> getUpgradeWithData(ItemStack stack, TurtleSide side) {
        return stack.get(switch (side) {
            case LEFT -> ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get();
            case RIGHT -> ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get();
        });
    }

    public static @Nullable Identifier getOverlay(ItemStack stack) {
        return stack.get(ModRegistry.DataComponents.OVERLAY.get());
    }
}
