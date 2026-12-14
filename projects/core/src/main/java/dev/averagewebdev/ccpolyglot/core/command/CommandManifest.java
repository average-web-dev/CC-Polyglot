// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.command;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;

import java.util.Map;
import java.util.TreeMap;

/**
 * A definition as a manifest entry, the JSON of {@code /rom/commands.json}'s entries and of a completions file
 * ({@code /etc/completions/<prog>.json}): {@code {"definition": {…}, "dynamic": true}}. The definition is the data a
 * wrapper sends ({@link CommandSpec}'s markers): a function is left out and makes the entry {@code dynamic} (only the
 * program has it), a subcommand is its definition, a {@code null} marker is {@code null}, other values are left out.
 */
public final class CommandManifest {
    private boolean dynamic;
    private final boolean sorted;
    private final StringBuilder out = new StringBuilder();

    private CommandManifest(boolean sorted) {
        this.sorted = sorted;
    }

    /**
     * The manifest entry of a definition.
     *
     * @param definition The definition as data.
     * @param sorted     Whether object keys are written by name (a language whose tables have no order).
     * @return The entry as JSON.
     */
    public static String entry(ScriptValue definition, boolean sorted) {
        var manifest = new CommandManifest(sorted);
        manifest.out.append("{\"definition\":");
        if (!manifest.value(definition)) manifest.out.append("null");
        if (manifest.dynamic) manifest.out.append(",\"dynamic\":true");
        return manifest.out.append('}').toString();
    }

    /** Write {@code value}; false if it is left out. */
    private boolean value(ScriptValue value) {
        var marker = CommandSpec.marker(value);
        if (marker != null) {
            switch (marker) {
                case "function" -> {
                    dynamic = true;
                    return false;
                }
                case "null" -> {
                    out.append("null");
                    return true;
                }
                case "command" -> {
                    var spec = ((MapValue) value).get("spec");
                    return spec != null && value(spec);
                }
                default -> {
                    return false;
                }
            }
        }
        switch (value) {
            case Bool bool -> out.append(bool.value());
            case Int integer -> out.append(integer.value());
            case Float number -> {
                if (!Double.isFinite(number.value())) return false;
                out.append(JsNumber.toString(number.value()));
            }
            case Text text -> string(text.value());
            case ListValue list -> {
                out.append('[');
                var first = true;
                for (var item : list.items()) {
                    var mark = out.length();
                    if (!first) out.append(',');
                    if (value(item)) first = false; else out.setLength(mark);
                }
                out.append(']');
            }
            case MapValue map -> {
                Map<String, ScriptValue> entries = sorted ? new TreeMap<>(map.entries()) : map.entries();
                out.append('{');
                var first = true;
                for (var entry : entries.entrySet()) {
                    var mark = out.length();
                    if (!first) out.append(',');
                    string(entry.getKey());
                    out.append(':');
                    if (value(entry.getValue())) first = false; else out.setLength(mark);
                }
                out.append('}');
            }
            case Absent ignored -> {
                return false;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void string(String text) {
        out.append('"');
        for (var i = 0; i < text.length(); i++) {
            var c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c)); else out.append(c);
                }
            }
        }
        out.append('"');
    }
}
