// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import com.google.auto.service.AutoService;
import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.detail.DetailRegistry;
import dev.averagewebdev.ccpolyglot.impl.detail.DetailRegistryImpl;
import dev.averagewebdev.ccpolyglot.shared.details.FluidData;
import dev.averagewebdev.ccpolyglot.shared.peripheral.generic.ComponentLookup;
import dev.averagewebdev.ccpolyglot.shared.util.CapabilityUtil;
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

@AutoService(CCPolyglotAPIService.class)
public final class CCPolyglotAPIImpl extends AbstractCCPolyglotAPI implements CCPolyglotAPIForgeService {
<<<<<<< HEAD
    private final DetailRegistry<FluidStack> fluidStackDetails = new DetailRegistryImpl<>(FluidData::basic, FluidData::full);
=======
    private final DetailRegistry<FluidStack> fluidStackDetails = new DetailRegistryImpl<>((m, r, d) -> FluidData.fillBasic(m, d));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)

    private @Nullable String version;

    @Override
    public String getInstalledVersion() {
        if (version != null) return version;
        return version = ModList.get().getModContainerById(CCPolyglotAPI.MOD_ID)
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
