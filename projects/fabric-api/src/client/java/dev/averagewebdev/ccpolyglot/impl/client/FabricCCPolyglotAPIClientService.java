// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl.client;

import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModel;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;

/**
 * Backing interface for CC's client-side API.
 * <p>
 * Do <strong>NOT</strong> directly reference this class. It exists for internal use by the API.
 */
@ApiStatus.Internal
public interface FabricCCPolyglotAPIClientService extends CCPolyglotAPIClientService {
    static FabricCCPolyglotAPIClientService get() {
        return (FabricCCPolyglotAPIClientService) CCPolyglotAPIClientService.get();
    }

    void registerTurtleUpgradeModeller(Identifier id, MapCodec<? extends TurtleUpgradeModel.Unbaked> codec);
}
