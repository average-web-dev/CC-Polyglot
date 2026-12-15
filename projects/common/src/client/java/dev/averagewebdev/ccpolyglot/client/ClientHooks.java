// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.averagewebdev.ccpolyglot.api.turtle.TurtleSide;
import dev.averagewebdev.ccpolyglot.client.network.ClientNetworking;
import dev.averagewebdev.ccpolyglot.client.pocket.ClientPocketComputers;
import dev.averagewebdev.ccpolyglot.client.pocket.PocketActionKeys;
import dev.averagewebdev.ccpolyglot.client.render.CableHighlightRenderer;
import dev.averagewebdev.ccpolyglot.client.render.PocketItemRenderer;
import dev.averagewebdev.ccpolyglot.client.render.PrintoutItemRenderer;
import dev.averagewebdev.ccpolyglot.client.render.monitor.MonitorBlockEntityRenderer;
import dev.averagewebdev.ccpolyglot.client.render.monitor.MonitorHighlightRenderer;
import dev.averagewebdev.ccpolyglot.client.render.monitor.MonitorRenderState;
import dev.averagewebdev.ccpolyglot.client.sound.SpeakerManager;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.media.items.PrintoutItem;
import dev.averagewebdev.ccpolyglot.shared.network.server.PlayerAttackAirServerMessage;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableModemVariant;
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.turtle.blocks.TurtleBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.util.PauseAwareTimer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Event listeners for client-only code.
 * <p>
 * This is the client-only version of {@link CommonHooks}, and so should be where all client-specific event handlers are
 * defined.
 */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void onTick() {
        FrameInfo.onTick();
        PocketActionKeys.tick();
    }

    /**
     * The player left-clicked into the air (#104 P6): tell the server, when they carry a pocket computer that could
     * report it as {@code player_attack}.
     */
    public static void onEmptyLeftClick() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        var inventory = player.getInventory();
        for (var slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).getItem() instanceof PocketComputerItem) {
                ClientNetworking.sendToServer(new PlayerAttackAirServerMessage());
                return;
            }
        }
    }

    public static void onRenderTick() {
        PauseAwareTimer.tick(Minecraft.getInstance().isPaused());
        FrameInfo.onRenderTick();
    }

    public static void onWorldUnload() {
        MonitorRenderState.destroyAll();
        SpeakerManager.reset();
    }

    public static void onDisconnect() {
        ClientPocketComputers.reset();
    }

    public static boolean drawHighlight(PoseStack transform, MultiBufferSource bufferSource, Camera camera, BlockHitResult hit) {
        return CableHighlightRenderer.drawHighlight(transform, bufferSource, camera, hit)
            || MonitorHighlightRenderer.drawHighlight(transform, bufferSource, camera, hit);
    }

    public static boolean onRenderHeldItem(
        PoseStack transform, MultiBufferSource render, int lightTexture, InteractionHand hand,
        float pitch, float equipProgress, float swingProgress, ItemStack stack
    ) {
        if (stack.getItem() instanceof PocketComputerItem) {
            PocketItemRenderer.INSTANCE.renderItemFirstPerson(transform, render, lightTexture, hand, pitch, equipProgress, swingProgress, stack);
            return true;
        }
        if (stack.getItem() instanceof PrintoutItem) {
            PrintoutItemRenderer.INSTANCE.renderItemFirstPerson(transform, render, lightTexture, hand, pitch, equipProgress, swingProgress, stack);
            return true;
        }

        return false;
    }

    public static boolean onRenderItemFrame(PoseStack transform, MultiBufferSource render, ItemFrame frame, ItemStack stack, int light) {
        if (stack.getItem() instanceof PrintoutItem) {
            PrintoutItemRenderer.onRenderInFrame(transform, render, frame, stack, light);
            return true;
        }

        return false;
    }

    public static void onPlayStreaming(SoundEngine engine, Channel channel, AudioStream stream) {
        SpeakerManager.onPlayStreaming(engine, channel, stream);
    }

    /**
     * Add additional information about the currently targeted block to the debug screen.
     *
     * @param addText A callback which adds a single line of text.
     */
    public static void addBlockDebugInfo(Consumer<String> addText) {
        var minecraft = Minecraft.getInstance();
        if (!minecraft.getDebugOverlay().showDebugScreen() || minecraft.level == null) return;
        if (minecraft.hitResult == null || minecraft.hitResult.getType() != HitResult.Type.BLOCK) return;

        var tile = minecraft.level.getBlockEntity(((BlockHitResult) minecraft.hitResult).getBlockPos());

        if (tile instanceof MonitorBlockEntity monitor) {
            addText.accept("");
            addText.accept(
                String.format("Targeted monitor: (%d, %d), %d x %d", monitor.getXIndex(), monitor.getYIndex(), monitor.getWidth(), monitor.getHeight())
            );
        } else if (tile instanceof TurtleBlockEntity turtle) {
            addText.accept("");
            addText.accept("Targeted turtle:");
            addText.accept(String.format("Id: %d", turtle.getComputerID()));
            addTurtleHand(addText, turtle, TurtleSide.LEFT);
            addTurtleHand(addText, turtle, TurtleSide.RIGHT);
        }
    }

    private static void addTurtleHand(Consumer<String> out, TurtleBlockEntity turtle, TurtleSide hand) {
        var item = turtle.getHandItem(hand);
        if (!item.isEmpty()) out.accept(String.format("Hand[%s]: %s", hand, BuiltInRegistries.ITEM.getKey(item.getItem())));
    }

    /**
     * Add additional information about the game to the debug screen.
     *
     * @param addText A callback which adds a single line of text.
     */
    public static void addGameDebugInfo(Consumer<String> addText) {
        if (MonitorBlockEntityRenderer.hasRenderedThisFrame() && Minecraft.getInstance().getDebugOverlay().showDebugScreen()) {
            addText.accept("[CC: Polyglot] Monitor renderer: " + MonitorBlockEntityRenderer.currentRenderer());
        }
    }

    public static @Nullable BlockState getBlockBreakingState(BlockState state, BlockPos pos) {
        // Only apply to cables which have both a cable and modem
        if (state.getBlock() != ModRegistry.Blocks.CABLE.get()
            || !state.getValue(CableBlock.CABLE)
            || state.getValue(CableBlock.MODEM) == CableModemVariant.None
        ) {
            return null;
        }

        var hit = Minecraft.getInstance().hitResult;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return null;
        var hitPos = ((BlockHitResult) hit).getBlockPos();

        if (!hitPos.equals(pos)) return null;

        return switch (CableBlock.getCablePart(state, pos, hit)) {
            case MODEM ->
                state.getBlock().defaultBlockState().setValue(CableBlock.MODEM, state.getValue(CableBlock.MODEM));
            case CABLE -> state.setValue(CableBlock.MODEM, CableModemVariant.None);
            case UNKNOWN -> null;
        };
    }
}
