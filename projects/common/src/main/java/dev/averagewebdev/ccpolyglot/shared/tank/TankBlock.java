// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.tank;

import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * A fluid tank, placed. It keeps its fluid when it is broken (the {@code tank_contents} component), takes and gives
 * fluids on every side, fills and empties buckets and tells comparators how full it is.
 */
public class TankBlock extends BaseEntityBlock {
    private static final MapCodec<TankBlock> CODEC = simpleCodec(TankBlock::new);
    private static final VoxelShape SHAPE = box(1, 0, 1, 15, 16, 15);

    public TankBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends TankBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!isFluidContainer(stack)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        return PlatformHelper.get().interactWithFluidBlock(player, hand, level, pos, hit.getDirection())
            ? InteractionResult.CONSUME
            : InteractionResult.TRY_WITH_EMPTY_HAND;
    }

    /**
     * Whether an item holds fluids (a bucket, a tank).
     *
     * @param stack The item.
     * @return Whether it is a fluid container.
     */
    public static boolean isFluidContainer(ItemStack stack) {
        if (stack.isEmpty()) return false;
        var item = stack.copyWithCount(1);
        return PlatformHelper.get().getFluidContainer(new PlatformHelper.ItemReference() {
            @Override
            public ItemStack get() {
                return item;
            }

            @Override
            public void set(ItemStack stack) {
            }
        }) != null;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof TankBlockEntity tank ? tank.getContents().comparatorOutput() : 0;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        var stack = super.getCloneItemStack(level, pos, state, includeData);
        if (level.getBlockEntity(pos) instanceof TankBlockEntity tank) stack.applyComponents(tank.collectComponents());
        return stack;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModRegistry.BlockEntities.TANK.get().create(pos, state);
    }
}
