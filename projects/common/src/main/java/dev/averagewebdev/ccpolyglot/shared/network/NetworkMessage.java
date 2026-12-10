// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.network;

import dev.averagewebdev.ccpolyglot.shared.network.client.ClientNetworkContext;
import dev.averagewebdev.ccpolyglot.shared.network.server.ServerNetworkContext;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The base interface for any message which will be sent to the client or server.
 *
 * @param <T> The context under which packets are evaluated.
 * @see ClientNetworkContext
 * @see ServerNetworkContext
 */
public interface NetworkMessage<T> extends CustomPacketPayload {
    /**
     * Handle this {@link NetworkMessage}.
     *
     * @param context The context with which to handle this message
     */
    void handle(T context);
}
