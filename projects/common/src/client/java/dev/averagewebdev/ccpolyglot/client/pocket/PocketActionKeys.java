// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.client.pocket;

import com.mojang.blaze3d.platform.InputConstants;
import dev.averagewebdev.ccpolyglot.client.network.ClientNetworking;
import dev.averagewebdev.ccpolyglot.shared.network.server.PocketActionServerMessage;
import dev.averagewebdev.ccpolyglot.shared.pocket.core.PocketActions;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * The "Pocket Action 1" … "4" keys, unbound by default. A press while no screen is open goes to the pocket computers the
 * player carries ({@link PocketActionServerMessage}).
 */
public final class PocketActionKeys {
    private static final List<KeyMapping> KEYS = IntStream.rangeClosed(1, PocketActions.COUNT)
        .mapToObj(action -> new KeyMapping(
            PocketActions.keyName(action), InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), PocketActions.KEY_CATEGORY
        ))
        .toList();

    private PocketActionKeys() {
    }

    public static void register(Consumer<KeyMapping> register) {
        KEYS.forEach(register);
    }

    public static void tick() {
        var minecraft = Minecraft.getInstance();
        var open = minecraft.player == null || minecraft.screen != null;
        for (var i = 0; i < KEYS.size(); i++) {
            while (KEYS.get(i).consumeClick()) {
                if (!open) ClientNetworking.sendToServer(new PocketActionServerMessage(i + 1));
            }
        }
    }
}
