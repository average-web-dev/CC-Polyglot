// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Range;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.http.*;
import dev.averagewebdev.ccpolyglot.core.apis.http.request.HttpRequest;
import dev.averagewebdev.ccpolyglot.core.apis.http.request.HttpRequestHandle;
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.Websocket;
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketClient;
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketRequestHandle;
import dev.averagewebdev.ccpolyglot.core.codec.Utf8;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpMethod;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Placeholder description, please ignore.
 *
 * @cc.module internal/http
 * @hidden
 */
public class HTTPAPI implements IComputerAPI {
    private static final double DEFAULT_TIMEOUT = 30;
    private static final double MAX_TIMEOUT = 60;

    private final IAPIEnvironment apiEnvironment;

    /** The ids of requests and websockets, from one counter: unique on this computer. */
    private final AtomicInteger nextId = new AtomicInteger();

    private final ResourceGroup<CheckUrl> checkUrls = new ResourceGroup<>(() -> ResourceGroup.DEFAULT_LIMIT);
    private final ResourceGroup<HttpRequest> requests = new ResourceQueue<>(() -> CoreConfig.httpMaxRequests);
    private final ResourceGroup<Websocket> websockets = new ResourceGroup<>(() -> CoreConfig.httpMaxWebsockets);

    public HTTPAPI(IAPIEnvironment environment) {
        apiEnvironment = environment;
    }

    @Override
    public String[] getNames() {
        return new String[]{ "internal/http" };
    }

    @Override
    public void startup() {
        checkUrls.startup();
        requests.startup();
        websockets.startup();
    }

    @Override
    public void shutdown() {
        checkUrls.shutdown();
        requests.shutdown();
        websockets.shutdown();
    }

    @Override
    public void update() {
        // It's rather ugly to run this here, but we need to clean up
        // resources as often as possible to reduce blocking.
        Resource.cleanup();
    }

    /** A request body or WebSocket message: a string (sent as UTF-8) or binary data (sent as it is). */
    public sealed interface Payload permits TextPayload, BinaryPayload {
        /** The bytes to send. */
        ByteBuffer bytes();
    }

    @Wraps
    public record TextPayload(String text) implements Payload {
        @Override
        public ByteBuffer bytes() {
            return ByteBuffer.wrap(Utf8.encode(text)).asReadOnlyBuffer();
        }
    }

    @Wraps
    public record BinaryPayload(ByteBuffer data) implements Payload {
        @Override
        public ByteBuffer bytes() {
            return data.asReadOnlyBuffer();
        }
    }

    /**
     * The options-object form of {@link #request}'s arguments.
     *
     * @param url      The URL to request.
     * @param body     The request body: a string (sent as UTF-8) or binary data (sent as it is). Its presence makes the
     *                 default method {@code POST}.
     * @param headers  Additional request headers.
     * @param binary   Whether to read the response in binary mode.
     * @param method   The HTTP method, e.g. {@code "PUT"}. Defaults to {@code GET}, or {@code POST} with a body.
     * @param redirect Whether to follow redirects (default {@code true}).
     * @param timeout  The request timeout, in seconds.
     * @cc-r.interface
     */
    @ScriptOptions
    public record HttpRequestOptions(
        String url, @Nullable Payload body, @Nullable Map<String, String> headers, @Nullable Boolean binary,
        @Nullable String method, @Nullable Boolean redirect, @Nullable @Range(min = 0, max = MAX_TIMEOUT) Double timeout
    ) {
    }

    /**
     * The options-object form of {@link #websocket}'s arguments.
     *
     * @param url     The WebSocket URL to connect to.
     * @param headers Additional headers for the handshake request.
     * @param timeout The connection timeout, in seconds.
     * @param queue   Keep received messages for {@code receive()} / {@code tryReceive()} of the connected handle
     *                (the last 256), for programs that do not listen to {@code websocket_message} events (Lua's
     *                {@code websocket}). The events are queued as well.
     * @cc-r.interface
     */
    @ScriptOptions
    public record WebsocketOptions(
        String url, @Nullable Map<String, String> headers, @Nullable @Range(min = 0, max = MAX_TIMEOUT) Double timeout,
        @Nullable Boolean queue
    ) {
    }

    /**
     * Make an HTTP request to a website, returning once it has been queued.
     * <p>
     * The outcome arrives as an {@code http_success} or {@code http_failure} event whose first argument is the
     * returned handle's {@code id}, so several requests (also to one URL) can be told apart. The handle's
     * {@code abort()} cancels a pending request.
     *
     * @param options The request.
     * @return A handle identifying the request.
     * @throws ScriptException If the request is malformed, the URL is invalid or blocked, or too many requests are
     *                         already queued. Nothing is queued then: a rejected request has no id and no event.
     */
    @ScriptFunction
    public final HttpRequestHandle request(HttpRequestOptions options) throws ScriptException {
        return request(
            options.url(), options.body(), options.headers() == null ? Map.of() : options.headers(),
            Boolean.TRUE.equals(options.binary()), options.method(), !Boolean.FALSE.equals(options.redirect()),
            options.timeout() == null ? DEFAULT_TIMEOUT : options.timeout()
        );
    }

    /**
     * Make an HTTP request to a website, as {@link #request(HttpRequestOptions)} with the URL, body, headers and
     * binary flag as arguments: {@code GET}, or {@code POST} with a body.
     *
     * @param url     The URL to request.
     * @param body    The request body: a string (sent as UTF-8) or binary data ({@code Uint8Array} or other typed
     *                array, {@code DataView}, {@code ArrayBuffer}; sent as it is).
     * @param headers Additional request headers.
     * @param binary  Whether to read the response in binary mode.
     * @return A handle identifying the request.
     * @throws ScriptException If the URL is invalid or blocked, or too many requests are already queued.
     * @cc-r.param body {@code string | ArrayBufferView | ArrayBuffer | null}
     * @cc-r.param headers {@code Record<string, string> | null}
     */
    @ScriptFunction("request")
    public final HttpRequestHandle requestUrl(String url, Optional<Payload> body, Optional<Map<?, ?>> headers, Optional<Boolean> binary) throws ScriptException {
        return request(url, body.orElse(null), headers.orElse(Map.of()), binary.orElse(false), null, true, DEFAULT_TIMEOUT);
    }

    private HttpRequestHandle request(
        String address, @Nullable Payload body, Map<?, ?> headerTable, boolean binary,
        @Nullable String requestMethod, boolean redirect, double timeout
    ) throws ScriptException {
        var postBody = body == null ? null : body.bytes();
        var headers = getHeaders(headerTable);

        HttpMethod httpMethod;
        if (requestMethod == null) {
            httpMethod = postBody == null ? HttpMethod.GET : HttpMethod.POST;
        } else {
            httpMethod = getMethod(requestMethod.toUpperCase(Locale.ROOT));
        }

        try {
            var uri = HttpRequest.checkUri(address);
            var request = new HttpRequest(requests, apiEnvironment, nextId.incrementAndGet(), address, postBody, headers, binary, redirect, millis(timeout));

            // Make the request
            if (!request.queue(r -> r.request(uri, httpMethod))) {
                throw new ScriptException("Too many ongoing HTTP requests");
            }

            return new HttpRequestHandle(request);
        } catch (HTTPRequestException e) {
            throw new ScriptException(e.getMessage());
        }
    }

    /**
     * Check whether a URL may be requested, without making the request. The answer arrives as an
     * {@code http_check} event; this only reports whether the check could be queued.
     *
     * @param address The URL to check.
     * @return {@code true} once the check is queued.
     * @throws ScriptException {@code ERR_INVALID_URL} if the URL is invalid or blocked, or if too many checks are
     *                         already running.
     */
    @ScriptFunction
    public final boolean checkURL(String address) throws ScriptException {
        try {
            var uri = HttpRequest.checkUri(address);
            if (!new CheckUrl(checkUrls, apiEnvironment, address, uri).queue(CheckUrl::run)) {
                throw new ScriptException("Too many ongoing checkUrl calls");
            }

            return true;
        } catch (HTTPRequestException e) {
            throw ScriptError.state("ERR_INVALID_URL", Objects.requireNonNullElse(e.getMessage(), "Invalid URL")).exception();
        }
    }

    /**
     * Open a WebSocket connection to a given URL, returning once it has been queued.
     * <p>
     * The outcome arrives as a {@code websocket_success} (with the open connection) or {@code websocket_failure}
     * event, later {@code websocket_message} and {@code websocket_closed} events; their first argument is the returned
     * handle's {@code id}. The handle's {@code close()} cancels the attempt.
     *
     * @param options The connection.
     * @return A handle identifying the connection.
     * @throws ScriptException If WebSocket connections are disabled, the URL is invalid or blocked, or too many
     *                         websockets are already open. Nothing is queued then: a rejected connection has no id
     *                         and no event.
     */
    @ScriptFunction
    public final WebsocketRequestHandle websocket(WebsocketOptions options) throws ScriptException {
        return websocket(options.url(), options.headers() == null ? Map.of() : options.headers(),
            options.timeout() == null ? DEFAULT_TIMEOUT : options.timeout(), Boolean.TRUE.equals(options.queue()));
    }

    /**
     * Open a WebSocket connection, as {@link #websocket(WebsocketOptions)} with the URL and headers as arguments.
     *
     * @param url     The WebSocket URL to connect to.
     * @param headers Additional headers for the handshake request.
     * @return A handle identifying the connection.
     * @throws ScriptException If WebSocket connections are disabled, the URL is invalid or blocked, or too many
     *                         websockets are already open.
     * @cc-r.param headers {@code Record<string, string> | null}
     */
    @ScriptFunction("websocket")
    public final WebsocketRequestHandle websocketUrl(String url, Optional<Map<?, ?>> headers) throws ScriptException {
        return websocket(url, headers.orElse(Map.of()), DEFAULT_TIMEOUT, false);
    }

    private WebsocketRequestHandle websocket(String address, Map<?, ?> headerTable, double timeout, boolean queue) throws ScriptException {
        if (!CoreConfig.httpWebsocketEnabled) {
            throw new ScriptException("Websocket connections are disabled");
        }

        var headers = getHeaders(headerTable);
        try {
            var uri = WebsocketClient.parseUri(address);
            var websocket = new Websocket(websockets, apiEnvironment, nextId.incrementAndGet(), uri, address, headers, millis(timeout), queue);
            if (!websocket.queue(Websocket::connect)) {
                throw new ScriptException("Too many websockets already open");
            }

            return new WebsocketRequestHandle(websocket);
        } catch (HTTPRequestException e) {
            throw new ScriptException(e.getMessage());
        }
    }

    private HttpHeaders getHeaders(Map<?, ?> headerTable) throws ScriptException {
        HttpHeaders headers = new DefaultHttpHeaders();
        for (Map.Entry<?, ?> entry : headerTable.entrySet()) {
            var value = entry.getValue();
            if (entry.getKey() instanceof String && value instanceof String) {
                try {
                    headers.add((String) entry.getKey(), value);
                } catch (IllegalArgumentException e) {
                    throw new ScriptException(e.getMessage());
                }
            }
        }

        if (!headers.contains(HttpHeaderNames.USER_AGENT)) {
            headers.set(HttpHeaderNames.USER_AGENT, apiEnvironment.getGlobalEnvironment().getUserAgent());
        }
        return headers;
    }

    private static HttpMethod getMethod(String method) throws ScriptException {
        // CONNECT would need a connection we can read from indefinitely.
        if (method.equals("CONNECT")) throw new ScriptException("Unsupported HTTP method");

        // HTTP allows any token as a method; like NGINX we only accept a reasonable subset.
        if (method.isEmpty() || method.length() > 32 ||
            !method.chars().allMatch(c -> (c >= 'A' && c <= 'Z') || c == '_' || c == '-')) {
            throw new ScriptException("Invalid HTTP method");
        }

        return HttpMethod.valueOf(method);
    }

    /** A timeout in seconds (checked by the options' {@code @Range}), in milliseconds. */
    private static int millis(double timeout) {
        return (int) (timeout * 1000);
    }
}
