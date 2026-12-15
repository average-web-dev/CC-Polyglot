// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import dev.averagewebdev.ccpolyglot.api.scripting.ICallback;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;

import org.jspecify.annotations.Nullable;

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

    /**
     * How a connection attempt ended, as {@link #await()} gives it.
     *
     * @param websocket The open connection.
     * @param error     Why the connection failed, absent for an open one.
     * @cc-r.interface
     */
    public record WebsocketConnectOutcome(@Nullable WebsocketHandle websocket, @Nullable String error) {
    }

    /**
     * Wait until the connection is open or has failed, blocking the calling process: for languages whose programs
     * wait without events (Lua's {@code websocket.connect}). The connection's event is queued as well.
     * <p>
     * A connection cancelled with {@link #close()} never ends: do not wait for one.
     *
     * @return How the attempt ended.
     * @cc-r.return WebsocketConnectOutcome
     */
    @ScriptFunction
    public final MethodResult await() {
        var done = websocket.connectOutcome();
        return done != null ? MethodResult.of(done) : new AwaitCallback().pull;
    }

    private final class AwaitCallback implements ICallback {
        final MethodResult pull = MethodResult.pullEvent(null, this);

        @Override
        public MethodResult resume(@Nullable Object[] event) {
            var done = websocket.connectOutcome();
            return done != null ? MethodResult.of(done) : pull;
        }
    }
}
