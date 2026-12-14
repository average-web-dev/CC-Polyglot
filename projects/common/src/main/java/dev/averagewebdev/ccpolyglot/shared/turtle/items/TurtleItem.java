// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.items;

import dev.averagewebdev.ccpolyglot.annotations.FabricOverride;
import dev.averagewebdev.ccpolyglot.annotations.ForgeOverride;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeData;
import dev.averagewebdev.ccpolyglot.impl.TurtleUpgrades;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleEnergyLimits;
import dev.averagewebdev.ccpolyglot.shared.turtle.TurtleOverlay;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.cauldron.CauldronInteraction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import org.jspecify.annotations.Nullable;

import java.util.List;

public class TurtleItem extends BlockItem {
    public TurtleItem(TurtleBlock block, Properties settings) {
        super(block, settings);
    }

    @Override
    public Component getName(ItemStack stack) {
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
        return TurtleEnergyLimits.capacity(getFamily());
    }

    /**
     * The energy a turtle item holds, at most its kind's capacity (an item from before a lower capacity may say more).
     *
     * @param stack The turtle item.
     * @return Its energy in FE.
     */
    public int getEnergy(ItemStack stack) {
        return Math.min(stack.getOrDefault(ModRegistry.DataComponents.FUEL.get(), 0), getEnergyCapacity());
    }

    /**
     * Set the energy a turtle item holds, which the turtle has once placed.
     *
     * @param stack  The turtle item.
     * @param energy Its energy in FE.
     */
    public static void setEnergy(ItemStack stack, int energy) {
        stack.set(ModRegistry.DataComponents.FUEL.get(), energy);
    }

    /**
     * How much energy a turtle item takes in a tick: as much as the placed turtle.
     *
     * @return The rate in FE/t.
     */
    public int getMaxChargeRate() {
        return TurtleEnergyLimits.maxChargeRate(getFamily());
    }

    /**
     * How much energy a turtle item gives out in a tick: as much as the placed turtle.
     *
     * @return The rate in FE/t.
     */
    public int getMaxDischargeRate() {
        return TurtleEnergyLimits.maxDischargeRate(getFamily());
    }

    /**
     * The kind of turtle this item places.
     *
     * @return Its family.
     */
    public ComputerFamily getFamily() {
        return getBlock() == ModRegistry.Blocks.TURTLE_ADVANCED.get() ? ComputerFamily.ADVANCED : ComputerFamily.NORMAL;
    }

    private static Component adjective(UpgradeData<ITurtleUpgrade> upgrade) {
        return upgrade.upgrade().getAdjective(upgrade.getUpgradeItem());
    }

    @ForgeOverride
    public String getCreatorModId(ItemStack stack) {
        // Determine our "creator mod" from the upgrades. We attempt to find the first non-vanilla/non-CC
        // upgrade (starting from the left).

        var left = getUpgradeWithData(stack, TurtleSide.LEFT);
        if (left != null) {
            var mod = TurtleUpgrades.instance().getOwner(left.holder());
            if (!mod.equals(CCPolyglotAPI.MOD_ID)) return mod;
        }

        var right = getUpgradeWithData(stack, TurtleSide.RIGHT);
        if (right != null) {
            var mod = TurtleUpgrades.instance().getOwner(right.holder());
            if (!mod.equals(CCPolyglotAPI.MOD_ID)) return mod;
        }

        return CCPolyglotAPI.MOD_ID;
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
        return stack.get(side == TurtleSide.LEFT ? ModRegistry.DataComponents.LEFT_TURTLE_UPGRADE.get() : ModRegistry.DataComponents.RIGHT_TURTLE_UPGRADE.get());
    }

    public static @Nullable TurtleOverlay getOverlay(ItemStack stack) {
        var overlay = stack.get(ModRegistry.DataComponents.OVERLAY.get());
        return overlay == null ? null : overlay.value();
    }

    public static final CauldronInteraction CAULDRON_INTERACTION = (blockState, level, pos, player, hand, stack) -> {
        if (!stack.has(DataComponents.DYED_COLOR)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide) {
            stack.remove(DataComponents.DYED_COLOR);
            LayeredCauldronBlock.lowerFillLevel(blockState, level, pos);
        }

        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    };
}
