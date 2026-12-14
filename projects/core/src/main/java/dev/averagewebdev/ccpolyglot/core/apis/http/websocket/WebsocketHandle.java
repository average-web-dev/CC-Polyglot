// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI;
import dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment;
import dev.averagewebdev.ccpolyglot.core.apis.http.options.Options;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static dev.averagewebdev.ccpolyglot.core.apis.IAPIEnvironment.TIMER_EVENT;
import static dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketClient.CLOSE_EVENT;
import static dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketClient.MESSAGE_EVENT;

/**
 * A websocket, which can be used to send and receive messages with a web server.
 *
 * @cc.module http.Websocket
 * @cc-r.property id number
 * @see dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI#websocket On how to open a websocket.
 */
public class WebsocketHandle implements ObjectProperties {
    private static final int NORMAL_CLOSURE = 1000;
    private static final int GOING_AWAY = 1001;
    private static final int MIN_APPLICATION_CODE = 3000;
    private static final int MAX_APPLICATION_CODE = 4999;
    private static final int MAX_REASON_BYTES = 123;

    private static final ThreadLocal<CharsetDecoder> DECODER = ThreadLocal.withInitial(() -> StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPLACE));

    private final IAPIEnvironment environment;
    private final int id;
    private final WebsocketClient websocket;
    private final Map<String, String> responseHeaders;
    private final Options options;

    public WebsocketHandle(IAPIEnvironment environment, int id, WebsocketClient websocket, Map<String, String> responseHeaders, Options options) {
        this.environment = environment;
        this.id = id;
        this.websocket = websocket;
        this.responseHeaders = responseHeaders;
        this.options = options;
    }

    /**
     * The id of this websocket, unique on its computer: the {@code id} the handle returned by {@code websocket()}
     * had, and the first argument of every {@code websocket_*} event of this connection.
     *
     * @return The websocket id.
     */
    public int id() {
        return id;
    }

    @Override
    public Map<String, Object> getScriptProperties() {
        return Map.of("id", id);
    }

    /**
     * Wait for a message from the server.
     *
     * @param timeout The number of seconds to wait if no message is received.
     * @return The received message, or why none arrived: the reason the websocket was closed (as given by the
     * {@code websocket_closed} event) or {@code "Timed out"}.
     * @throws ScriptException If the websocket has been closed.
     * @cc.changed 1.80pr1.13 Added return value indicating whether the message was binary.
     * @cc.changed 1.87.0 Added timeout argument.
     * @cc.changed 1.117.0 Added return value indicating why receiving the message failed.
     * @cc-r.return WebsocketReceiveResult
     */
    @ScriptFunction
    public final MethodResult receive(@Range Optional<Double> timeout) throws ScriptException {
        var queued = websocket.poll();
        if (queued != null) return MethodResult.of(queued);
        checkOpen();
        var timeoutId = timeout.isPresent()
            ? environment.startTimer(Math.round(timeout.get() / 0.05))
            : -1;

        return new ReceiveCallback(environment, timeoutId).pull;
    }

    /**
     * Send a websocket message to the connected server.
     * <p>
     * A string is sent as text and binary data ({@code Uint8Array} or other typed array, {@code DataView},
     * {@code ArrayBuffer}) as it is; {@code binary} picks the frame type (default: binary for binary data, text
     * otherwise). A string sent as a binary frame is encoded as UTF-8; binary data sent as a text frame must be valid
     * UTF-8.
     *
     * @param message The message to send.
     * @param binary  Whether to send it as a binary frame.
     * @throws ScriptException If the message is too large, or is not valid UTF-8 for a text frame.
     * @throws ScriptException If the websocket has been closed.
     * @cc.changed 1.81.0 Added argument for binary mode.
     */
    @ScriptFunction
    public final void send(HTTPAPI.Payload message, Optional<Boolean> binary) throws ScriptException {
        checkOpen();

        var isBytes = message instanceof HTTPAPI.BinaryPayload;
        var bytes = message.bytes();
        if (options.websocketMessage() != 0 && bytes.remaining() > options.websocketMessage()) {
            throw new ScriptException("Message is too large");
        }

        if (binary.orElse(isBytes)) {
            websocket.sendBinary(bytes);
        } else if (message instanceof HTTPAPI.TextPayload(var text)) {
            websocket.sendText(text);
        } else {
            try {
                websocket.sendText(DECODER.get().decode(bytes).toString());
            } catch (CharacterCodingException e) {
                throw new ScriptException("Message is not valid UTF8");
            }
        }
    }

    /**
     * Close this websocket: send a close frame to the server and wait for its answer. Messages can no longer be sent;
     * the {@code websocket_closed} event (with the code the server answered) follows once the server answered, or
     * after 5 seconds with code 1006 if it did not. Closing an already closed websocket does nothing.
     *
     * @param code   The close code: 1000, 1001 (going away), or 3000 to 4999. Without one, the close frame carries no
     *               code.
     * @param reason Why the websocket is closed (at most 123 bytes as UTF-8); only sent with a code.
     * @throws ScriptException If the code or the reason is invalid.
     */
    @ScriptFunction
    public final void close(Optional<Integer> code, Optional<String> reason) throws ScriptException {
        if (code.isPresent()) {
            int value = code.get();
            if (value != NORMAL_CLOSURE && value != GOING_AWAY && (value < MIN_APPLICATION_CODE || value > MAX_APPLICATION_CODE)) {
                throw new ScriptException("Close code must be 1000, 1001, or between 3000 and 4999");
            }
        }
        var reasonText = reason.orElse("");
        if (reasonText.getBytes(StandardCharsets.UTF_8).length > MAX_REASON_BYTES) {
            throw new ScriptException("Close reason must be at most 123 bytes");
        }

        websocket.close(code.orElse(-1), reasonText);
    }

    /**
     * Get an object containing the headers from the handshake response, in a format similar to that required by
     * {@link HTTPAPI#request}. If multiple headers are sent with the same name, they will be combined with a comma.
     *
     * @return The response's headers, as [name, value] pairs (what {@code new Headers()} takes).
     * @cc-r.return [string, string][]
     * @since 1.117.0
     */
    @ScriptFunction
    public final String[][] getResponseHeaders() {
        var pairs = new String[responseHeaders.size()][];
        var i = 0;
        for (var entry : responseHeaders.entrySet()) pairs[i++] = new String[]{ entry.getKey(), entry.getValue() };
        return pairs;
    }

    /**
     * The oldest received message kept for this connection, without waiting: for connections opened with the
     * {@code queue} option (Lua's {@code websocket/async} waits for the events and then takes the message here).
     *
     * @return The message, or nothing if none is kept.
     */
    @ScriptFunction
    public final @Nullable WebsocketReceiveResult tryReceive() {
        return websocket.poll();
    }

    /**
     * How the connection ended.
     *
     * @param code   The close code, absent if the connection was lost without one.
     * @param reason The close reason, or why the connection was lost.
     * @cc-r.interface
     */
    public record WebsocketCloseStatus(@Nullable Integer code, @Nullable String reason) {
    }

    /**
     * How the connection ended: what its {@code websocket_closed} event says. Messages kept for {@code receive()}
     * may still be there.
     *
     * @return The close code and reason, or nothing while the connection is open.
     */
    @ScriptFunction
    public final @Nullable WebsocketCloseStatus getCloseStatus() {
        return websocket.closeStatus();
    }

    private void checkOpen() throws ScriptException {
        if (websocket.isClosed()) throw new ScriptException(WebsocketClient.CLOSED_ERROR);
    }

    private final class ReceiveCallback implements ICallback {
        final MethodResult pull = MethodResult.pullEvent(null, this);
        private final IAPIEnvironment environment;
        private final int timeoutId;

        ReceiveCallback(IAPIEnvironment environment, int timeoutId) {
            this.timeoutId = timeoutId;
            this.environment = environment;
        }

        @Override
        public MethodResult resume(@Nullable Object[] event) {
            // Events are matched by id: two connections to one URL do not see each other's messages.
            if (event.length >= 4 && Objects.equals(event[0], MESSAGE_EVENT) && isOurs(event[1])) {
                environment.cancelTimer(timeoutId);
                // A queueing connection keeps the message too: take it from there, so it is not received twice.
                var queued = websocket.queuesMessages() ? websocket.poll() : null;
                return MethodResult.of(queued != null ? queued : WebsocketReceiveResult.message(event[3], event.length > 4 && Boolean.TRUE.equals(event[4])));
            } else if (event.length >= 3 && Objects.equals(event[0], CLOSE_EVENT) && isOurs(event[1]) && websocket.isClosed()) {
                // If the socket is closed abort.
                environment.cancelTimer(timeoutId);
                return MethodResult.of(WebsocketReceiveResult.fail(event.length > 3 && event[3] instanceof String reason ? reason : "Connection closed"));
            } else if (event.length >= 2 && timeoutId != -1 && Objects.equals(event[0], TIMER_EVENT)
                && event[1] instanceof Number id && id.intValue() == timeoutId) {
                // If we received a matching timer event then abort.
                return MethodResult.of(WebsocketReceiveResult.fail("Timed out"));
            }

            return pull;
        }

        private boolean isOurs(@Nullable Object eventId) {
            return eventId instanceof Number number && number.intValue() == id;
        }
    }
}
