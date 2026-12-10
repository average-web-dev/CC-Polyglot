// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.averagewebdev.ccpolyglot.client.platform.ClientPlatformHelper;
import dev.averagewebdev.ccpolyglot.shared.tank.TankBlockEntity;
import dev.averagewebdev.ccpolyglot.shared.turtle.items.TankContents;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * Draws the fluid inside a placed tank, as high as the tank is full. The glass and the copper frame are the block's
 * model.
 */
public class TankBlockEntityRenderer implements BlockEntityRenderer<TankBlockEntity> {
    // Just inside the glass (1.5 to 14.5) and between the copper plates (1 to 15).
    private static final float MIN = 1.6f / 16;
    private static final float MAX = 14.4f / 16;
    private static final float BOTTOM = 1.01f / 16;
    private static final float TOP = 14.99f / 16;

    public TankBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(TankBlockEntity tank, float partialTicks, PoseStack transform, MultiBufferSource buffers, int light, int overlay) {
        var contents = tank.getContents();
        var level = tank.getLevel();
        if (contents.isEmpty() || level == null) return;

        var look = ClientPlatformHelper.get().getFluidLook(contents.fluid(), level, tank.getBlockPos());
        if (look == null) return;

        var top = BOTTOM + (TOP - BOTTOM) * Math.min(1.0f, (float) contents.amount() / TankContents.CAPACITY);
        var face = new Face(buffers.getBuffer(Sheets.translucentCullBlockSheet()), transform.last(), look.sprite(), look.tint(), light);

        face.vertex(MIN, top, MIN, MIN, MIN, 0, 1, 0);
        face.vertex(MIN, top, MAX, MIN, MAX, 0, 1, 0);
        face.vertex(MAX, top, MAX, MAX, MAX, 0, 1, 0);
        face.vertex(MAX, top, MIN, MAX, MIN, 0, 1, 0);

        face.vertex(MAX, top, MIN, 1 - MAX, 1 - top, 0, 0, -1);
        face.vertex(MAX, BOTTOM, MIN, 1 - MAX, 1 - BOTTOM, 0, 0, -1);
        face.vertex(MIN, BOTTOM, MIN, 1 - MIN, 1 - BOTTOM, 0, 0, -1);
        face.vertex(MIN, top, MIN, 1 - MIN, 1 - top, 0, 0, -1);

        face.vertex(MIN, top, MAX, MIN, 1 - top, 0, 0, 1);
        face.vertex(MIN, BOTTOM, MAX, MIN, 1 - BOTTOM, 0, 0, 1);
        face.vertex(MAX, BOTTOM, MAX, MAX, 1 - BOTTOM, 0, 0, 1);
        face.vertex(MAX, top, MAX, MAX, 1 - top, 0, 0, 1);

        face.vertex(MIN, top, MIN, MIN, 1 - top, -1, 0, 0);
        face.vertex(MIN, BOTTOM, MIN, MIN, 1 - BOTTOM, -1, 0, 0);
        face.vertex(MIN, BOTTOM, MAX, MAX, 1 - BOTTOM, -1, 0, 0);
        face.vertex(MIN, top, MAX, MAX, 1 - top, -1, 0, 0);

        face.vertex(MAX, top, MAX, 1 - MAX, 1 - top, 1, 0, 0);
        face.vertex(MAX, BOTTOM, MAX, 1 - MAX, 1 - BOTTOM, 1, 0, 0);
        face.vertex(MAX, BOTTOM, MIN, 1 - MIN, 1 - BOTTOM, 1, 0, 0);
        face.vertex(MAX, top, MIN, 1 - MIN, 1 - top, 1, 0, 0);
    }

    private record Face(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, int tint, int light) {
        void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            buffer.addVertex(pose, x, y, z).setColor(tint).setUv(sprite.getU(u), sprite.getV(v))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }
}
