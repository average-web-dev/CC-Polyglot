// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.shared.turtle.core;

import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierTier;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleAccess;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleAnimation;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommand;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleCommandResult;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleErrorCodes;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.computer.core.ComputerFamily;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierAttributeValues;
import dev.averagewebdev.ccpolyglot.shared.upgrade.CarrierKind;
import dev.averagewebdev.ccpolyglot.shared.util.WorldUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;

public class TurtleMoveCommand implements TurtleCommand {
    private final MoveDirection direction;

    public TurtleMoveCommand(MoveDirection direction) {
        this.direction = direction;
    }

    @Override
    public TurtleCommandResult execute(ITurtleAccess turtle) {
        // Get world direction from direction
        var direction = this.direction.toWorldDir(turtle);

        // Check if we can move
        var level = (ServerLevel) turtle.getLevel();
        var oldPosition = turtle.getPosition();
        var newPosition = oldPosition.relative(direction);

        var turtlePlayer = TurtlePlayer.getWithPosition(turtle, oldPosition, direction);
        var canEnterResult = canEnter(turtlePlayer, level, newPosition);
        if (!canEnterResult.isSuccess()) return canEnterResult;

        // Check existing block is air or replaceable.
        var existingState = level.getBlockState(newPosition);
        if (!(WorldUtil.isEmptyBlock(existingState) || existingState.canBeReplaced())) {
            return TurtleCommandResult.failure(TurtleErrorCodes.OBSTRUCTED, "Movement obstructed");
        }

        // Check there isn't an entity in the way.
        var turtleShape = level.getBlockState(oldPosition).getCollisionShape(level, oldPosition)
            .move(newPosition.getX(), newPosition.getY(), newPosition.getZ());
        if (!level.isUnobstructed(null, turtleShape) && !canPushEntities(level, turtleShape.bounds())) {
            return TurtleCommandResult.failure(TurtleErrorCodes.OBSTRUCTED, "Movement obstructed");
        }

        // Check fuel level. Without need_fuel moving is free, and only moving.
        var energyPerMovement = turtle.isEnergyNeeded() ? energyPerMove(turtle) : 0;
        if (turtle.getEnergyLevel() < energyPerMovement) {
            return TurtleCommandResult.failure(TurtleErrorCodes.NO_FUEL, "Out of fuel");
        }

        // Move
        if (!turtle.teleportTo(level, newPosition)) return TurtleCommandResult.failure(TurtleErrorCodes.OBSTRUCTED, "Movement failed");

        // Consume fuel
        turtle.consumeEnergy(energyPerMovement);

        // Animate
        switch (this.direction) {
            case FORWARD -> turtle.playAnimation(TurtleAnimation.MOVE_FORWARD);
            case BACK -> turtle.playAnimation(TurtleAnimation.MOVE_BACK);
            case UP -> turtle.playAnimation(TurtleAnimation.MOVE_UP);
            case DOWN -> turtle.playAnimation(TurtleAnimation.MOVE_DOWN);
        }
        return TurtleCommandResult.success();
    }

    private static TurtleCommandResult canEnter(TurtlePlayer turtlePlayer, ServerLevel world, BlockPos position) {
        if (world.isOutsideBuildHeight(position)) {
            return TurtleCommandResult.failure(TurtleErrorCodes.WORLD_LIMIT, position.getY() < 0 ? "Too low to move" : "Too high to move");
        }
        if (!world.isInWorldBounds(position)) return TurtleCommandResult.failure(TurtleErrorCodes.WORLD_LIMIT, "Cannot leave the world");

        // Check spawn protection
        if (turtlePlayer.isBlockProtected(world, position)) {
            return TurtleCommandResult.failure(TurtleErrorCodes.PROTECTED, "Cannot enter protected area");
        }

        if (!world.isLoaded(position)) return TurtleCommandResult.failure(TurtleErrorCodes.WORLD_LIMIT, "Cannot leave loaded world");
        if (!world.getWorldBorder().isWithinBounds(position)) {
            return TurtleCommandResult.failure(TurtleErrorCodes.WORLD_LIMIT, "Cannot pass the world border");
        }

        return TurtleCommandResult.success();
    }


    /**
     * Determine if all entities in the given bounds can be pushed by the turtle.
     *
     * @param level  The current level.
     * @param bounds The bounding box.
     * @return Whether all entities can be pushed.
     */
    private boolean canPushEntities(Level level, AABB bounds) {
        if (!Config.turtlesCanPush) return false;

        // Check there is space for all the pushable entities to be pushed
        return level.getEntities((Entity) null, bounds, e -> e.isAlive()
            && !e.isSpectator() && e.blocksBuilding && e.getPistonPushReaction() == PushReaction.IGNORE
        ).isEmpty();
    }

    /**
     * The energy a move costs this turtle, from its attributes.
     *
     * @param turtle The turtle.
     * @return The cost in FE.
     */
    private static int energyPerMove(ITurtleAccess turtle) {
        var attributes = turtle instanceof TurtleAccessInternal internal
            ? internal.getAttributes()
            : CarrierAttributeValues.base(CarrierKind.TURTLE, CarrierTier.BASIC);
        return attributes.getInt(ModRegistry.CarrierAttributes.ENERGY_PER_MOVE.get());
    }
}
