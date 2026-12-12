// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.platform;

import dev.averagewebdev.ccpolyglot.impl.Services;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

public interface ClientPlatformHelper {
    static ClientPlatformHelper get() {
        var instance = Instance.INSTANCE;
        return instance == null ? Services.raise(ClientPlatformHelper.class, Instance.ERROR) : instance;
    }

    /**
     * Create a new unique {@link ModelKey}.
     *
     * @param name The debug name for this model key.
     * @param <T>  The type of baked model.
     * @return The newly created model key.
     */
    @Contract("_ -> new")
    <T> ModelKey<T> createModelKey(ModelDebugName name);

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

    final class Instance {
        static final @Nullable ClientPlatformHelper INSTANCE;
        static final @Nullable Throwable ERROR;

        static {
            var helper = Services.tryLoad(ClientPlatformHelper.class);
            INSTANCE = helper.instance();
            ERROR = helper.error();
        }

        private Instance() {
        }
    }
}
