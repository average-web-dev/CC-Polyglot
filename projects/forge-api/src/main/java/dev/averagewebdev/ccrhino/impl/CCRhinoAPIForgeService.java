// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl;

import dev.averagewebdev.ccrhino.api.ForgeCCRhinoAPI;
import dev.averagewebdev.ccrhino.api.detail.DetailRegistry;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.ApiStatus;

/**
 * A Forge-specific version of {@link CCRhinoAPIService}.
 * <p>
 * Do <strong>NOT</strong> directly reference this class. It exists for internal use by the API.
 *
 * @see ForgeCCRhinoAPI
 */
@ApiStatus.Internal
public interface CCRhinoAPIForgeService extends CCRhinoAPIService {
    static CCRhinoAPIForgeService get() {
        return (CCRhinoAPIForgeService) CCRhinoAPIService.get();
    }

    void registerGenericCapability(BlockCapability<?, Direction> capability);

    DetailRegistry<FluidStack> getFluidStackDetailRegistry();
}
