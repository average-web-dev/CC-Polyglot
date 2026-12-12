// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.platform;

import com.google.auto.service.AutoService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

@AutoService(ClientPlatformHelper.class)
public class ClientPlatformHelperImpl implements ClientPlatformHelper {
    @Override
    public <T> ModelKey<T> createModelKey(ModelDebugName name) {
        return new ForgeModelKey<>(new StandaloneModelKey<T>(name));
    }

    @Override
    public FluidLook getFluidLook(Fluid fluid, BlockAndTintGetter level, BlockPos pos) {
        // Modded fluids' models are vanilla's since 26.1 (RegisterFluidModelsEvent).
        var state = fluid.defaultFluidState();
        var model = Minecraft.getInstance().getModelManager().getFluidStateModelSet().get(state);
        var tint = model.fluidTintSource();
        return new FluidLook(model.stillMaterial().sprite(), tint == null ? -1 : tint.colorInWorld(state, state.createLegacyBlock(), level, pos));
    }
}
