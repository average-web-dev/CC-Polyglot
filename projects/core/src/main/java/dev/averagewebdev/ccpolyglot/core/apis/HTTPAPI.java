// Copyright Daniel Ratcliffe, 2011-2022. Do not distribute without permission.
//
// SPDX-License-Identifier: LicenseRef-CCPL

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.*;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import dev.averagewebdev.ccpolyglot.core.apis.http.*;
import dev.averagewebdev.ccpolyglot.core.apis.http.request.HttpRequest;
import dev.averagewebdev.ccpolyglot.core.apis.http.request.HttpRequestHandle;
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.Websocket;
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketClient;
import dev.averagewebdev.ccpolyglot.core.apis.http.websocket.WebsocketRequestHandle;
import dev.averagewebdev.ccpolyglot.core.codec.Utf8;
import dev.averagewebdev.ccpolyglot.core.util.ScriptUtil;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpMethod;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static dev.averagewebdev.ccpolyglot.core.util.ArgumentHelpers.assertBetween;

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
     * @cc-r.options
     * @cc-r.param body {@code string | ArrayBufferView | ArrayBuffer}
     */
    public record HttpRequestOptions(
        String url, @Nullable Object body, @Nullable Map<String, String> headers, @Nullable Boolean binary,
        @Nullable String method, @Nullable Boolean redirect, @Nullable Double timeout
    ) {
    }

    /**
     * The options-object form of {@link #websocket}'s arguments.
     *
     * @param url     The WebSocket URL to connect to.
     * @param headers Additional headers for the handshake request.
     * @param timeout The connection timeout, in seconds.
     * @cc-r.interface
     * @cc-r.options
     */
    public record WebsocketOptions(String url, @Nullable Map<String, String> headers, @Nullable Double timeout) {
    }

    /**
     * Make an HTTP request to a website, returning once it has been queued.
     * <p>
     * The outcome arrives as an {@code http_success} or {@code http_failure} event whose first argument is the
     * returned handle's {@code id}, so several requests (also to one URL) can be told apart. The handle's
     * {@code abort()} cancels a pending request.
     *
     * @param args The request URL (or an options table), and optionally a body, headers, and binary flag. A string
     *             body is sent as UTF-8, binary data ({@code Uint8Array} or other typed array, {@code DataView},
     *             {@code ArrayBuffer}) as it is.
     * @return A handle identifying the request.
     * @throws ScriptException If the request is malformed, the URL is invalid or blocked, or too many requests are
     *                         already queued. Nothing is queued then: a rejected request has no id and no event.
     * @cc-r.overload {@code (options: HttpRequestOptions): HttpRequestHandle}
     * @cc-r.overload {@code (url: string, body?: string | ArrayBufferView | ArrayBuffer | null, headers?: Record<string, string> | null, binary?: boolean): HttpRequestHandle}
     */
    @ScriptFunction
    public final HttpRequestHandle request(IArguments args) throws ScriptException {
        String address, requestMethod;
        ByteBuffer postBody;
        Map<?, ?> headerTable;
        boolean binary, redirect;
        Optional<Double> timeoutArg;

        if (args.get(0) instanceof Map<?, ?> table) {
            var options = ScriptUtil.toRecord(table, HttpRequestOptions.class);
            address = options.url();
            postBody = bodyOf(options.body());
            headerTable = options.headers() == null ? Map.of() : options.headers();
            binary = Boolean.TRUE.equals(options.binary());
            requestMethod = options.method();
            redirect = !Boolean.FALSE.equals(options.redirect());
            timeoutArg = optFinite(options.timeout());
        } else {
            // Get URL and post information
            address = args.getString(0);
            postBody = args.get(1) instanceof String text ? utf8(text) : args.optBytes(1).orElse(null);
            headerTable = args.optTable(2, Map.of());
            binary = args.optBoolean(3, false);
            requestMethod = null;
            redirect = true;
            timeoutArg = Optional.empty();
        }

        var headers = getHeaders(headerTable);
        var timeout = getTimeout(timeoutArg);

        HttpMethod httpMethod;
        if (requestMethod == null) {
            httpMethod = postBody == null ? HttpMethod.GET : HttpMethod.POST;
        } else {
            httpMethod = getMethod(requestMethod.toUpperCase(Locale.ROOT));
        }

        try {
            var uri = HttpRequest.checkUri(address);
            var request = new HttpRequest(requests, apiEnvironment, nextId.incrementAndGet(), address, postBody, headers, binary, redirect, timeout);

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
     * @return Whether the check was queued, or why the URL is invalid or blocked.
     * @throws ScriptException If too many checks are already running.
     */
    @ScriptFunction
    public final Result checkURL(String address) throws ScriptException {
        try {
            var uri = HttpRequest.checkUri(address);
            if (!new CheckUrl(checkUrls, apiEnvironment, address, uri).queue(CheckUrl::run)) {
                throw new ScriptException("Too many ongoing checkUrl calls");
            }

            return Result.succeed();
        } catch (HTTPRequestException e) {
            return Result.fail(e.getMessage());
        }
    }

    /**
     * Open a WebSocket connection to a given URL, returning once it has been queued.
     * <p>
     * The outcome arrives as a {@code websocket_success} (with the open connection) or {@code websocket_failure}
     * event, later {@code websocket_message} and {@code websocket_closed} events; their first argument is the returned
     * handle's {@code id}. The handle's {@code close()} cancels the attempt.
     *
     * @param args The WebSocket URL (or an options table), and optionally headers.
     * @return A handle identifying the connection.
     * @throws ScriptException If WebSocket connections are disabled, the URL is invalid or blocked, or too many
     *                         websockets are already open. Nothing is queued then: a rejected connection has no id
     *                         and no event.
     * @cc-r.overload {@code (options: WebsocketOptions): WebsocketRequestHandle}
     * @cc-r.overload {@code (url: string, headers?: Record<string, string> | null): WebsocketRequestHandle}
     */
    @ScriptFunction
    public final WebsocketRequestHandle websocket(IArguments args) throws ScriptException {
        if (!CoreConfig.httpWebsocketEnabled) {
            throw new ScriptException("Websocket connections are disabled");
        }

        String address;
        Map<?, ?> headerTable;
        Optional<Double> timeoutArg;

        if (args.get(0) instanceof Map<?, ?> table) {
            var options = ScriptUtil.toRecord(table, WebsocketOptions.class);
            address = options.url();
            headerTable = options.headers() == null ? Map.of() : options.headers();
            timeoutArg = optFinite(options.timeout());
        } else {
            address = args.getString(0);
            headerTable = args.optTable(1, Map.of());
            timeoutArg = Optional.empty();
        }

        var headers = getHeaders(headerTable);
        var timeout = getTimeout(timeoutArg);

        try {
            var uri = WebsocketClient.parseUri(address);
            var websocket = new Websocket(websockets, apiEnvironment, nextId.incrementAndGet(), uri, address, headers, timeout);
            if (!websocket.queue(Websocket::connect)) {
                throw new ScriptException("Too many websockets already open");
            }

            return new WebsocketRequestHandle(websocket);
        } catch (HTTPRequestException e) {
            throw new ScriptException(e.getMessage());
        }
    }

    private static @Nullable ByteBuffer bodyOf(@Nullable Object body) throws ScriptException {
        if (body == null) return null;
        if (body instanceof ByteBuffer bytes) return bytes.asReadOnlyBuffer();
        if (body instanceof String text) return utf8(text);
        throw ScriptValues.badField("body", "string or Uint8Array", ScriptValues.getType(body));
    }

    private static ByteBuffer utf8(String text) {
        return ByteBuffer.wrap(Utf8.encode(text)).asReadOnlyBuffer();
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

    private static Optional<Double> optFinite(@Nullable Double value) throws ScriptException {
        if (value == null) return Optional.empty();
        if (!Double.isFinite(value)) throw new ScriptException("bad field 'timeout' (number expected, got " + value + ")");
        return Optional.of(value);
    }

    /**
     * Parse the timeout value, asserting it is in range.
     *
     * @param timeoutArg The (optional) timeout, in seconds.
     * @return The parsed timeout value, in milliseconds.
     * @throws ScriptException If the timeout is in-range.
     */
    private static int getTimeout(Optional<Double> timeoutArg) throws ScriptException {
        double timeout = timeoutArg.orElse(DEFAULT_TIMEOUT);
        assertBetween(timeout, 0, MAX_TIMEOUT, "timeout out of range (%s)");
        return (int) (timeout * 1000);
    }
}
