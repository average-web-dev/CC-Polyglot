// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.platform;

import com.google.auto.service.AutoService;
import net.fabricmc.fabric.api.client.model.loading.v1.ExtraModelKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.Fluid;

@AutoService(ClientPlatformHelper.class)
public class ClientPlatformHelperImpl implements ClientPlatformHelper {
    @Override
    public <T> ModelKey<T> createModelKey(ModelDebugName name) {
        return new FabricModelKey<>(ExtraModelKey.create(name::debugName));
    }

    @Override
    public FluidLook getFluidLook(Fluid fluid, BlockAndTintGetter level, BlockPos pos) {
        // Fabric's fluid models are vanilla's since 26.1 (FluidRenderingRegistry feeds the FluidStateModelSet).
        var state = fluid.defaultFluidState();
        var model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state);
        var tint = model.tintSource();
        return new FluidLook(model.stillMaterial().sprite(), tint == null ? -1 : 0xFF000000 | tint.colorInWorld(state.createLegacyBlock(), level, pos));
    }
}
