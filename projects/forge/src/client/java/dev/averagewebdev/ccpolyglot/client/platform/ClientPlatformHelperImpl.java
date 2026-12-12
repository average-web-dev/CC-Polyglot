// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.platform;

import com.google.auto.service.AutoService;
<<<<<<< HEAD
import com.mojang.blaze3d.vertex.PoseStack;
import dev.averagewebdev.ccpolyglot.client.model.FoiledModel;
import dev.averagewebdev.ccpolyglot.client.render.ModelRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jspecify.annotations.Nullable;
=======
import net.minecraft.client.resources.model.ModelDebugName;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

@AutoService(ClientPlatformHelper.class)
public class ClientPlatformHelperImpl implements ClientPlatformHelper {
    @Override
    public <T> ModelKey<T> createModelKey(ModelDebugName name) {
        return new ForgeModelKey<>(new StandaloneModelKey<T>(name));
    }

    @Override
    public FluidLook getFluidLook(Fluid fluid, BlockAndTintGetter level, BlockPos pos) {
        var extensions = IClientFluidTypeExtensions.of(fluid);
        var state = fluid.defaultFluidState();
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(extensions.getStillTexture(state, level, pos));
        return new FluidLook(sprite, extensions.getTintColor(state, level, pos));
    }
}
