// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.snbt;

import org.jspecify.annotations.Nullable;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Minecraft's stringified NBT, read as Minecraft 1.21.1's {@code TagParser} reads it (20.L L6g, shared by JavaScript's
 * and Lua's {@code snbt}). The values are those of the details' {@code nbt}: every number a {@link Long} or
 * {@link Double} (floats widened), byte / int / long arrays and lists {@link List}s, compounds {@link Map}s in their
 * order, strings {@link String}s, {@code true} / {@code false} the bytes 1 / 0. A word that is no number (or a number
 * out of its type's range) is a string, as in Minecraft.
 */
public final class SnbtParser {
    /** Nesting deeper than this fails, so hostile text cannot exhaust the stack. */
    public static final int MAX_DEPTH = 512;

    /** Text Minecraft would reject: the reason and where, as an index into the text (UTF-16 units, from 0). */
    public static final class SyntaxException extends Exception {
        private static final long serialVersionUID = 1L;
        private final int position;

        SyntaxException(String message, int position) {
            super(message);
            this.position = position;
        }

        public int position() {
            return position;
        }
    }

    private enum Kind {
        BYTE("byte"), SHORT("short"), INT("int"), LONG("long"), FLOAT("float"), DOUBLE("double"), STRING("string"),
        LIST("list"), COMPOUND("compound"), BYTE_ARRAY("byte_array"), INT_ARRAY("int_array"), LONG_ARRAY("long_array");

        final String text;

        Kind(String text) {
            this.text = text;
        }
    }

    private record Tag(Kind kind, Object value) {
    }

    private static final Pattern NUMBER_SUFFIXED = Pattern.compile("[-+]?(?:[0-9]+[.]?|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOUBLE_UNSUFFIXED = Pattern.compile("[-+]?(?:[0-9]+[.]|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern WHOLE = Pattern.compile("[-+]?(?:0|[1-9][0-9]*)");

    private final String text;
    private int at;
    private int depth;

    private SnbtParser(String text) {
        this.text = text;
    }

    /**
     * Read one value and nothing after it.
     *
     * @param text The SNBT text.
     * @return The value.
     * @throws SyntaxException For text Minecraft would reject.
     */
    public static Object parse(String text) throws SyntaxException {
        var parser = new SnbtParser(text);
        var tag = parser.value();
        parser.skipWhitespace();
        if (parser.canRead(1)) throw parser.fail("Unexpected trailing data");
        return tag.value();
    }

    /** The UTF-8 offset of a UTF-16 index into {@code text}: where Lua, whose strings are bytes, sees it. */
    public static int utf8Offset(String text, int index) {
        return text.substring(0, Math.min(index, text.length())).getBytes(StandardCharsets.UTF_8).length;
    }

    private SyntaxException fail(String message) {
        return new SyntaxException(message, at);
    }

    private static SyntaxException fail(String message, int position) {
        return new SyntaxException(message, position);
    }

    private boolean canRead(int n) {
        return at + n <= text.length();
    }

    private char peek(int offset) {
        return at + offset < text.length() ? text.charAt(at + offset) : '\0';
    }

    private void skipWhitespace() {
        while (canRead(1) && Character.isWhitespace(peek(0))) at++;
    }

    private void expect(char c) throws SyntaxException {
        skipWhitespace();
        if (!canRead(1) || peek(0) != c) throw fail("Expected '" + c + "'");
        at++;
    }

    private static boolean isUnquoted(char c) {
        return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || c == '_' || c == '-'
            || c == '.' || c == '+';
    }

    private static boolean isQuote(char c) {
        return c == '"' || c == '\'';
    }

    private String unquoted() {
        var start = at;
        while (canRead(1) && isUnquoted(peek(0))) at++;
        return text.substring(start, at);
    }

    /** A quoted string: only the quote and the backslash can be escaped. */
    private String quoted() throws SyntaxException {
        var quote = text.charAt(at++);
        var result = new StringBuilder();
        while (canRead(1)) {
            var c = text.charAt(at++);
            if (c == '\\') {
                var escaped = peek(0);
                if (!canRead(1) || (escaped != quote && escaped != '\\')) throw fail("Invalid escape sequence");
                result.append(escaped);
                at++;
            } else if (c == quote) {
                return result.toString();
            } else {
                result.append(c);
            }
        }
        throw fail("Unclosed quoted string");
    }

    private Tag value() throws SyntaxException {
        skipWhitespace();
        if (!canRead(1)) throw fail("Expected value");
        var c = peek(0);
        if (c == '{' || c == '[') {
            if (++depth > MAX_DEPTH) throw fail("Too deeply nested");
            try {
                if (c == '{') return compound();
                return canRead(3) && !isQuote(peek(1)) && peek(2) == ';' ? array() : list();
            } finally {
                depth--;
            }
        }
        if (isQuote(c)) return new Tag(Kind.STRING, quoted());
        var start = at;
        var word = unquoted();
        if (word.isEmpty()) throw fail("Expected value", start);
        return typed(word);
    }

    /** A whole number of `kind`, or null when out of its range (Minecraft then reads a string). */
    private static @Nullable Tag integer(String digits, Kind kind, long min, long max) {
        var value = new BigInteger(digits.startsWith("+") ? digits.substring(1) : digits);
        if (value.compareTo(BigInteger.valueOf(min)) < 0 || value.compareTo(BigInteger.valueOf(max)) > 0) return null;
        return new Tag(kind, value.longValue());
    }

    /** An unquoted word as Minecraft types it: a number with or without its suffix, true / false, else a string. */
    private static Tag typed(String word) {
        var last = Character.toLowerCase(word.charAt(word.length() - 1));
        var body = word.substring(0, word.length() - 1);
        if (last == 'f' && NUMBER_SUFFIXED.matcher(body).matches()) {
            return new Tag(Kind.FLOAT, (double) Float.parseFloat(body));
        }
        @Nullable Tag tag = null;
        var suffixed = WHOLE.matcher(body).matches();
        if (last == 'b' && suffixed) tag = integer(body, Kind.BYTE, Byte.MIN_VALUE, Byte.MAX_VALUE);
        else if (last == 's' && suffixed) tag = integer(body, Kind.SHORT, Short.MIN_VALUE, Short.MAX_VALUE);
        else if (last == 'l' && suffixed) tag = integer(body, Kind.LONG, Long.MIN_VALUE, Long.MAX_VALUE);
        else if (WHOLE.matcher(word).matches()) tag = integer(word, Kind.INT, Integer.MIN_VALUE, Integer.MAX_VALUE);
        else if (last == 'd' && NUMBER_SUFFIXED.matcher(body).matches()) tag = new Tag(Kind.DOUBLE, Double.parseDouble(body));
        else if (DOUBLE_UNSUFFIXED.matcher(word).matches()) tag = new Tag(Kind.DOUBLE, Double.parseDouble(word));
        else if (word.equalsIgnoreCase("true")) tag = new Tag(Kind.BYTE, 1L);
        else if (word.equalsIgnoreCase("false")) tag = new Tag(Kind.BYTE, 0L);
        return tag != null ? tag : new Tag(Kind.STRING, word);
    }

    /** Skip a separator: true if there was one (a trailing one before the closing bracket is allowed). */
    private boolean separator() {
        skipWhitespace();
        if (peek(0) != ',' || !canRead(1)) return false;
        at++;
        skipWhitespace();
        return true;
    }

    private Tag compound() throws SyntaxException {
        expect('{');
        var result = new LinkedHashMap<String, Object>();
        skipWhitespace();
        while (canRead(1) && peek(0) != '}') {
            var start = at;
            skipWhitespace();
            if (!canRead(1)) throw fail("Expected key");
            var key = isQuote(peek(0)) ? quoted() : unquoted();
            if (key.isEmpty()) throw fail("Expected key", start);
            expect(':');
            result.put(key, value().value());
            if (!separator()) break;
            if (!canRead(1)) throw fail("Expected key");
        }
        expect('}');
        return new Tag(Kind.COMPOUND, result);
    }

    private Tag list() throws SyntaxException {
        expect('[');
        skipWhitespace();
        if (!canRead(1)) throw fail("Expected value");
        var values = new ArrayList<Object>();
        Kind kind = null;
        while (peek(0) != ']') {
            var start = at;
            var tag = value();
            if (kind == null) {
                kind = tag.kind();
            } else if (tag.kind() != kind) {
                throw fail("Can't insert " + tag.kind().text + " into a list of " + kind.text, start);
            }
            values.add(tag.value());
            if (!separator()) break;
            if (!canRead(1)) throw fail("Expected value");
        }
        expect(']');
        return new Tag(Kind.LIST, values);
    }

    private Tag array() throws SyntaxException {
        expect('[');
        var start = at;
        var type = peek(0);
        at += 2;
        skipWhitespace();
        if (!canRead(1)) throw fail("Expected value");
        Kind arrayKind, elementKind;
        switch (type) {
            case 'B' -> {
                arrayKind = Kind.BYTE_ARRAY;
                elementKind = Kind.BYTE;
            }
            case 'I' -> {
                arrayKind = Kind.INT_ARRAY;
                elementKind = Kind.INT;
            }
            case 'L' -> {
                arrayKind = Kind.LONG_ARRAY;
                elementKind = Kind.LONG;
            }
            default -> throw fail("Invalid array type '" + type + "'", start);
        }
        var values = new ArrayList<Object>();
        while (peek(0) != ']') {
            var position = at;
            var tag = value();
            if (tag.kind() != elementKind) {
                throw fail("Can't insert " + tag.kind().text + " into " + arrayKind.text, position);
            }
            values.add(tag.value());
            if (!separator()) break;
            if (!canRead(1)) throw fail("Expected value");
        }
        expect(']');
        return new Tag(arrayKind, values);
    }
}
