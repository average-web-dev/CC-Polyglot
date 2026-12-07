// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl;

import dev.averagewebdev.ccrhino.api.detail.DetailRegistry;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import org.jetbrains.annotations.ApiStatus;

/**
 * A Fabric-specific version of {@link CCRhinoAPIService}.
 * <p>
 * Do <strong>NOT</strong> directly reference this class. It exists for internal use by the API.
 */
@ApiStatus.Internal
public interface CCRhinoAPIFabricService extends CCRhinoAPIService {
    static CCRhinoAPIFabricService get() {
        return (CCRhinoAPIFabricService) CCRhinoAPIService.get();
    }

    DetailRegistry<StorageView<FluidVariant>> getFluidDetailRegistry();
}
