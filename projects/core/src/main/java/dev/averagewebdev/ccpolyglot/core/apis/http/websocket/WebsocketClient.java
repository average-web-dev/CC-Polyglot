// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.core.apis.http.HTTPRequestException;
import org.jspecify.annotations.Nullable;

import java.io.Closeable;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;

// TODO: This can probably be removed, as JavaScript can handle SocketChannels directly.

/**
 * A client-side websocket, which can be used to send messages to a remote server.
 * <p>
 * {@link WebsocketHandle} wraps this into a script-facing interface.
 */
public interface WebsocketClient extends Closeable {
    String SUCCESS_EVENT = "websocket_success";
    String FAILURE_EVENT = "websocket_failure";
    String CLOSE_EVENT = "websocket_closed";
    String MESSAGE_EVENT = "websocket_message";

    /** The error thrown when using a websocket that is closed or closing. */
    String CLOSED_ERROR = "attempt to use a closed file";

    /**
     * Determine whether this websocket is closed.
     *
     * @return Whether this websocket is closed.
     */
    boolean isClosed();

    /** Whether received messages are kept for {@link #poll()} (the {@code queue} option). */
    default boolean queuesMessages() {
        return false;
    }

    /** The oldest kept message, or null if there is none or messages are not kept. */
    default @Nullable WebsocketReceiveResult poll() {
        return null;
    }

    /** How the connection ended (set before {@code websocket_closed} is queued), or null while it is open. */
    default WebsocketHandle.@Nullable WebsocketCloseStatus closeStatus() {
        return null;
    }

    /**
     * Close this websocket.
     */
    @Override
    void close();

    /**
     * Start the closing handshake: send a close frame and wait for the server's answer, which queues
     * {@code websocket_closed}. Messages can no longer be sent, but still arrive until then.
     *
     * @param status The close code, or {@code -1} for a close frame without one.
     * @param reason The reason sent with the close code.
     */
    void close(int status, String reason);

    /**
     * Send a text websocket frame.
     *
     * @param message The message to send.
     * @throws ScriptException If the message could not be sent.
     */
    void sendText(String message) throws ScriptException;

    /**
     * Send a binary websocket frame.
     *
     * @param message The message to send.
     * @throws ScriptException If the message could not be sent.
     */
    void sendBinary(ByteBuffer message) throws ScriptException;

    /**
     * Parse an address, ensuring it is a valid websocket URI.
     *
     * @param address The address to parse.
     * @return The parsed URI.
     * @throws HTTPRequestException If the address is not valid.
     */
    static URI parseUri(String address) throws HTTPRequestException {
        URI uri = null;
        try {
            uri = new URI(address);
        } catch (URISyntaxException ignored) {
            // Fall through to the case below
        }

        if (uri == null || uri.getHost() == null) {
            try {
                uri = new URI("ws://" + address);
            } catch (URISyntaxException ignored) {
                // Fall through to the case below
            }
        }

        if (uri == null || uri.getHost() == null) throw new HTTPRequestException("URL malformed");

        var scheme = uri.getScheme();
        if (scheme == null) {
            try {
                uri = new URI("ws://" + uri);
            } catch (URISyntaxException e) {
                throw new HTTPRequestException("URL malformed");
            }
        } else if (!scheme.equalsIgnoreCase("wss") && !scheme.equalsIgnoreCase("ws")) {
            throw new HTTPRequestException("Invalid scheme '" + scheme + "'");
        }

        return uri;
    }
}
