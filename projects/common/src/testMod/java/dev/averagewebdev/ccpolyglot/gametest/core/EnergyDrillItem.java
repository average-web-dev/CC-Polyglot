// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * {@code cctest:energy_drill}, another mod's energy tool for the turtle tests: it mines what a diamond pickaxe mines
 * while it holds at least {@link #ENERGY_PER_BLOCK} FE, and uses that much per block; with less it harvests nothing
 * that needs a tool. It holds {@link #CAPACITY} FE as the loader's item energy (NeoForge: the battery's custom data;
 * Fabric: Tech Reborn Energy), which the loader's test mod reads and writes through {@link #energy}.
 */
public class EnergyDrillItem extends Item {
    public static final int CAPACITY = 10_000;
    public static final int ENERGY_PER_BLOCK = 100;

    /** How the loader keeps an item's energy. */
    public interface Energy {
        int get(ItemStack stack);

        void set(ItemStack stack, int energy);
    }

    /** Set by the loader's test mod. */
    public static Energy energy = new Energy() {
        @Override
        public int get(ItemStack stack) {
            throw new IllegalStateException("No item energy on this loader");
        }

        @Override
        public void set(ItemStack stack, int energy) {
            throw new IllegalStateException("No item energy on this loader");
        }
    };

    public EnergyDrillItem(Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.TOOL, tool()));
    }

    /**
     * Tags bound later, as vanilla's tools do ({@code ToolMaterial.applyToolProperties}): only while items are
     * registered, as the lookup needs a registry that is not frozen.
     */
    private static Tool tool() {
        HolderGetter<Block> blocks = BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.BLOCK);
        return new Tool(List.of(
            Tool.Rule.deniesDrops(blocks.getOrThrow(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)),
            Tool.Rule.minesAndDrops(blocks.getOrThrow(BlockTags.MINEABLE_WITH_PICKAXE), 8.0f)
        ), 1.0f, 0, true);
    }

    private static boolean isCharged(ItemStack stack) {
        return energy.get(stack) >= ENERGY_PER_BLOCK;
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        return isCharged(stack) ? super.getDestroySpeed(stack, state) : 1.0f;
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return isCharged(stack) && super.isCorrectToolForDrops(stack, state);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity miner) {
        if (!level.isClientSide() && state.getDestroySpeed(level, pos) != 0 && isCharged(stack)) {
            energy.set(stack, energy.get(stack) - ENERGY_PER_BLOCK);
        }
        return true;
    }
}
