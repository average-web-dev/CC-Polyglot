// SPDX-FileCopyrightText: 2024 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.data;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import dev.averagewebdev.ccpolyglot.client.turtle.TurtleOverlay;
import net.minecraft.resources.Identifier;

import java.util.function.BiConsumer;

/**
 * Built-in turtle overlays.
 */
final class TurtleOverlays {
    public static final Identifier RAINBOW_FLAG = create("rainbow_flag");
    public static final Identifier TRANS_FLAG = create("trans_flag");

    private static Identifier create(String name) {
        return Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, name);
    }

    private TurtleOverlays() {
    }

    public static void register(BiConsumer<Identifier, TurtleOverlay.Unbaked> registry) {
        registry.accept(RAINBOW_FLAG, new TurtleOverlay.Unbaked(
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_rainbow_overlay"),
            true
        ));

        registry.accept(TRANS_FLAG, new TurtleOverlay.Unbaked(
            Identifier.fromNamespaceAndPath(CCPolyglotAPI.MOD_ID, "block/turtle_trans_overlay"),
            true
        ));
    }
}
