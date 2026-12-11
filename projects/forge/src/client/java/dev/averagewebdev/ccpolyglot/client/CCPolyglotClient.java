// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * The client side of the mod on NeoForge: our configs in NeoForge's config screen (from upstream e458382fe).
 */
@Mod(value = CCPolyglotAPI.MOD_ID, dist = Dist.CLIENT)
public final class CCPolyglotClient {
    public CCPolyglotClient(ModContainer container) {
        // http.rules is a list of tables, which the screen cannot edit: leave it out.
        container.registerExtensionPoint(IConfigScreenFactory.class, (modContainer, screen) -> new ConfigurationScreen(
            modContainer, screen, (context, key, element) -> key.equals("rules") ? null : element
        ));
    }
}
