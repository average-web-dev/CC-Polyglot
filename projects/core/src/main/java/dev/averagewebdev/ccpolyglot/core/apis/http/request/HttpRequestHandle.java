// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.request;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectProperties;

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
}
