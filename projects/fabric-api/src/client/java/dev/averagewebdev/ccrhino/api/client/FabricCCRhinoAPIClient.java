// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.api.client;

import dev.averagewebdev.ccrhino.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccrhino.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccrhino.api.upgrades.UpgradeType;
import dev.averagewebdev.ccrhino.impl.client.FabricCCRhinoAPIClientService;

/**
 * The Fabric-specific entrypoint for CC: Rhino's client-side API.
 *
 * @see dev.averagewebdev.ccrhino.api.CCRhinoAPI The main API
 */
public final class FabricCCRhinoAPIClient {
    private FabricCCRhinoAPIClient() {
    }

    /**
     * Register a {@link TurtleUpgradeModeller} for a class of turtle upgrades.
     * <p>
     * This may be called at any point after registry creation, though it is recommended to call it within your client
     * setup step.
     * <p>
     * This method may be used as a {@link dev.averagewebdev.ccrhino.api.client.turtle.RegisterTurtleUpgradeModeller}, for
     * convenient use in multi-loader code.
     *
     * @param type     The turtle upgrade type.
     * @param modeller The upgrade modeller.
     * @param <T>      The type of the turtle upgrade.
     */
    public static <T extends ITurtleUpgrade> void registerTurtleUpgradeModeller(UpgradeType<T> type, TurtleUpgradeModeller<T> modeller) {
        getInstance().registerTurtleUpgradeModeller(type, modeller);
    }

    private static FabricCCRhinoAPIClientService getInstance() {
        return FabricCCRhinoAPIClientService.get();
    }
}
