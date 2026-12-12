// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.platform;

import com.google.auto.service.AutoService;
<<<<<<< HEAD
import com.mojang.blaze3d.vertex.PoseStack;
import dev.averagewebdev.ccpolyglot.client.model.FoiledModel;
import dev.averagewebdev.ccpolyglot.client.render.ModelRenderer;
import net.fabricmc.fabric.api.client.render.fluid.v1.FluidRenderHandlerRegistry;
import net.fabricmc.fabric.api.renderer.v1.model.ModelHelper;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import org.jspecify.annotations.Nullable;
=======
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.minecraft.client.resources.model.ModelDebugName;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

@AutoService(ClientPlatformHelper.class)
public class ClientPlatformHelperImpl implements ClientPlatformHelper {
    @Override
    public <T> ModelKey<T> createModelKey(ModelDebugName name) {
        return new FabricModelKey<>(ExtraModelKey.create(name::debugName));
    }

    @Override
    public @Nullable FluidLook getFluidLook(Fluid fluid, BlockAndTintGetter level, BlockPos pos) {
        var handler = FluidRenderHandlerRegistry.INSTANCE.get(fluid);
        if (handler == null) return null;
        var state = fluid.defaultFluidState();
        // Fabric's colours have no alpha.
        return new FluidLook(handler.getFluidSprites(level, pos, state)[0], 0xFF000000 | handler.getFluidColor(level, pos, state));
    }
}
