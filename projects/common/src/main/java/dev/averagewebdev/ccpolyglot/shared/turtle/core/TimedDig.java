// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Digging a block over the ticks it takes to break: a turtle digs 4/3 as fast as a player with the same item (3/4 of
 * the player's time), scaled by the server's {@code dig_speed}, and at least one tick. Players see the cracks grow as
 * when a player breaks the block.
 */
public final class TimedDig implements ActiveCommand {
    /** A turtle digs 4/3 as fast as a player. */
    private static final float TURTLE_SPEED = 4.0f / 3.0f;

    /**
     * The tool swings again after this many ticks, the length of its swing animation. The swings only show the dig:
     * they do not hold the queue (see {@link TurtleBrain#playCosmeticAnimation}).
     */
    private static final int SWING_TICKS = 8;

    /** Ids for the break progress, as vanilla's entity ids would be; negative ones are never an entity's. */
    private static final AtomicInteger BREAKER_IDS = new AtomicInteger();

    private final ITurtleAccess turtle;
    private final ServerLevel level;
    private final BlockPos turtlePosition;
    private final BlockPos position;
    private final Block block;
    private final float perTick;
    private final @Nullable TurtleAnimation swing;
    private final BooleanSupplier holdsItem;
    private final Runnable eachTick;
    private final Supplier<TurtleCommandResult> breakBlock;
    private final int breakerId = BREAKER_IDS.decrementAndGet();

    private float progress;
    private int ticks;
    private int stage = -1;

    private TimedDig(
        ITurtleAccess turtle, BlockPos position, float perTick, @Nullable TurtleAnimation swing, BooleanSupplier holdsItem,
        Runnable eachTick, Supplier<TurtleCommandResult> breakBlock
    ) {
        this.turtle = turtle;
        level = (ServerLevel) turtle.getLevel();
        turtlePosition = turtle.getPosition();
        this.position = position;
        block = level.getBlockState(position).getBlock();
        this.perTick = perTick;
        this.swing = swing;
        this.holdsItem = holdsItem;
        this.eachTick = eachTick;
        this.breakBlock = breakBlock;
    }

    /**
     * How much of a block a turtle breaks per tick with the item its fake player holds.
     *
     * @param player   The turtle's fake player, holding the item.
     * @param level    The level.
     * @param position The block.
     * @return The progress per tick; 1 or more breaks the block at once.
     */
    public static float progressPerTick(TurtlePlayer player, ServerLevel level, BlockPos position) {
        if (Config.turtleDigSpeed <= 0) return Float.POSITIVE_INFINITY;
        return player.destroyProgress(level, position) * TURTLE_SPEED * Config.turtleDigSpeed / 100.0f;
    }

    /**
     * Break a block: at once when the item does it within a tick, else over the following ticks (the command then
     * waits for it).
     *
     * @param turtle     The turtle.
     * @param position   The block.
     * @param perTick    The progress per tick, from {@link #progressPerTick}.
     * @param swing      The animation to repeat while digging, or {@code null}.
     * @param holdsItem  Whether the turtle still holds the item it digs with.
     * @param breakBlock Break the block, once it is time to.
     * @return The command's result, or a placeholder when the dig continues.
     */
    public static TurtleCommandResult dig(
        ITurtleAccess turtle, BlockPos position, float perTick, @Nullable TurtleAnimation swing, BooleanSupplier holdsItem,
        Supplier<TurtleCommandResult> breakBlock
    ) {
        return dig(turtle, position, perTick, swing, holdsItem, () -> {
        }, breakBlock);
    }

    /**
     * Break a block, as {@link #dig(ITurtleAccess, BlockPos, float, TurtleAnimation, BooleanSupplier, Supplier)}, and
     * run {@code eachTick} on every tick of a dig that takes time, before its progress (a tool charging from the
     * turtle).
     *
     * @param turtle     The turtle.
     * @param position   The block.
     * @param perTick    The progress per tick, from {@link #progressPerTick}.
     * @param swing      The animation to repeat while digging, or {@code null}.
     * @param holdsItem  Whether the turtle still holds the item it digs with.
     * @param eachTick   Run on every tick of the dig.
     * @param breakBlock Break the block, once it is time to.
     * @return The command's result, or a placeholder when the dig continues.
     */
    public static TurtleCommandResult dig(
        ITurtleAccess turtle, BlockPos position, float perTick, @Nullable TurtleAnimation swing, BooleanSupplier holdsItem,
        Runnable eachTick, Supplier<TurtleCommandResult> breakBlock
    ) {
        if (perTick >= 1 || !(turtle instanceof TurtleBrain brain)) return breakBlock.get();
        brain.continueOver(new TimedDig(turtle, position, perTick, swing, holdsItem, eachTick, breakBlock));
        return TurtleCommandResult.success();
    }

    /**
     * The swing animation of a side.
     *
     * @param side The side.
     * @return Its animation.
     */
    public static TurtleAnimation swing(TurtleSide side) {
        return side == TurtleSide.LEFT ? TurtleAnimation.SWING_LEFT_TOOL : TurtleAnimation.SWING_RIGHT_TOOL;
    }

    @Override
    public @Nullable TurtleCommandResult tick() {
        if (!turtle.getPosition().equals(turtlePosition)) return stop("The turtle moved");
        // Compare blocks, not states: leaves, crops and furnaces change their state on their own.
        if (level.getBlockState(position).getBlock() != block) return stop("The block changed");
        if (!holdsItem.getAsBoolean()) return stop("The item changed");

        eachTick.run();
        progress += perTick;
        ticks++;
        if (progress >= 1) {
            clearProgress();
            return breakBlock.get();
        }

        var newStage = (int) (progress * 10);
        if (newStage != stage) {
            stage = newStage;
            level.destroyBlockProgress(breakerId, position, stage);
        }
        if (swing != null && ticks % SWING_TICKS == 0 && turtle instanceof TurtleBrain brain) brain.playCosmeticAnimation(swing);
        return null;
    }

    @Override
    public void abort() {
        clearProgress();
    }

    private TurtleCommandResult stop(String reason) {
        clearProgress();
        return TurtleCommandResult.failure(TurtleErrorCodes.INTERRUPTED, reason);
    }

    private void clearProgress() {
        if (stage >= 0) level.destroyBlockProgress(breakerId, position, -1);
        stage = -1;
    }
}
