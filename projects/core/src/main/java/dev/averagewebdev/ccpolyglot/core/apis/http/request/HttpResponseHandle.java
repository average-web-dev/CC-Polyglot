// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.http.request;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.apis.HTTPAPI;
import dev.averagewebdev.ccpolyglot.core.apis.handles.AbstractHandle;
import dev.averagewebdev.ccpolyglot.core.apis.handles.ReadHandle;
import dev.averagewebdev.ccpolyglot.core.methods.ObjectSource;

import java.util.List;
import java.util.Map;

/**
 * A http response. This provides the same methods as a {@link ReadHandle file}, though provides several request
 * specific methods.
 *
 * @cc.module http.Response
 * @cc-r.extends ReadHandle
 * @see HTTPAPI#request(HTTPAPI.HttpRequestOptions) On how to make a http request.
 */
public class HttpResponseHandle implements ObjectSource {
    private final Object reader;
    private final int responseCode;
    private final String responseStatus;
    private final Map<String, String> responseHeaders;

    public HttpResponseHandle(AbstractHandle reader, int responseCode, String responseStatus, Map<String, String> responseHeaders) {
        this.reader = reader;
        this.responseCode = responseCode;
        this.responseStatus = responseStatus;
        this.responseHeaders = responseHeaders;
    }

    /**
     * The HTTP status code and reason phrase of a response.
     *
     * @param code    The status code, e.g. {@code 200}.
     * @param message The reason phrase, e.g. {@code "OK"}.
     */
    public record HttpStatus(int code, String message) {
    }

    /**
     * Returns the response code and response message returned by the server.
     *
     * @return The response code and message.
     * @cc.changed 1.80pr1.13 Added response message return value.
     */
    @ScriptFunction
    public final HttpStatus getResponseCode() {
        return new HttpStatus(responseCode, responseStatus);
    }

    /**
     * Get an object containing the response's headers, in a format similar to that required by {@link HTTPAPI#request}.
     * If multiple headers are sent with the same name, they will be combined with a comma.
     *
     * @return The response's headers, as [name, value] pairs (what {@code new Headers()} takes).
     * @cc-r.return [string, string][]
     */
    @ScriptFunction
    public final String[][] getResponseHeaders() {
        var pairs = new String[responseHeaders.size()][];
        var i = 0;
        for (var entry : responseHeaders.entrySet()) pairs[i++] = new String[]{ entry.getKey(), entry.getValue() };
        return pairs;
    }

    @Override
    public Iterable<Object> getExtra() {
        return List.of(reader);
    }
}
