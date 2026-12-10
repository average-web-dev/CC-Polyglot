// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.detail.DetailProvider;
import dev.averagewebdev.ccpolyglot.api.detail.FabricDetailRegistries;
import dev.averagewebdev.ccpolyglot.shared.platform.FabricFluidContainer;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.minecraft.core.registries.BuiltInRegistries;

import java.util.Map;

/**
 * {@link DetailProvider} support for fluids. The amount is in millibuckets, as on NeoForge and in the fluid methods,
 * not in Fabric's droplets.
 *
 * @see FabricDetailRegistries#FLUID_VARIANT
 */
public class FluidDetails {
    public static void fillBasic(Map<? super String, Object> data, StorageView<FluidVariant> fluid) {
        data.put("name", DetailHelpers.getId(BuiltInRegistries.FLUID, fluid.getResource().getFluid()));
        data.put("amount", fluid.getAmount() / FabricFluidContainer.DROPLETS_PER_MB);
    }

    public static void fill(Map<? super String, Object> data, StorageView<FluidVariant> fluid) {
        @SuppressWarnings("deprecation")
        var holder = fluid.getResource().getFluid().builtInRegistryHolder();
        data.put("tags", DetailHelpers.getTags(holder));
    }
}
