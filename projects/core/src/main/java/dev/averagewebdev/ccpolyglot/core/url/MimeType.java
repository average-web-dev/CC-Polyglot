// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.url;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The WHATWG MIME Sniffing Standard's "parse a MIME type": {@code type/subtype} in lower case and the parameters in
 * order (names lower case, the first of a repeated name kept, invalid ones skipped). JavaScript's {@code util.MIMEType}
 * and Lua's {@code http.parseContentType} wrap it (20.L L6d).
 *
 * @param type    The type, lower case.
 * @param subtype The subtype, lower case.
 * @param params  The parameters, in order.
 */
public record MimeType(String type, String subtype, List<WhatwgUrl.Pair> params) {
    private static final Pattern TOKEN = Pattern.compile("[!#$%&'*+\\-.^_`|~0-9A-Za-z]+");
    private static final Pattern QUOTED_STRING_CHARS = Pattern.compile("[\\t\\u0020-\\u007e\\u0080-\\u00ff]*");

    /** A MIME type that does not parse: which part ({@code type}, {@code subtype}) and where ({@code -1}: unknown). */
    public static final class SyntaxException extends Exception {
        private static final long serialVersionUID = 1L;

        public SyntaxException(String production, String input, int index) {
            super("The MIME syntax for a " + production + " in \"" + input + "\" is invalid" + (index >= 0 ? " at " + index : ""));
        }
    }

    public static boolean isToken(String text) {
        return TOKEN.matcher(text).matches();
    }

    public static boolean isQuotedStringText(String text) {
        return QUOTED_STRING_CHARS.matcher(text).matches();
    }

    private static boolean isHttpWhitespace(char c) {
        return c == '\t' || c == '\n' || c == '\r' || c == ' ';
    }

    private static String trimHttpWhitespace(String text, boolean leading) {
        int start = 0, end = text.length();
        if (leading) while (start < end && isHttpWhitespace(text.charAt(start))) start++;
        while (end > start && isHttpWhitespace(text.charAt(end - 1))) end--;
        return text.substring(start, end);
    }

    public static MimeType parse(String input) throws SyntaxException {
        var text = trimHttpWhitespace(input, true);
        var slash = text.indexOf('/');
        var type = (slash < 0 ? text : text.substring(0, slash)).toLowerCase(Locale.ROOT);
        if (slash < 0 || type.isEmpty() || !isToken(type)) throw new SyntaxException("type", text, slash < 0 ? -1 : 0);

        var semicolon = text.indexOf(';', slash + 1);
        var subtype = trimHttpWhitespace(text.substring(slash + 1, semicolon < 0 ? text.length() : semicolon), false)
            .toLowerCase(Locale.ROOT);
        if (subtype.isEmpty() || !isToken(subtype)) throw new SyntaxException("subtype", text, slash + 1);

        var params = new LinkedHashMap<String, String>();
        if (semicolon >= 0) parseParams(params, text.substring(semicolon));
        var list = new ArrayList<WhatwgUrl.Pair>(params.size());
        for (var entry : params.entrySet()) list.add(new WhatwgUrl.Pair(entry.getKey(), entry.getValue()));
        return new MimeType(type, subtype, List.copyOf(list));
    }

    /** The parameters after the essence (from the first {@code ;}), as the standard parses them. */
    private static void parseParams(LinkedHashMap<String, String> params, String text) {
        var position = 0;
        var length = text.length();
        while (position < length) {
            position++;
            while (position < length && isHttpWhitespace(text.charAt(position))) position++;
            var nameEnd = position;
            while (nameEnd < length && text.charAt(nameEnd) != ';' && text.charAt(nameEnd) != '=') nameEnd++;
            var name = text.substring(position, nameEnd).toLowerCase(Locale.ROOT);
            position = nameEnd;
            if (position < length && text.charAt(position) == ';') continue;
            if (position >= length) break;
            position++;

            String value;
            if (position < length && text.charAt(position) == '"') {
                var out = new StringBuilder();
                position++;
                while (position < length) {
                    var c = text.charAt(position);
                    if (c == '\\') {
                        position++;
                        if (position >= length) {
                            out.append('\\');
                            break;
                        }
                        out.append(text.charAt(position++));
                    } else if (c == '"') {
                        position++;
                        break;
                    } else {
                        out.append(c);
                        position++;
                    }
                }
                value = out.toString();
                while (position < length && text.charAt(position) != ';') position++;
            } else {
                var valueEnd = text.indexOf(';', position);
                if (valueEnd < 0) valueEnd = length;
                value = trimHttpWhitespace(text.substring(position, valueEnd), false);
                position = valueEnd;
                if (value.isEmpty()) continue;
            }
            if (!name.isEmpty() && isToken(name) && isQuotedStringText(value)) params.putIfAbsent(name, value);
        }
    }
}
