// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.api;

import dev.averagewebdev.ccrhino.api.scripting.GenericSource;
import dev.averagewebdev.ccrhino.impl.CCRhinoAPIForgeService;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;

/**
 * The forge-specific entrypoint for CC: Rhino's API.
 */
public final class ForgeCCRhinoAPI {
    private ForgeCCRhinoAPI() {
    }

    /**
     * Registers a capability that can be used by generic peripherals.
     *
     * @param capability The capability to register.
     * @see GenericSource
     */
    public static void registerGenericCapability(BlockCapability<?, Direction> capability) {
        getInstance().registerGenericCapability(capability);
    }

    private static CCRhinoAPIForgeService getInstance() {
        return CCRhinoAPIForgeService.get();
    }
}
