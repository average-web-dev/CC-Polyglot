// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.pocket.IPocketAccess;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.pocket.apis.PocketAPI;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What the player carrying a pocket computer looks at (#104 P4): the block or entity under their crosshair, found as
 * the client finds it ({@code GameRenderer.pick}), so a program acts on what the player sees. Other players are never
 * a target (they are looked through).
 */
public final class PocketTarget {
    private PocketTarget() {
    }

    /**
     * The pocket computer's brain, from the brain itself or one of its slots.
     *
     * @param pocket The pocket computer.
     * @return Its brain.
     * @throws ScriptException If it is not one of CC: Polyglot's pocket computers.
     */
    public static PocketBrain brain(IPocketAccess pocket) throws ScriptException {
        return switch (pocket) {
            case PocketBrain brain -> brain;
            case PocketBrain.Slot slot -> slot.brain();
            default -> throw new ScriptException("Cannot find the pocket computer");
        };
    }

    /**
     * The player carrying the pocket computer.
     *
     * @param pocket The pocket computer.
     * @return Who carries it, and in which slot.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} on a lectern, dropped, or carried by no living player.
     */
    public static PocketHolder.PlayerHolder holder(IPocketAccess pocket) throws ScriptException {
        if (!(brain(pocket).holder() instanceof PocketHolder.PlayerHolder holder) || !holder.entity().isAlive()) {
            throw ScriptError.state(PocketAPI.NO_PLAYER, "Cannot find player").exception();
        }
        return holder;
    }

    /**
     * The player holding the pocket computer in their main hand or offhand, as acting on the world needs.
     *
     * @param pocket The pocket computer.
     * @return The player.
     * @throws ScriptException {@code ERR_POCKET_NO_PLAYER} as {@link #holder}, {@code ERR_POCKET_NOT_HELD} if it is
     *                         elsewhere in the inventory.
     */
    public static ServerPlayer handHolder(IPocketAccess pocket) throws ScriptException {
        var holder = holder(pocket);
        var player = holder.entity();
        if (holder.slot() != player.getInventory().selected && holder.slot() != Inventory.SLOT_OFFHAND) {
            throw ScriptError.state(PocketAPI.NOT_HELD, "The pocket computer is not in a hand").exception();
        }
        return player;
    }

    /**
     * What the player's crosshair is on, within their reach: as {@code GameRenderer.pick}, without fluids, and
     * skipping other players.
     *
     * @param player The player.
     * @return A block or entity hit, or a miss.
     */
    public static HitResult crosshair(ServerPlayer player) {
        var blockRange = player.blockInteractionRange();
        var entityRange = player.entityInteractionRange();
        var range = Math.max(blockRange, entityRange);
        var rangeSq = range * range;

        var eye = player.getEyePosition();
        var blockHit = player.pick(range, 1.0f, false);
        var blockDistanceSq = blockHit.getLocation().distanceToSqr(eye);
        if (blockHit.getType() != HitResult.Type.MISS) {
            rangeSq = blockDistanceSq;
            range = Math.sqrt(blockDistanceSq);
        }

        var view = player.getViewVector(1.0f);
        var end = eye.add(view.scale(range));
        var bounds = player.getBoundingBox().expandTowards(view.scale(range)).inflate(1.0);
        var entityHit = ProjectileUtil.getEntityHitResult(player, eye, end, bounds, PocketTarget::canTarget, rangeSq);
        return entityHit != null && entityHit.getLocation().distanceToSqr(eye) < blockDistanceSq
            ? inReach(entityHit, eye, entityRange)
            : inReach(blockHit, eye, blockRange);
    }

    /**
     * The block a bucket in the player's hand would act on, unless the crosshair is on an entity (then a bucket would
     * act on that).
     *
     * @param player The player.
     * @param fluid  Which fluids stop the ray: {@code SOURCE_ONLY} as an empty bucket, {@code NONE} as a full one.
     * @return The block hit, or {@code null} for an entity or nothing in reach.
     */
    public static @Nullable BlockHitResult bucketTarget(ServerPlayer player, ClipContext.Fluid fluid) {
        if (crosshair(player).getType() == HitResult.Type.ENTITY) return null;

        var eye = player.getEyePosition();
        var end = eye.add(player.getViewVector(1.0f).scale(player.blockInteractionRange()));
        var hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, fluid, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static boolean canTarget(Entity entity) {
        return !entity.isSpectator() && entity.isPickable() && !(entity instanceof Player);
    }

    private static HitResult inReach(HitResult hit, Vec3 eye, double range) {
        var location = hit.getLocation();
        if (location.closerThan(eye, range)) return hit;
        var direction = Direction.getNearest(location.x - eye.x, location.y - eye.y, location.z - eye.z);
        return BlockHitResult.miss(location, direction, BlockPos.containing(location));
    }
}
