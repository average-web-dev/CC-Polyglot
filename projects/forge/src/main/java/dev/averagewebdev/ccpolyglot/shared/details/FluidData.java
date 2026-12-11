// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.fluids.FluidStack;

public class FluidData {
    public static FluidBasicDetail basic(FluidStack stack) {
        return new FluidBasicDetail(DetailHelpers.getId(BuiltInRegistries.FLUID, stack.getFluid()), stack.getAmount());
    }

    public static FluidDetail full(FluidStack stack) {
        // FluidStack doesn't have a getTags method, so we need to use the deprecated builtInRegistryHolder.
        @SuppressWarnings("deprecation")
        var holder = stack.getFluid().builtInRegistryHolder();
        return new FluidDetail(DetailHelpers.getId(BuiltInRegistries.FLUID, stack.getFluid()), stack.getAmount(), DetailHelpers.getTags(holder));
    }
}
