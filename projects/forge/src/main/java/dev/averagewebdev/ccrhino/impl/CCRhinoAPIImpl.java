// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl;

import com.google.auto.service.AutoService;
import dev.averagewebdev.ccrhino.api.CCRhinoAPI;
import dev.averagewebdev.ccrhino.api.detail.DetailRegistry;
import dev.averagewebdev.ccrhino.api.media.MediaProvider;
import dev.averagewebdev.ccrhino.impl.detail.DetailRegistryImpl;
import dev.averagewebdev.ccrhino.shared.details.FluidData;
import dev.averagewebdev.ccrhino.shared.peripheral.generic.ComponentLookup;
import dev.averagewebdev.ccrhino.shared.util.CapabilityUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

@AutoService(CCRhinoAPIService.class)
public final class CCRhinoAPIImpl extends AbstractCCRhinoAPI implements CCRhinoAPIForgeService {
    private final DetailRegistry<FluidStack> fluidStackDetails = new DetailRegistryImpl<>(FluidData::fillBasic);

    private @Nullable String version;

    @Override
    public String getInstalledVersion() {
        if (version != null) return version;
        return version = ModList.get().getModContainerById(CCRhinoAPI.MOD_ID)
            .map(x -> x.getModInfo().getVersion().toString())
            .orElse("unknown");
    }

    @Override
    public void registerGenericCapability(BlockCapability<?, Direction> capability) {
        Objects.requireNonNull(capability, "Capability cannot be null");
        Peripherals.addGenericLookup(new CapabilityLookup<>(capability));
    }

    @Override
    public DetailRegistry<FluidStack> getFluidStackDetailRegistry() {
        return fluidStackDetails;
    }

    @Override
    public void registerMediaProvider(MediaProvider provider) {
        MediaProviders.register(provider);
    }

    /**
     * A {@link ComponentLookup} for {@linkplain BlockCapability capabilities}.
     * <p>
     * This is a record to ensure that adding the same capability multiple times only results in one lookup being
     * present in the resulting list.
     *
     * @param capability The capability to lookup
     * @param <T>        The type of the capability we look up.
     */
    private record CapabilityLookup<T>(BlockCapability<T, Direction> capability) implements ComponentLookup {
        @Nullable
        @Override
        public T find(ServerLevel level, BlockPos pos, BlockState state, BlockEntity blockEntity, Direction side) {
            return CapabilityUtil.getCapability(level, capability, pos, state, blockEntity, side);
        }
    }
}
