// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.websocket;

import dev.averagewebdev.ccpolyglot.api.scripting.*;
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

import static dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues.checkFinite;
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
    public final MethodResult receive(Optional<Double> timeout) throws ScriptException {
        checkOpen();
        var timeoutId = timeout.isPresent()
            ? environment.startTimer(Math.round(checkFinite(0, timeout.get()) / 0.05))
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
     * @param arguments The message to send, and whether to send it as a binary frame.
     * @throws ScriptException If the message is too large, or is not valid UTF-8 for a text frame.
     * @throws ScriptException If the websocket has been closed.
     * @cc-r.params {@code message: string | ArrayBufferView | ArrayBuffer, binary?: boolean}
     * @cc.changed 1.81.0 Added argument for binary mode.
     */
    @ScriptFunction
    public final void send(IArguments arguments) throws ScriptException {
        checkOpen();

        var isBytes = arguments.get(0) instanceof ByteBuffer;
        var binary = arguments.optBoolean(1).orElse(isBytes);
        var bytes = isBytes
            ? arguments.getBytes(0)
            : ByteBuffer.wrap(arguments.getStringCoerced(0).getBytes(StandardCharsets.UTF_8));
        if (options.websocketMessage() != 0 && bytes.remaining() > options.websocketMessage()) {
            throw new ScriptException("Message is too large");
        }

        if (binary) {
            websocket.sendBinary(bytes);
        } else if (isBytes) {
            try {
                websocket.sendText(DECODER.get().decode(bytes).toString());
            } catch (CharacterCodingException e) {
                throw new ScriptException("Message is not valid UTF8");
            }
        } else {
            websocket.sendText(arguments.getStringCoerced(0));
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
     * Get a table containing the headers from the handshake response, in a format similar to that required by
     * {@link HTTPAPI#request}. If multiple headers are sent with the same name, they will be combined with a comma.
     *
     * @return The response's headers.
     * @cc.usage Make a websocket connection to [example.tweaked.cc](https://example.tweaked.cc), and print the
     * returned headers.
     * <pre>{@code
     * local ws = http.websocket("wss://example.tweaked.cc/echo")
     * print(textutils.serialize(ws.getResponseHeaders()))
     * -- => {
     * --  Connection = "Upgrade",
     * --  Upgrade = "websocket",
     * --  ...
     * -- }
     * ws.close()
     * }</pre>
     * @since 1.117.0
     */
    @ScriptFunction
    public final Map<String, String> getResponseHeaders() {
        return responseHeaders;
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
                return MethodResult.of(WebsocketReceiveResult.message(event[3], event.length > 4 && Boolean.TRUE.equals(event[4])));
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
