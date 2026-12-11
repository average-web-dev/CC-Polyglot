// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;

import java.util.Map;

/**
 * A pending websocket connection, as returned by {@link HTTPAPI#websocket}: it identifies the connection in the
 * {@code websocket_*} events (their first argument is {@link #id()}) and can cancel it. Once the connection is open,
 * the {@code websocket_success} event brings the {@link WebsocketHandle} with the same {@code id}.
 *
 * @cc.module http.WebsocketRequest
 * @cc-r.property id number
 */
public class WebsocketRequestHandle implements ObjectProperties {
    private final Websocket websocket;

    public WebsocketRequestHandle(Websocket websocket) {
        this.websocket = websocket;
    }

    /**
     * The id of this websocket, unique on this computer. It is the first argument of the connection's events.
     *
     * @return The websocket id.
     */
    public int id() {
        return websocket.id();
    }

    @Override
    public Map<String, Object> getScriptProperties() {
        return Map.of("id", id());
    }

    /**
     * Cancel the connection attempt or, once connected, drop the connection at once, without a closing handshake
     * (unlike {@code close()} of the {@code websocket_success} handle). The connection no longer counts towards the
     * limit of open websockets and no {@code websocket_success} / {@code websocket_failure} /
     * {@code websocket_closed} event is queued.
     * <p>
     * If the connection already succeeded or failed, that event is already in the event queue and still arrives.
     */
    @ScriptFunction
    public final void close() {
        websocket.close();
    }
}
