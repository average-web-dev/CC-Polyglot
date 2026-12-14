// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.json;

import java.io.ByteArrayOutputStream;

/**
 * A strict JSON parser (RFC 8259) over UTF-8 bytes, which hands each value to a {@link Builder}: the language decides
 * what a value becomes. No comments, no trailing commas, valid UTF-8 only; a byte order mark is refused as JSON.parse
 * refuses one. Errors carry the byte offset of the offending character, with its line and column.
 * <p>
 * Shared by the languages that have no JSON of their own (Lua's {@code json}); JavaScript has its built-in one.
 */
public final class JsonReader {
    /** How deep arrays and objects may nest (each level is a Java stack frame). */
    public static final int MAX_DEPTH = 512;

    /**
     * Builds the values of a document.
     *
     * @param <V> A value.
     * @param <A> An array being built.
     * @param <O> An object being built.
     */
    public interface Builder<V, A, O> {
        V nullValue();

        V bool(boolean value);

        /** A number without fraction or exponent that fits a long. */
        V integer(long value);

        V number(double value);

        /** A string, as UTF-8 bytes. */
        V string(byte[] utf8);

        A startArray();

        void add(A array, V item);

        V endArray(A array);

        O startObject();

        /** A member; a later one with the same key replaces the earlier one, as in JSON.parse. */
        void put(O object, byte[] key, V value);

        V endObject(O object);
    }

    private final byte[] input;
    private int pos;
    private final ByteArrayOutputStream text = new ByteArrayOutputStream();

    private JsonReader(byte[] input) {
        this.input = input;
    }

    /** Parse a whole document. */
    public static <V, A, O> V parse(byte[] utf8, Builder<V, A, O> builder) throws JsonException {
        var reader = new JsonReader(utf8);
        reader.whitespace();
        var value = reader.value(builder, 0);
        reader.whitespace();
        if (reader.pos < utf8.length) throw reader.unexpected();
        return value;
    }

    private <V, A, O> V value(Builder<V, A, O> builder, int depth) throws JsonException {
        if (pos >= input.length) throw error("Unexpected end of JSON input", pos);
        return switch (input[pos]) {
            case '{' -> object(builder, depth);
            case '[' -> array(builder, depth);
            case '"' -> builder.string(string());
            case 't' -> literal("true", builder.bool(true));
            case 'f' -> literal("false", builder.bool(false));
            case 'n' -> literal("null", builder.nullValue());
            default -> number(builder);
        };
    }

    private <V> V literal(String word, V value) throws JsonException {
        for (var i = 0; i < word.length(); i++) {
            if (pos >= input.length) throw error("Unexpected end of JSON input", pos);
            if (input[pos] != word.charAt(i)) throw unexpected();
            pos++;
        }
        return value;
    }

    private <V, A, O> V array(Builder<V, A, O> builder, int depth) throws JsonException {
        if (depth >= MAX_DEPTH) throw error("JSON nested too deeply", pos);
        pos++;
        var array = builder.startArray();
        whitespace();
        if (peek() == ']') {
            pos++;
            return builder.endArray(array);
        }
        while (true) {
            whitespace();
            builder.add(array, value(builder, depth + 1));
            whitespace();
            var next = peek();
            pos++;
            if (next == ']') return builder.endArray(array);
            if (next != ',') {
                pos--;
                throw unexpected();
            }
        }
    }

    private <V, A, O> V object(Builder<V, A, O> builder, int depth) throws JsonException {
        if (depth >= MAX_DEPTH) throw error("JSON nested too deeply", pos);
        pos++;
        var object = builder.startObject();
        whitespace();
        if (peek() == '}') {
            pos++;
            return builder.endObject(object);
        }
        while (true) {
            whitespace();
            if (peek() != '"') throw unexpected();
            var key = string();
            whitespace();
            if (peek() != ':') throw unexpected();
            pos++;
            whitespace();
            builder.put(object, key, value(builder, depth + 1));
            whitespace();
            var next = peek();
            pos++;
            if (next == '}') return builder.endObject(object);
            if (next != ',') {
                pos--;
                throw unexpected();
            }
        }
    }

    private <V, A, O> V number(Builder<V, A, O> builder) throws JsonException {
        var start = pos;
        if (peek() == '-') pos++;
        if (peek() == '0') {
            pos++;
        } else if (isDigit(peek())) {
            while (isDigit(peek())) pos++;
        } else {
            throw unexpected();
        }
        var integral = true;
        if (peek() == '.') {
            integral = false;
            pos++;
            if (!isDigit(peek())) throw unexpected();
            while (isDigit(peek())) pos++;
        }
        if (peek() == 'e' || peek() == 'E') {
            integral = false;
            pos++;
            if (peek() == '+' || peek() == '-') pos++;
            if (!isDigit(peek())) throw unexpected();
            while (isDigit(peek())) pos++;
        }
        var digits = new String(input, start, pos - start, java.nio.charset.StandardCharsets.US_ASCII);
        if (integral && pos - start <= 18) return builder.integer(Long.parseLong(digits));
        var value = Double.parseDouble(digits);
        if (integral && Math.abs(value) < 0x1p63) return builder.integer(Long.parseLong(digits));
        return builder.number(value);
    }

    /** A string at {@code pos} (on its quote), with its escapes resolved, as UTF-8. */
    private byte[] string() throws JsonException {
        pos++;
        text.reset();
        while (true) {
            if (pos >= input.length) throw error("Unterminated string in JSON", pos);
            var b = input[pos] & 0xFF;
            if (b == '"') {
                pos++;
                return text.toByteArray();
            } else if (b == '\\') {
                escape();
            } else if (b < 0x20) {
                throw error("Bad control character in string literal in JSON", pos);
            } else if (b < 0x80) {
                text.write(b);
                pos++;
            } else {
                var length = utf8Length(pos);
                text.write(input, pos, length);
                pos += length;
            }
        }
    }

    private void escape() throws JsonException {
        var start = pos;
        pos++;
        if (pos >= input.length) throw error("Unterminated string in JSON", pos);
        var c = input[pos++];
        switch (c) {
            case '"' -> text.write('"');
            case '\\' -> text.write('\\');
            case '/' -> text.write('/');
            case 'b' -> text.write('\b');
            case 'f' -> text.write('\f');
            case 'n' -> text.write('\n');
            case 'r' -> text.write('\r');
            case 't' -> text.write('\t');
            case 'u' -> {
                var unit = hex4(start);
                int codePoint = unit;
                if (Character.isHighSurrogate((char) unit) && pos + 1 < input.length && input[pos] == '\\'
                    && input[pos + 1] == 'u') {
                    var save = pos;
                    pos += 2;
                    var low = hex4(save);
                    if (Character.isLowSurrogate((char) low)) {
                        codePoint = Character.toCodePoint((char) unit, (char) low);
                    } else {
                        pos = save;
                    }
                }
                // A lone surrogate has no UTF-8 form: it becomes U+FFFD, as TextEncoder makes it.
                if (Character.isSurrogate((char) codePoint) && codePoint <= 0xFFFF) codePoint = 0xFFFD;
                writeUtf8(codePoint);
            }
            default -> throw error("Bad escaped character in JSON", start + 1);
        }
    }

    private int hex4(int escapeStart) throws JsonException {
        var value = 0;
        for (var i = 0; i < 4; i++) {
            if (pos >= input.length) throw error("Unterminated string in JSON", pos);
            var digit = Character.digit(input[pos], 16);
            if (digit < 0) throw error("Bad Unicode escape in JSON", escapeStart);
            value = value * 16 + digit;
            pos++;
        }
        return value;
    }

    private void writeUtf8(int codePoint) {
        if (codePoint < 0x80) {
            text.write(codePoint);
        } else if (codePoint < 0x800) {
            text.write(0xC0 | codePoint >> 6);
            text.write(0x80 | codePoint & 0x3F);
        } else if (codePoint < 0x10000) {
            text.write(0xE0 | codePoint >> 12);
            text.write(0x80 | codePoint >> 6 & 0x3F);
            text.write(0x80 | codePoint & 0x3F);
        } else {
            text.write(0xF0 | codePoint >> 18);
            text.write(0x80 | codePoint >> 12 & 0x3F);
            text.write(0x80 | codePoint >> 6 & 0x3F);
            text.write(0x80 | codePoint & 0x3F);
        }
    }

    /** The length of the UTF-8 sequence at {@code at}; an error if it is not valid UTF-8. */
    private int utf8Length(int at) throws JsonException {
        var length = sequenceLength(input, at);
        if (length < 0) throw error("Invalid UTF-8 in JSON", at);
        return length;
    }

    /**
     * The length of the well-formed UTF-8 sequence starting at {@code at} (Unicode's table 3-7: no overlong forms, no
     * surrogates, nothing above U+10FFFF), or -1.
     */
    static int sequenceLength(byte[] bytes, int at) {
        var b = bytes[at] & 0xFF;
        if (b < 0x80) return 1;
        int length, lower = 0x80, upper = 0xBF;
        if (b >= 0xC2 && b <= 0xDF) {
            length = 2;
        } else if (b >= 0xE0 && b <= 0xEF) {
            length = 3;
            if (b == 0xE0) lower = 0xA0;
            if (b == 0xED) upper = 0x9F;
        } else if (b >= 0xF0 && b <= 0xF4) {
            length = 4;
            if (b == 0xF0) lower = 0x90;
            if (b == 0xF4) upper = 0x8F;
        } else {
            return -1;
        }
        if (at + length > bytes.length) return -1;
        for (var i = 1; i < length; i++) {
            var next = bytes[at + i] & 0xFF;
            if (next < (i == 1 ? lower : 0x80) || next > (i == 1 ? upper : 0xBF)) return -1;
        }
        return length;
    }

    private void whitespace() {
        while (pos < input.length) {
            var b = input[pos];
            if (b != ' ' && b != '\t' && b != '\n' && b != '\r') return;
            pos++;
        }
    }

    private int peek() {
        return pos < input.length ? input[pos] & 0xFF : -1;
    }

    private static boolean isDigit(int c) {
        return c >= '0' && c <= '9';
    }

    private JsonException unexpected() {
        if (pos >= input.length) return error("Unexpected end of JSON input", pos);
        var b = input[pos] & 0xFF;
        var shown = b >= 0x20 && b < 0x7F ? "'" + (char) b + "'" : String.format("byte 0x%02X", b);
        return error("Unexpected token " + shown + " in JSON", pos);
    }

    private JsonException error(String message, int offset) {
        int line = 1, column = 1;
        for (var i = 0; i < offset && i < input.length; i++) {
            if (input[i] == '\n') {
                line++;
                column = 1;
            } else if ((input[i] & 0xC0) != 0x80) {
                column++;
            }
        }
        return new JsonException(message, offset, line, column);
    }
}
