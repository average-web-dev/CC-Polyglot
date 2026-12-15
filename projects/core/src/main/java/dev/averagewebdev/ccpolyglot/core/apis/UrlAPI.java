// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.url.MimeType;
import dev.averagewebdev.ccpolyglot.core.url.WhatwgUrl;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The engine-internal {@code internal/url} module: the WHATWG URL parser ({@link WhatwgUrl}) behind JavaScript's
 * {@code URL} / {@code URLSearchParams} and Lua's {@code url} (20.L L6c), and the MIME type parser ({@link MimeType})
 * behind {@code util.MIMEType} and Lua's {@code http.parseContentType} (L6d), so both languages agree on every input.
 * <p>
 * A URL crosses as its parts ({@link UrlParts}); a change goes through its {@code href}, which the standard's
 * serializer and parser keep exact. Every function is plain computation and works inside async code. Its types are
 * hand-written ({@code types/internal_url.d.ts}): the class carries no {@code @cc.module} tag.
 */
public class UrlAPI implements IComputerAPI {
    private static final Set<String> COMPONENTS = Set.of(
        "protocol", "username", "password", "host", "hostname", "port", "pathname", "search", "hash", "query"
    );

    @Override
    public String[] getNames() {
        return new String[]{ "internal/url" };
    }

    /**
     * A parsed URL: what the {@code URL} class's getters give, and the raw query and fragment.
     *
     * @param href     The whole URL.
     * @param origin   {@code scheme://host[:port]} for http(s), ws(s) and ftp, else {@code "null"}.
     * @param protocol The scheme with its {@code :}.
     * @param username The user name, percent-encoded.
     * @param password The password, percent-encoded.
     * @param host     The host and port.
     * @param hostname The host.
     * @param port     The port, or empty for none (or the scheme's default).
     * @param pathname The path.
     * @param search   The query with its {@code ?}, or empty.
     * @param hash     The fragment with its {@code #}, or empty.
     * @param query    The query without {@code ?}, absent if there is none ({@code ""} for a bare {@code ?}).
     * @param fragment The fragment without {@code #}, absent if there is none.
     */
    public record UrlParts(
        String href, String origin, String protocol, String username, String password, String host, String hostname,
        String port, String pathname, String search, String hash, @Nullable String query, @Nullable String fragment
    ) {
        static UrlParts of(WhatwgUrl.UrlRecord url) {
            var query = url.query;
            var fragment = url.fragment;
            return new UrlParts(
                WhatwgUrl.serialize(url, false), WhatwgUrl.origin(url), url.scheme + ":", url.username, url.password,
                url.host == null ? "" : WhatwgUrl.serializeHost(url), url.host == null ? "" : url.host,
                url.port == null ? "" : url.port.toString(), WhatwgUrl.serializePath(url),
                query == null || query.isEmpty() ? "" : "?" + query,
                fragment == null || fragment.isEmpty() ? "" : "#" + fragment,
                query, fragment
            );
        }
    }

    /**
     * Parse a URL, against a base URL if given ({@code new URL(input, base)}).
     *
     * @param input The URL.
     * @param base  The base URL.
     * @return The parts, or nothing if either does not parse.
     */
    @ScriptFunction
    public final @Nullable UrlParts parse(String input, Optional<String> base) {
        var url = WhatwgUrl.parse(input, base.orElse(null));
        return url == null ? null : UrlParts.of(url);
    }

    /**
     * Apply one of the {@code URL} class's setters to a URL ({@code url.hostname = value}): {@code protocol},
     * {@code username}, {@code password}, {@code host}, {@code hostname}, {@code port}, {@code pathname},
     * {@code search}, {@code hash}, or {@code query} (the query as it is, empty for none; what
     * {@code URLSearchParams} writes). A value the setter does not accept leaves the URL as the standard says.
     *
     * @param href      The URL, as {@code href} gives it.
     * @param component The setter.
     * @param value     The new value.
     * @return The URL's parts afterwards.
     * @throws ScriptException If {@code href} is not a URL or the component is not a setter.
     */
    @ScriptFunction
    public final UrlParts set(String href, String component, String value) throws ScriptException {
        if (!COMPONENTS.contains(component)) throw new ScriptException("Unknown URL component '" + component + "'");
        var url = WhatwgUrl.parse(href, (WhatwgUrl.UrlRecord) null);
        if (url == null) throw new ScriptException("Invalid URL", Map.of("code", "ERR_INVALID_URL", "input", href));
        WhatwgUrl.set(url, component, value);
        return UrlParts.of(url);
    }

    /**
     * Parse {@code application/x-www-form-urlencoded} text (a query without its {@code ?}) into its pairs, in order.
     *
     * @param text The text.
     * @return The pairs.
     */
    @ScriptFunction
    public final List<WhatwgUrl.Pair> parseForm(String text) {
        return WhatwgUrl.parseForm(text);
    }

    /**
     * Encode one name or value of {@code application/x-www-form-urlencoded} text: spaces as {@code +}, other bytes
     * outside {@code *-._} and the letters and digits as {@code %XX}.
     *
     * @param text The name or value.
     * @return The encoded text.
     */
    @ScriptFunction
    public final String formEncode(String text) {
        return WhatwgUrl.formEncode(text);
    }

    /**
     * Parse a MIME type ({@code Content-Type}) as the WHATWG MIME Sniffing Standard does.
     *
     * @param text The MIME type.
     * @return Its type and subtype (lower case) and its parameters in order.
     * @throws ScriptException With the code {@code ERR_INVALID_MIME_SYNTAX} if the type or subtype is invalid.
     */
    @ScriptFunction
    public final MimeType parseMimeType(String text) throws ScriptException {
        try {
            return MimeType.parse(text);
        } catch (MimeType.SyntaxException e) {
            throw new ScriptException(String.valueOf(e.getMessage()), Map.of("code", "ERR_INVALID_MIME_SYNTAX"));
        }
    }
}
