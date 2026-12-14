// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.json;

import dev.averagewebdev.ccpolyglot.core.command.JsNumber;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * Writes JSON as UTF-8, in JSON.stringify's form: the same escapes, numbers as JavaScript writes them and, with an
 * indent, one member per line ({@code "a": 1}) with empty arrays and objects kept as {@code []} / {@code {}}. The
 * caller walks its values and calls the methods in document order; the writer places the commas and line breaks.
 */
public final class JsonWriter {
    private static final byte[] HEX = "0123456789abcdef".getBytes(StandardCharsets.US_ASCII);
    /** JSON.stringify's limit on the indent. */
    private static final int MAX_INDENT = 10;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final byte[] indent;
    private int depth;
    /** Whether the current array or object has an item yet; at most one level per depth is open at a time. */
    private boolean[] filled = new boolean[16];
    /** Whether the next value follows a member's name (no comma or line break before it). */
    private boolean afterName;

    private JsonWriter(byte[] indent) {
        this.indent = indent;
    }

    /** A compact writer. */
    public static JsonWriter compact() {
        return new JsonWriter(new byte[0]);
    }

    /** A writer indenting by {@code spaces} spaces (at most 10, as JSON.stringify; 0 or less is compact). */
    public static JsonWriter indented(int spaces) {
        return new JsonWriter(" ".repeat(Math.clamp(spaces, 0, MAX_INDENT)).getBytes(StandardCharsets.US_ASCII));
    }

    /** A writer indenting by {@code text} (its first 10 characters, as JSON.stringify). */
    public static JsonWriter indented(String text) {
        var limited = text.codePointCount(0, text.length()) <= MAX_INDENT ? text
            : text.substring(0, text.offsetByCodePoints(0, MAX_INDENT));
        return new JsonWriter(limited.getBytes(StandardCharsets.UTF_8));
    }

    /** The document written so far, as UTF-8. */
    public byte[] toBytes() {
        return out.toByteArray();
    }

    /** How many arrays and objects are open. */
    public int depth() {
        return depth;
    }

    public void nullValue() {
        beforeValue();
        ascii("null");
    }

    public void bool(boolean value) {
        beforeValue();
        ascii(value ? "true" : "false");
    }

    public void integer(long value) {
        beforeValue();
        ascii(Long.toString(value));
    }

    /** A number, as JavaScript writes it; NaN and the infinities have no JSON form. */
    public void number(double value) throws JsonException {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            throw new JsonException(JsonException.Kind.VALUE, "Cannot write " + JsNumber.toString(value) + " as JSON");
        }
        beforeValue();
        ascii(value == 0 ? "0" : JsNumber.toString(value));
    }

    /** A string given as UTF-8, which must be valid. */
    public void string(byte[] utf8) throws JsonException {
        beforeValue();
        quoted(utf8);
    }

    public void startArray() {
        beforeValue();
        open('[');
    }

    public void endArray() {
        close(']');
    }

    public void startObject() {
        beforeValue();
        open('{');
    }

    /** The name of the next member of the current object, as UTF-8. */
    public void name(byte[] utf8) throws JsonException {
        separate();
        quoted(utf8);
        out.write(':');
        if (indent.length > 0) out.write(' ');
        afterName = true;
    }

    public void endObject() {
        close('}');
    }

    private void open(char bracket) {
        out.write(bracket);
        depth++;
        if (depth >= filled.length) filled = java.util.Arrays.copyOf(filled, filled.length * 2);
        filled[depth] = false;
    }

    private void close(char bracket) {
        var hadItems = filled[depth];
        depth--;
        if (hadItems) newline();
        out.write(bracket);
    }

    private void beforeValue() {
        if (afterName) {
            afterName = false;
            return;
        }
        if (depth > 0) separate();
    }

    /** The comma and line break before an item of the current array or object. */
    private void separate() {
        if (filled[depth]) out.write(',');
        filled[depth] = true;
        newline();
    }

    private void newline() {
        if (indent.length == 0) return;
        out.write('\n');
        for (var i = 0; i < depth; i++) out.write(indent, 0, indent.length);
    }

    private void quoted(byte[] utf8) throws JsonException {
        out.write('"');
        var i = 0;
        while (i < utf8.length) {
            var b = utf8[i] & 0xFF;
            if (b >= 0x80) {
                var length = JsonReader.sequenceLength(utf8, i);
                if (length < 0) throw new JsonException(JsonException.Kind.VALUE, "Cannot write a string that is not valid UTF-8 as JSON");
                out.write(utf8, i, length);
                i += length;
                continue;
            }
            switch (b) {
                case '"' -> ascii("\\\"");
                case '\\' -> ascii("\\\\");
                case '\b' -> ascii("\\b");
                case '\f' -> ascii("\\f");
                case '\n' -> ascii("\\n");
                case '\r' -> ascii("\\r");
                case '\t' -> ascii("\\t");
                default -> {
                    if (b < 0x20) {
                        ascii("\\u00");
                        out.write(HEX[b >> 4]);
                        out.write(HEX[b & 0xF]);
                    } else {
                        out.write(b);
                    }
                }
            }
            i++;
        }
        out.write('"');
    }

    private void ascii(String text) {
        for (var i = 0; i < text.length(); i++) out.write(text.charAt(i));
    }
}
