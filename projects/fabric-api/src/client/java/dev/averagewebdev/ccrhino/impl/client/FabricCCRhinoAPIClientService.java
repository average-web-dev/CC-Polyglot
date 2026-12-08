// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl.client;

import dev.averagewebdev.ccrhino.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccrhino.api.upgrades.UpgradeType;
import dev.averagewebdev.ccrhino.impl.Services;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.Nullable;

/**
 * Backing interface for CC's client-side API.
 * <p>
 * Do <strong>NOT</strong> directly reference this class. It exists for internal use by the API.
 */
@ApiStatus.Internal
public interface FabricCCRhinoAPIClientService {
    static FabricCCRhinoAPIClientService get() {
        var instance = Instance.INSTANCE;
        return instance == null ? Services.raise(FabricCCRhinoAPIClientService.class, Instance.ERROR) : instance;
    }

    <T extends ITurtleUpgrade> void registerTurtleUpgradeModeller(UpgradeType<T> type, TurtleUpgradeModeller<T> modeller);

    final class Instance {
        static final @Nullable FabricCCRhinoAPIClientService INSTANCE;
        static final @Nullable Throwable ERROR;

        static {
            var helper = Services.tryLoad(FabricCCRhinoAPIClientService.class);
            INSTANCE = helper.instance();
            ERROR = helper.error();
        }

        private Instance() {
        }
    }
}
