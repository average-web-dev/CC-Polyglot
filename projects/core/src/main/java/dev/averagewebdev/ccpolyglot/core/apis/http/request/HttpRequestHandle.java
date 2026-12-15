// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.request;

import dev.averagewebdev.ccpolyglot.api.scripting.ICallback;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;
import org.jspecify.annotations.Nullable;

import java.util.Map;

/**
 * A pending HTTP request, as returned by {@link HTTPAPI#request}: it identifies the request in the
 * {@code http_success} / {@code http_failure} events (their first argument is {@link #id()}) and can abort it.
 *
 * @cc.module http.Request
 * @cc-r.property id number
 */
public class HttpRequestHandle implements ObjectProperties {
    private final HttpRequest request;

    public HttpRequestHandle(HttpRequest request) {
        this.request = request;
    }

    /**
     * The id of this request, unique on this computer. It is the first argument of the request's events.
     *
     * @return The request id.
     */
    public int id() {
        return request.id();
    }

    @Override
    public Map<String, Object> getScriptProperties() {
        return Map.of("id", id());
    }

    /**
     * Abort the request, if it has not finished yet: the connection is closed, the request no longer counts towards
     * the limit of ongoing requests and no {@code http_success} / {@code http_failure} event is queued for it.
     * <p>
     * If the request already finished its event is already in the event queue and still arrives; match events by
     * {@code id} and drop the ones of requests you gave up on.
     *
     * @return Whether the request was aborted, {@code false} if it had already finished or was aborted before.
     */
    @ScriptFunction
    public final boolean abort() {
        return request.abort();
    }

    /**
     * How a request ended, as {@link #await()} gives it: a response (a success, or the server's error status), or
     * why there is none.
     *
     * @param response The response, if the server answered.
     * @param error    Why the request failed, absent for a success: the reason phrase of an error status, or what
     *                 went wrong (a network error, a timeout, a blocked address).
     * @cc-r.interface
     */
    public record HttpOutcome(@Nullable HttpResponseHandle response, @Nullable String error) {
    }

    /**
     * Wait until the request has finished, blocking the calling process: for languages whose programs wait without
     * events (Lua's {@code http.request}). The request's event is queued as well.
     * <p>
     * A request aborted with {@link #abort()} never finishes: do not wait for one.
     *
     * @return How the request ended.
     * @cc-r.return HttpOutcome
     */
    @ScriptFunction
    public final MethodResult await() {
        var done = request.outcome();
        return done != null ? MethodResult.of(done) : new AwaitCallback().pull;
    }

    private final class AwaitCallback implements ICallback {
        final MethodResult pull = MethodResult.pullEvent(null, this);

        @Override
        public MethodResult resume(@Nullable Object[] event) {
            // The outcome is set before its event is queued: any event after it finds it.
            var done = request.outcome();
            return done != null ? MethodResult.of(done) : pull;
        }
    }
}
