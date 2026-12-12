// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.client;

import com.mojang.serialization.MapCodec;
import dev.averagewebdev.ccpolyglot.api.client.turtle.RegisterTurtleUpgradeModel;
import dev.averagewebdev.ccpolyglot.api.client.turtle.TurtleUpgradeModel;
import dev.averagewebdev.ccpolyglot.impl.client.FabricCCPolyglotAPIClientService;
import net.minecraft.resources.Identifier;

/**
 * The Fabric-specific entrypoint for CC: Polyglot's client-side API.
 *
 * @see dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI The main API
 */
public final class FabricCCPolyglotAPIClient {
    private FabricCCPolyglotAPIClient() {
    }

    /**
     * Register a {@link TurtleUpgradeModel} for a class of turtle upgrades.
     * <p>
     * This may be called at any point after registry creation, though it is recommended to call it within your client
     * setup step.
     * <p>
     * This method may be used as a {@link RegisterTurtleUpgradeModel}, for convenient use in multi-loader code.
     *
     * @param id    The id used for this type of upgrade model.
     * @param codec The codec used to read/decode an upgrade model.
     */
    public static void registerTurtleUpgradeModeller(Identifier id, MapCodec<? extends TurtleUpgradeModel.Unbaked> codec) {
        getInstance().registerTurtleUpgradeModeller(id, codec);
    }

    private static FabricCCPolyglotAPIClientService getInstance() {
        return FabricCCPolyglotAPIClientService.get();
    }
}
