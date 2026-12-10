// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.gametest.core;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/**
 * A block with a fluid tank and an energy buffer, so the generic {@code fluid_storage} and {@code energy_storage}
 * peripherals can be tested without another mod. Each loader exposes {@link StorageTestBlockEntity} through its own
 * capabilities.
 */
public final class StorageTestBlock extends BaseEntityBlock {
    private static final MapCodec<StorageTestBlock> CODEC = simpleCodec(StorageTestBlock::new);

    public StorageTestBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageTestBlockEntity(pos, state);
    }
}
