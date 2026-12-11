// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.detail.FabricDetailRegistries;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricFluidContainer;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Detail support for fluids. The amount is in millibuckets, as on NeoForge and in the fluid methods,
 * not in Fabric's droplets.
 *
 * @see FabricDetailRegistries#FLUID_VARIANT
 */
public class FluidDetails {
    public static FluidBasicDetail basic(StorageView<FluidVariant> fluid) {
        return new FluidBasicDetail(
            DetailHelpers.getId(BuiltInRegistries.FLUID, fluid.getResource().getFluid()),
            fluid.getAmount() / FabricFluidContainer.DROPLETS_PER_MB
        );
    }

    public static FluidDetail full(StorageView<FluidVariant> fluid) {
        @SuppressWarnings("deprecation")
        var holder = fluid.getResource().getFluid().builtInRegistryHolder();
        return new FluidDetail(
            DetailHelpers.getId(BuiltInRegistries.FLUID, fluid.getResource().getFluid()),
            fluid.getAmount() / FabricFluidContainer.DROPLETS_PER_MB, DetailHelpers.getTags(holder)
        );
    }
}
