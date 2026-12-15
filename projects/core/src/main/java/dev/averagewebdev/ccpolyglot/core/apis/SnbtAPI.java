// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.core.command.JsNumber;
import dev.averagewebdev.ccpolyglot.core.snbt.SnbtParser;

import java.util.List;
import java.util.Map;

/**
 * The engine-internal {@code internal/snbt} module (20.L L6g): Minecraft's stringified NBT read by one parser
 * ({@link SnbtParser}) for JavaScript's and Lua's {@code snbt}, so both read every text alike.
 * <p>
 * The value crosses as JSON text, which each language reads into its own values (plain objects and arrays, Lua tables
 * with {@code json.array_mt} for lists); a float or double too large for its type is written as {@code 1e999} (an
 * infinity). Its types are hand-written ({@code types/internal_snbt.d.ts}): the class carries no {@code @cc.module} tag.
 */
public class SnbtAPI implements IComputerAPI {
    @Override
    public String[] getNames() {
        return new String[]{ "internal/snbt" };
    }

    /**
     * Read SNBT text as Minecraft 1.21.1 does.
     *
     * @param text The SNBT text.
     * @return The value as JSON text.
     * @throws ScriptException With the code {@code ERR_SNBT_SYNTAX}, the bare reason as the message, the
     *                         {@code position} (UTF-16 index from 0) and the {@code bytePosition} (UTF-8 offset from 0).
     */
    @ScriptFunction
    public final String parse(String text) throws ScriptException {
        Object value;
        try {
            value = SnbtParser.parse(text);
        } catch (SnbtParser.SyntaxException e) {
            throw new ScriptException(String.valueOf(e.getMessage()), Map.of(
                "code", "ERR_SNBT_SYNTAX", "position", e.position(),
                "bytePosition", SnbtParser.utf8Offset(text, e.position())
            ));
        }
        var out = new StringBuilder();
        writeJson(out, value);
        return out.toString();
    }

    private static void writeJson(StringBuilder out, Object value) {
        switch (value) {
            case Long n -> out.append(n.longValue());
            case Double n -> {
                if (n.isInfinite()) out.append(n > 0 ? "1e999" : "-1e999");
                else out.append(n == 0 ? (1 / n < 0 ? "-0" : "0") : JsNumber.toString(n));
            }
            case String s -> writeString(out, s);
            case List<?> list -> {
                out.append('[');
                for (var i = 0; i < list.size(); i++) {
                    if (i > 0) out.append(',');
                    writeJson(out, list.get(i));
                }
                out.append(']');
            }
            case Map<?, ?> map -> {
                out.append('{');
                var first = true;
                for (var entry : map.entrySet()) {
                    if (!first) out.append(',');
                    first = false;
                    writeString(out, (String) entry.getKey());
                    out.append(':');
                    writeJson(out, entry.getValue());
                }
                out.append('}');
            }
            default -> throw new IllegalStateException("Unexpected SNBT value " + value);
        }
    }

    /** A JSON string; control characters and surrogates escaped, so a lone surrogate survives. */
    private static void writeString(StringBuilder out, String text) {
        out.append('"');
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);
            if (c == '"' || c == '\\') {
                out.append('\\').append(c);
            } else if (c < 0x20 || Character.isSurrogate(c)) {
                var high = Character.isHighSurrogate(c) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1));
                if (high) {
                    out.append(c).append(text.charAt(++i));
                } else {
                    out.append(String.format("\\u%04x", (int) c));
                }
            } else {
                out.append(c);
            }
        }
        out.append('"');
    }
}
