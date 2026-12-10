// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api;

import dev.averagewebdev.ccpolyglot.api.scripting.GenericSource;
import dev.averagewebdev.ccpolyglot.impl.CCPolyglotAPIForgeService;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.capabilities.BlockCapability;

/**
 * The forge-specific entrypoint for CC: Polyglot's API.
 */
public final class ForgeCCPolyglotAPI {
    private ForgeCCPolyglotAPI() {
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

    private static CCPolyglotAPIForgeService getInstance() {
        return CCPolyglotAPIForgeService.get();
    }
}
