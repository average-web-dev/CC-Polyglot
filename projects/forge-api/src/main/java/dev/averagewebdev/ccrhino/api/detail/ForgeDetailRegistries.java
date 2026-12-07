// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.api.detail;

import dev.averagewebdev.ccrhino.impl.CCRhinoAPIForgeService;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * {@link DetailRegistry}s for Forge-specific types.
 */
public class ForgeDetailRegistries {
    /**
     * Provides details for {@link FluidStack}.
     */
    public static final DetailRegistry<FluidStack> FLUID_STACK = CCRhinoAPIForgeService.get().getFluidStackDetailRegistry();
}
