// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;

public interface ClientPlatformHelper extends dev.averagewebdev.ccpolyglot.impl.client.ClientPlatformHelper {
    static ClientPlatformHelper get() {
        return (ClientPlatformHelper) dev.averagewebdev.ccpolyglot.impl.client.ClientPlatformHelper.get();
    }

    /**
     * Render a {@link BakedModel}, using any loader-specific hooks.
     *
     * @param transform     The current matrix transformation to apply.
     * @param buffers       The current pool of render buffers.
     * @param model         The model to draw.
     * @param lightmapCoord The current packed lightmap coordinate.
     * @param overlayLight  The current overlay light.
     * @param tints         Block colour tints to apply to the model.
     */
    void renderBakedModel(PoseStack transform, MultiBufferSource buffers, BakedModel model, int lightmapCoord, int overlayLight, int @Nullable [] tints);

    /**
     * How a fluid looks in the world: its still texture and its tint there.
     *
     * @param fluid The fluid.
     * @param level The level it is drawn in.
     * @param pos   Where it is drawn.
     * @return The fluid's look, or {@code null} if the loader knows none.
     */
    @Nullable
    FluidLook getFluidLook(Fluid fluid, BlockAndTintGetter level, BlockPos pos);

    /**
     * How a fluid looks.
     *
     * @param sprite The still texture, on the block atlas.
     * @param tint   The tint, as ARGB.
     */
    record FluidLook(TextureAtlasSprite sprite, int tint) {
    }
}
