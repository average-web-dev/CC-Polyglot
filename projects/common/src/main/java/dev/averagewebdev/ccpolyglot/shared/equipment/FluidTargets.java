// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.equipment;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.platform.FluidContainer;
import dev.averagewebdev.ccpolyglot.shared.platform.PlatformHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * Pumping fluid from a block into an equipped tank and pouring it back, for every carrier: the turtle at the block in
 * front, above or below, the pocket computer at the block its player looks at. A tank or cauldron there exchanges
 * fluid; otherwise the world gives or takes a whole bucket, following a bucket's rules.
 */
public final class FluidTargets {
    /**
     * The error codes of a carrier.
     *
     * @param noSpace    The receiving side is full or holds another fluid.
     * @param obstructed The fluid cannot be placed there.
     */
    public record Codes(String noSpace, String obstructed) {
    }

    private FluidTargets() {
    }

    /**
     * Pump fluid from a block into the tank.
     *
     * @param tank   The tank.
     * @param max    The most to pump.
     * @param level  The level.
     * @param pos    The block.
     * @param side   The side of the block it is pumped from.
     * @param player Who pumps (the carrier's player, or the player themself).
     * @param codes  The carrier's error codes.
     * @return The amount pumped.
     * @throws ScriptException If the tank has no room for the fluid.
     */
    public static int pump(
        FluidContainer tank, long max, ServerLevel level, BlockPos pos, Direction side, Player player, Codes codes
    ) throws ScriptException {
        if (max == 0) return 0;

        var storage = PlatformHelper.get().getFluidContainer(level, pos, side);
        if (storage != null) return transfer(storage, tank, null, max, codes);

        var state = level.getBlockState(pos);
        var fluidState = state.getFluidState();
        if (!fluidState.isSource() || !(state.getBlock() instanceof BucketPickup pickup) || max < FluidContainer.BUCKET) {
            return 0;
        }

        var fluid = fluidState.getType();
        if (tank.insert(fluid, FluidContainer.BUCKET, true) < FluidContainer.BUCKET) throw noSpace(codes);
        if (pickup.pickupBlock(player, level, pos, state).isEmpty()) return 0;

        tank.insert(fluid, FluidContainer.BUCKET, false);
        pickup.getPickupSound().ifPresent(sound -> level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0f, 1.0f));
        level.gameEvent(player, GameEvent.FLUID_PICKUP, pos);
        return FluidContainer.BUCKET;
    }

    /**
     * Pour fluid from the tank into a block.
     *
     * @param tank   The tank.
     * @param fluid  The fluid to pour, or {@code null} for the first the tank holds.
     * @param max    The most to pour.
     * @param level  The level.
     * @param pos    The block.
     * @param side   The side of the block it is poured into.
     * @param hit    Where a player's look hit the block: the fluid then goes into the block hit if it takes it
     *               (waterlogging), else into the block at that side, as from a bucket. {@code null} for the block
     *               itself.
     * @param player Who pours.
     * @param codes  The carrier's error codes.
     * @return The amount poured.
     * @throws ScriptException If the receiver has no room or the fluid cannot be placed there.
     */
    public static int pour(
        FluidContainer tank, @Nullable Fluid fluid, long max, ServerLevel level, BlockPos pos, Direction side,
        @Nullable BlockHitResult hit, Player player, Codes codes
    ) throws ScriptException {
        var contents = first(tank, fluid);
        if (contents.isEmpty() || max == 0) return 0;

        var storage = PlatformHelper.get().getFluidContainer(level, pos, side);
        if (storage != null) return transfer(tank, storage, contents.fluid(), max, codes);

        if (max < FluidContainer.BUCKET || tank.extract(contents.fluid(), FluidContainer.BUCKET, true).amount() < FluidContainer.BUCKET) {
            return 0;
        }

        var target = hit == null || (level.getBlockState(pos).getBlock() instanceof LiquidBlockContainer && contents.fluid() == Fluids.WATER)
            ? pos : pos.relative(side);
        if (!(contents.fluid().getBucket() instanceof BucketItem bucket) || !bucket.emptyContents(player, level, target, hit)) {
            throw error("Cannot place fluid here", codes.obstructed());
        }

        tank.extract(contents.fluid(), FluidContainer.BUCKET, false);
        return FluidContainer.BUCKET;
    }

    /**
     * Move fluid between two containers, failing when there was fluid to move but the receiver took none.
     *
     * @param from  The container to move from.
     * @param to    The container to move to.
     * @param fluid The fluid to move, or {@code null} for any.
     * @param max   The most to move.
     * @param codes The carrier's error codes.
     * @return The amount moved.
     * @throws ScriptException If the receiver took nothing.
     */
    public static int transfer(FluidContainer from, FluidContainer to, @Nullable Fluid fluid, long max, Codes codes) throws ScriptException {
        if (max == 0) return 0;
        var moved = FluidContainer.move(from, to, fluid, max);
        if (moved.isEmpty() && !first(from, fluid).isEmpty()) throw noSpace(codes);
        return (int) moved.amount();
    }

    /**
     * The first fluid a container holds.
     *
     * @param container The container.
     * @param fluid     The fluid to look for, or {@code null} for any.
     * @return Its fluid and amount, {@link FluidContainer.Amount#EMPTY} if it holds none.
     */
    public static FluidContainer.Amount first(FluidContainer container, @Nullable Fluid fluid) {
        for (var tank : container.tanks()) {
            if (!tank.isEmpty() && (fluid == null || tank.fluid() == fluid)) return tank;
        }
        return FluidContainer.Amount.EMPTY;
    }

    /**
     * A script's limit in millibuckets.
     *
     * @param limit The limit, as much as possible if absent.
     * @return The limit.
     * @throws ScriptException If it is negative.
     */
    public static long limit(Optional<Integer> limit) throws ScriptException {
        if (limit.isEmpty()) return Integer.MAX_VALUE;
        if (limit.get() < 0) throw new ScriptException("Limit must be 0 or more");
        return limit.get();
    }

    /**
     * A fluid by its id.
     *
     * @param name The id, {@code "minecraft:lava"}.
     * @return The fluid.
     * @throws ScriptException If there is no such fluid.
     */
    public static Fluid fluidOf(String name) throws ScriptException {
        var id = ResourceLocation.tryParse(name);
        var fluid = id == null ? null : BuiltInRegistries.FLUID.getOptional(id).orElse(null);
        if (fluid == null || fluid == Fluids.EMPTY) throw new ScriptException("Unknown fluid " + name);
        return fluid;
    }

    /**
     * A fluid by its id, if one is given.
     *
     * @param name The id.
     * @return The fluid, or {@code null}.
     * @throws ScriptException If there is no such fluid.
     */
    public static @Nullable Fluid fluidOf(Optional<String> name) throws ScriptException {
        return name.isPresent() ? fluidOf(name.get()) : null;
    }

    private static ScriptException noSpace(Codes codes) {
        return error("No room for this fluid", codes.noSpace());
    }

    private static ScriptException error(String message, String code) {
        return ScriptError.state(code, message).exception();
    }
}
