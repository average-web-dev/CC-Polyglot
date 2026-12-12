// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client;

import com.mojang.blaze3d.audio.Channel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.averagewebdev.ccpolyglot.client.pocket.ClientPocketComputers;
import dev.averagewebdev.ccpolyglot.client.render.*;
import dev.averagewebdev.ccpolyglot.client.render.monitor.MonitorHighlightRenderer;
import dev.averagewebdev.ccpolyglot.client.render.monitor.MonitorRenderState;
import dev.averagewebdev.ccpolyglot.client.sound.SpeakerManager;
import dev.averagewebdev.ccpolyglot.shared.CommonHooks;
import dev.averagewebdev.ccpolyglot.shared.ModRegistry;
import dev.averagewebdev.ccpolyglot.shared.media.items.PrintoutItem;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableBlock;
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableModemVariant;
<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.shared.peripheral.monitor.MonitorBlockEntity;
=======
import dev.averagewebdev.ccpolyglot.shared.peripheral.modem.wired.CableShapes;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import dev.averagewebdev.ccpolyglot.shared.pocket.items.PocketComputerItem;
import dev.averagewebdev.ccpolyglot.shared.util.PauseAwareTimer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.ItemFrameRenderState;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jspecify.annotations.Nullable;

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

    public static BlockOutlineRenderer.@Nullable Renderer drawHighlight(Camera camera, BlockHitResult hit) {
        var cable = CableHighlightRenderer.drawHighlight(camera, hit);
        if (cable != null) return cable;

        var monitor = MonitorHighlightRenderer.drawHighlight(camera, hit);
        if (monitor != null) return monitor;

        return null;
    }

    public static boolean onRenderHeldItem(
        PoseStack transform, SubmitNodeCollector collector, int lightTexture, InteractionHand hand,
        float pitch, float equipProgress, float swingProgress, ItemStack stack
    ) {
        if (stack.getItem() instanceof PocketComputerItem) {
            PocketItemRenderer.INSTANCE.renderItemFirstPerson(transform, collector, lightTexture, hand, pitch, equipProgress, swingProgress, stack);
            return true;
        }
        if (stack.getItem() instanceof PrintoutItem) {
            PrintoutItemRenderer.INSTANCE.renderItemFirstPerson(transform, collector, lightTexture, hand, pitch, equipProgress, swingProgress, stack);
            return true;
        }

        return false;
    }

    public static boolean onRenderItemFrame(PoseStack transform, SubmitNodeCollector render, ItemFrameRenderState frame, ExtendedItemFrameRenderState state) {
        if (state.printoutData != null) {
            transform.mulPose(Axis.ZP.rotationDegrees(frame.rotation * 360.0f / 8.0f));
            PrintoutItemRenderer.onRenderInFrame(transform, render, frame, state.printoutData, state.isBook);
            return true;
        }

        return false;
    }

    public static void onPlayStreaming(SoundEngine engine, Channel channel, AudioStream stream) {
        SpeakerManager.onPlayStreaming(engine, channel, stream);
    }

<<<<<<< HEAD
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
            addTurtleUpgrade(addText, turtle, TurtleSide.LEFT);
            addTurtleUpgrade(addText, turtle, TurtleSide.RIGHT);
        }
    }

    private static void addTurtleUpgrade(Consumer<String> out, TurtleBlockEntity turtle, TurtleSide side) {
        var upgrade = turtle.getAccess().getUpgradeWithData(side);
        if (upgrade != null) out.accept(String.format("Upgrade[%s]: %s", side, upgrade.holder().key().location()));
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
=======
    public static BlockState getBlockBreakingState(BlockState state, BlockPos pos) {
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        // Only apply to cables which have both a cable and modem
        if (state.getBlock() != ModRegistry.Blocks.CABLE.get()
            || !state.getValue(CableBlock.CABLE)
            || state.getValue(CableBlock.MODEM) == CableModemVariant.None
        ) {
            return state;
        }

        var hit = Minecraft.getInstance().hitResult;
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) return state;
        var hitPos = ((BlockHitResult) hit).getBlockPos();

        if (!hitPos.equals(pos)) return state;

        return switch (CableBlock.getCablePart(state, pos, hit)) {
            case MODEM ->
                state.getBlock().defaultBlockState().setValue(CableBlock.MODEM, state.getValue(CableBlock.MODEM));
            case CABLE -> state.setValue(CableBlock.MODEM, CableModemVariant.None);
            case UNKNOWN -> null;
        };
    }
}
