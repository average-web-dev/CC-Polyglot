// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import dev.averagewebdev.ccpolyglot.api.ForgeCCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.api.detail.DetailRegistry;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.ApiStatus;

/**
 * A Forge-specific version of {@link CCPolyglotAPIService}.
 * <p>
 * Do <strong>NOT</strong> directly reference this class. It exists for internal use by the API.
 *
 * @see ForgeCCPolyglotAPI
 */
@ApiStatus.Internal
public interface CCPolyglotAPIForgeService extends CCPolyglotAPIService {
    static CCPolyglotAPIForgeService get() {
        return (CCPolyglotAPIForgeService) CCPolyglotAPIService.get();
    }

    void registerGenericCapability(BlockCapability<?, Direction> capability);

    DetailRegistry<FluidStack> getFluidStackDetailRegistry();
}
