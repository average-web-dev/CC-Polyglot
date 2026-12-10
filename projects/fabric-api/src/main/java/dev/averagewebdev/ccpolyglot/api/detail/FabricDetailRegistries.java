// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.detail;

import dev.averagewebdev.ccpolyglot.impl.CCPolyglotAPIFabricService;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;

/**
 * {@link DetailRegistry}s for Fabric's types.
 *
 * @see VanillaDetailRegistries Detail registries for vanilla types.
 */
public class FabricDetailRegistries {
    /**
     * Detail provider for {@link FluidVariant}s. The basic details' {@code amount} is in millibuckets (the view's
     * droplets divided by 81, rounded down), as on NeoForge.
     */
    public static final DetailRegistry<StorageView<FluidVariant>> FLUID_VARIANT = CCPolyglotAPIFabricService.get().getFluidDetailRegistry();
}
