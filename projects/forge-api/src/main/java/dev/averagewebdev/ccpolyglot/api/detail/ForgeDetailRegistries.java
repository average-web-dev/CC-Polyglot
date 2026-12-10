// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.detail;

import dev.averagewebdev.ccpolyglot.impl.CCPolyglotAPIForgeService;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * {@link DetailRegistry}s for Forge-specific types.
 */
public class ForgeDetailRegistries {
    /**
     * Provides details for {@link FluidStack}.
     */
    public static final DetailRegistry<FluidStack> FLUID_STACK = CCPolyglotAPIForgeService.get().getFluidStackDetailRegistry();
}
