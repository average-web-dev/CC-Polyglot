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
    private final List<String[]> responseHeaders;

    /**
     * @param responseHeaders The headers as {@code [name, value]} pairs, a repeated header as several.
     */
    public HttpResponseHandle(AbstractHandle reader, int responseCode, String responseStatus, List<String[]> responseHeaders) {
        this.reader = reader;
        this.responseCode = responseCode;
        this.responseStatus = responseStatus;
        this.responseHeaders = List.copyOf(responseHeaders);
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
     * Get the response's headers, in a format similar to that required by {@link HTTPAPI#request}. A header sent several
     * times is several pairs (as {@code Set-Cookie}, whose values cannot be joined with a comma), in the order received.
     *
     * @return The response's headers, as [name, value] pairs (what {@code new Headers()} takes).
     * @cc-r.return [string, string][]
     */
    @ScriptFunction
    public final String[][] getResponseHeaders() {
        var pairs = new String[responseHeaders.size()][];
        for (var i = 0; i < pairs.length; i++) pairs[i] = responseHeaders.get(i).clone();
        return pairs;
    }

    @Override
    public Iterable<Object> getExtra() {
        return List.of(reader);
    }
}
