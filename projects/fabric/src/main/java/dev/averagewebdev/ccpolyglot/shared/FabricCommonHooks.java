// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared;

import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableBlock;
import dev.averagewebdev.ccpolyglot.shared.pocket.player.PlayerEventHooks;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

public class FabricCommonHooks {
    public static boolean onBlockDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity) {
        return !(state.getBlock() instanceof CableBlock cable) || !cable.onCustomDestroyBlock(state, level, pos, player);
    }

    /**
     * The player events (#104 P6). Registered before our other callbacks, so they see every click; they only watch,
     * and always pass. The callbacks also run on the client, where the player is no {@link ServerPlayer}.
     */
    public static void registerPlayerEvents() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer serverPlayer) PlayerEventHooks.onUseBlock(serverPlayer, hand, hit);
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer serverPlayer) PlayerEventHooks.onUseEntity(serverPlayer, hand, entity);
            return InteractionResult.PASS;
        });
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (player instanceof ServerPlayer serverPlayer) PlayerEventHooks.onUseItem(serverPlayer, hand);
            return InteractionResultHolder.pass(ItemStack.EMPTY);
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) -> {
            if (player instanceof ServerPlayer serverPlayer) PlayerEventHooks.onAttackBlock(serverPlayer, pos, face);
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (player instanceof ServerPlayer serverPlayer) PlayerEventHooks.onAttackEntity(serverPlayer, entity);
            return InteractionResult.PASS;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) ->
            PlayerEventHooks.onDamage(entity, source, damageTaken));
    }
}
