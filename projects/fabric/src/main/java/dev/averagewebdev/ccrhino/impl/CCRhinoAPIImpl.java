// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl;

import com.google.auto.service.AutoService;
import dev.averagewebdev.ccrhino.api.CCRhinoAPI;
import dev.averagewebdev.ccrhino.api.detail.DetailRegistry;
import dev.averagewebdev.ccrhino.api.media.MediaLookup;
import dev.averagewebdev.ccrhino.api.media.MediaProvider;
import dev.averagewebdev.ccrhino.impl.detail.DetailRegistryImpl;
import dev.averagewebdev.ccrhino.shared.details.FluidDetails;
import net.fabricmc.fabric.api.event.registry.FabricRegistryBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

@AutoService(CCRhinoAPIService.class)
public final class CCRhinoAPIImpl extends AbstractCCRhinoAPI implements CCRhinoAPIFabricService {
    private final DetailRegistry<StorageView<FluidVariant>> fluidDetails = new DetailRegistryImpl<>(FluidDetails::fillBasic);

    static {
        // This We create the registries here (rather than in the mod initialiser) to guarantee that they're available
        // when people come to register upgrade types.
        // This is a little nasty (side effects in static constructors and all that!), but seems to be the easiest way.
        FabricRegistryBuilder.createSimple(turtleUpgradeRegistryId).buildAndRegister();
        FabricRegistryBuilder.createSimple(pocketUpgradeRegistryId).buildAndRegister();
    }

    private @Nullable String version;

    @Override
    public String getInstalledVersion() {
        if (version != null) return version;
        return version = FabricLoader.getInstance().getModContainer(CCRhinoAPI.MOD_ID)
            .map(x -> x.getMetadata().getVersion().toString())
            .orElse("unknown");
    }

    @Override
    public DetailRegistry<StorageView<FluidVariant>> getFluidDetailRegistry() {
        return fluidDetails;
    }

    @Override
    public void registerMediaProvider(MediaProvider provider) {
        MediaLookup.get().registerFallback((stack, ctx) -> provider.getMedia(stack));
    }
}
