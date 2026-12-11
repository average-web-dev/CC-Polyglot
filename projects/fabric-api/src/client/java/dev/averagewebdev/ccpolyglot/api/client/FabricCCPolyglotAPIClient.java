// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.client;

import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModeller;
import dev.averagewebdev.ccpolyglot.api.turtle.ITurtleUpgrade;
import dev.averagewebdev.ccpolyglot.api.upgrades.UpgradeType;
import dev.averagewebdev.ccpolyglot.impl.client.FabricCCPolyglotAPIClientService;

/**
 * The Fabric-specific entrypoint for CC: Polyglot's client-side API.
 *
 * @see dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI The main API
 */
public final class FabricCCPolyglotAPIClient {
    private FabricCCPolyglotAPIClient() {
    }

    /**
     * Register a {@link TurtleUpgradeModeller} for a class of turtle upgrades.
     * <p>
     * This may be called at any point after registry creation, though it is recommended to call it within your client
     * setup step.
     * <p>
     * This method may be used as a {@link dev.averagewebdev.ccpolyglot.api.client.turtle.RegisterTurtleUpgradeModeller}, for
     * convenient use in multi-loader code.
     *
     * @param type     The turtle upgrade type.
     * @param modeller The upgrade modeller.
     * @param <T>      The type of the turtle upgrade.
     */
    public static <T extends ITurtleUpgrade> void registerTurtleUpgradeModeller(UpgradeType<T> type, TurtleUpgradeModeller<T> modeller) {
        getInstance().registerTurtleUpgradeModeller(type, modeller);
    }

    private static FabricCCPolyglotAPIClientService getInstance() {
        return FabricCCPolyglotAPIClientService.get();
    }
}
