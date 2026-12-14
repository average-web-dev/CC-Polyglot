// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.player;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.shared.config.Config;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PlayerAccessLevel;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketBrain;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketHolder;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketTarget;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Where the player events (#104 P6) come from: the loaders' hooks for clicks and damage call in here, and each pocket
 * computer's tick runs its {@link PlayerWatcher}. Server thread only.
 * <p>
 * An event goes to every running pocket computer in the player's inventory that has the player upgrade and whose
 * holder is that player, unless {@code pocket.player_access} is {@code off}. A pocket computer in a turtle's inventory
 * (whose fake player holds it during an action) has no such holder, so fake players need no check of their own.
 */
public final class PlayerEventHooks {
    private static final Set<ServerPlayer> silenced = Collections.newSetFromMap(new WeakHashMap<>());
    private static final WeakHashMap<ServerPlayer, Clicks> clicks = new WeakHashMap<>();

    private PlayerEventHooks() {
    }

    /** The last tick a click of each kind was reported, so one click gives one event (Q3). */
    private static final class Clicks {
        int mainUse = -1;
        int offUse = -1;
        int attack = -1;
    }

    /** An action that may fail as a script call does. */
    @FunctionalInterface
    public interface Action<T> {
        T run() throws ScriptException;
    }

    /**
     * Run an action that a program did as the player ({@code player.use}): the hooks report nothing meanwhile, as the
     * program knows what it did.
     *
     * @param player The player.
     * @param action The action.
     * @param <T>    The action's result.
     * @return The action's result.
     * @throws ScriptException If the action fails.
     */
    public static <T> T silenced(ServerPlayer player, Action<T> action) throws ScriptException {
        if (!silenced.add(player)) return action.run();
        try {
            return action.run();
        } finally {
            silenced.remove(player);
        }
    }

    // --- Right clicks -------------------------------------------------------------------------------------------

    public static void onUseBlock(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        onUse(player, hand, hit);
    }

    public static void onUseEntity(ServerPlayer player, InteractionHand hand, Entity entity) {
        onUse(player, hand, entityHit(player, entity));
    }

    public static void onUseItem(ServerPlayer player, InteractionHand hand) {
        onUse(player, hand, null);
    }

    private static void onUse(ServerPlayer player, InteractionHand hand, @Nullable HitResult hit) {
        if (!wanted(player)) return;
        // The server sees a click on a block that does nothing again as a click with the item: report the first.
        var seen = clicks.computeIfAbsent(player, p -> new Clicks());
        var tick = tick(player);
        if (hand == InteractionHand.MAIN_HAND) {
            if (seen.mainUse == tick) return;
            seen.mainUse = tick;
        } else {
            if (seen.offUse == tick) return;
            seen.offUse = tick;
        }

        queue(player, () -> {
            var slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : Inventory.SLOT_OFFHAND;
            return new PlayerEvents.PlayerUse(
                hand == InteractionHand.MAIN_HAND ? PlayerEvents.MAIN : PlayerEvents.OFF, slot,
                itemName(player.getItemInHand(hand)), player.isShiftKeyDown(), hit == null ? null : PlayerAccess.target(player, hit)
            );
        });
    }

    // --- Left clicks --------------------------------------------------------------------------------------------

    public static void onAttackBlock(ServerPlayer player, BlockPos pos, Direction face) {
        // The hook only knows the block and its side: the crosshair has the point looked at.
        var crosshair = PocketTarget.crosshair(player);
        var hit = crosshair instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK && block.getBlockPos().equals(pos)
            ? crosshair : new BlockHitResult(Vec3.atCenterOf(pos).relative(face, 0.5), face, pos, false);
        onAttack(player, hit);
    }

    public static void onAttackEntity(ServerPlayer player, Entity entity) {
        onAttack(player, entityHit(player, entity));
    }

    /**
     * The player's client says they left-clicked into the air ({@code PlayerAttackAirServerMessage}). The server checks
     * it: a living player who is no spectator, and nothing in reach under the crosshair.
     *
     * @param player The player.
     */
    public static void onAttackAir(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (PocketTarget.crosshair(player).getType() != HitResult.Type.MISS) return;
        onAttack(player, null);
    }

    private static void onAttack(ServerPlayer player, @Nullable HitResult hit) {
        if (!wanted(player)) return;
        var seen = clicks.computeIfAbsent(player, p -> new Clicks());
        var tick = tick(player);
        if (seen.attack == tick) return;
        seen.attack = tick;

        queue(player, () -> new PlayerEvents.PlayerAttack(
            player.getInventory().selected, itemName(player.getMainHandItem()), player.isShiftKeyDown(),
            hit == null ? null : PlayerAccess.target(player, hit)
        ));
    }

    // --- Damage -------------------------------------------------------------------------------------------------

    public static void onDamage(LivingEntity entity, DamageSource source, float amount) {
        if (!(entity instanceof ServerPlayer player) || !wanted(player)) return;
        queue(player, () -> new PlayerEvents.PlayerDamage(
            amount,
            source.typeHolder().unwrapKey().map(key -> key.location().toString()).orElse(source.getMsgId()),
            source.getEntity() == null ? null : BuiltInRegistries.ENTITY_TYPE.getKey(source.getEntity().getType()).toString(),
            player.getHealth()
        ));
    }

    // --- The watcher --------------------------------------------------------------------------------------------

    /**
     * A pocket computer in a player's inventory ticks: its watcher compares the player with the last tick.
     *
     * @param player The player carrying it.
     * @param brain  The pocket computer.
     */
    public static void watch(ServerPlayer player, PocketBrain brain) {
        var watcher = brain.playerWatcher();
        if (Config.pocketPlayerAccess == PlayerAccessLevel.OFF || !PlayerAccess.hasUpgrade(brain)) {
            watcher.reset();
            return;
        }
        watcher.tick(player, tick(player), brain.computer()::queueEvent);
    }

    // --- Helpers ------------------------------------------------------------------------------------------------

    private static boolean wanted(ServerPlayer player) {
        return Config.pocketPlayerAccess != PlayerAccessLevel.OFF && !silenced.contains(player);
    }

    private static void queue(ServerPlayer player, Supplier<? extends Record> event) {
        Record[] built = { null };
        PocketComputerItem.forEachCarried(player, computer -> {
            var brain = computer.getBrain();
            if (!(brain.holder() instanceof PocketHolder.PlayerHolder holder) || holder.entity() != player) return;
            if (!PlayerAccess.hasUpgrade(brain)) return;
            if (built[0] == null) built[0] = event.get();
            computer.queueEvent(built[0]);
        });
    }

    private static int tick(ServerPlayer player) {
        return player.server.getTickCount();
    }

    private static @Nullable String itemName(ItemStack stack) {
        return stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** The point of an entity the player looks at: where their view enters it, else its middle. */
    private static EntityHitResult entityHit(ServerPlayer player, Entity entity) {
        var eye = player.getEyePosition();
        var reach = player.entityInteractionRange() + 1;
        var end = eye.add(player.getViewVector(1).scale(reach));
        var box = entity.getBoundingBox();
        return new EntityHitResult(entity, box.clip(eye, end).orElse(box.getCenter()));
    }
}
