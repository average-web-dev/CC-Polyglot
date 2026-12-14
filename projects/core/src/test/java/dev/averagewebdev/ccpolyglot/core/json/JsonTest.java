// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.json;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** The grammar, escapes, numbers and errors of {@link JsonReader} and the form of {@link JsonWriter}. */
class JsonTest {
    private static final Object NULL = new Object() {
        @Override
        public String toString() {
            return "null";
        }
    };

    /** Values as Java objects: null as {@link #NULL}, strings decoded. */
    private static final JsonReader.Builder<Object, List<Object>, Map<String, Object>> JAVA = new JsonReader.Builder<>() {
        @Override
        public Object nullValue() {
            return NULL;
        }

        @Override
        public Object bool(boolean value) {
            return value;
        }

        @Override
        public Object integer(long value) {
            return value;
        }

        @Override
        public Object number(double value) {
            return value;
        }

        @Override
        public Object string(byte[] utf8) {
            return new String(utf8, StandardCharsets.UTF_8);
        }

        @Override
        public List<Object> startArray() {
            return new ArrayList<>();
        }

        @Override
        public void add(List<Object> array, Object item) {
            array.add(item);
        }

        @Override
        public Object endArray(List<Object> array) {
            return array;
        }

        @Override
        public Map<String, Object> startObject() {
            return new LinkedHashMap<>();
        }

        @Override
        public void put(Map<String, Object> object, byte[] key, Object value) {
            object.put(new String(key, StandardCharsets.UTF_8), value);
        }

        @Override
        public Object endObject(Map<String, Object> object) {
            return object;
        }
    };

    private static Object parse(String text) throws JsonException {
        return JsonReader.parse(text.getBytes(StandardCharsets.UTF_8), JAVA);
    }

    private static JsonException failure(byte[] text) {
        return assertThrows(JsonException.class, () -> JsonReader.parse(text, JAVA));
    }

    private static JsonException failure(String text) {
        return failure(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void values() throws JsonException {
        assertEquals(Map.of("a", List.of(1L, 2.5, -300.0), "b", false, "c", "x"),
            parse(" {\"a\" : [1, 2.5, -3e2], \"b\":false,\n\"c\":\"x\"} "));
        assertSame(NULL, parse("null"));
        assertEquals(List.of(), parse("[]"));
        assertEquals(Map.of(), parse("{}"));
        assertEquals(Map.of("a", 2L), parse("{\"a\":1,\"a\":2}"), "the last duplicate wins");
    }

    @Test
    void numbers() throws JsonException {
        assertEquals(0L, parse("0"));
        assertEquals(-0.0, parse("-0.0"));
        assertEquals(9007199254740993L, parse("9007199254740993"), "an integer that fits a long stays exact");
        assertEquals(1e20, parse("1E20"));
        assertEquals(1e30, parse("1000000000000000000000000000000"));
        assertEquals(0.000001, parse("1e-6"));
    }

    @Test
    void escapes() throws JsonException {
        assertEquals("\"\\/\b\f\n\r\t", parse("\"\\\"\\\\\\/\\b\\f\\n\\r\\t\""));
        assertEquals("é😀", parse("\"\\u00e9\\ud83d\\ude00\""));
        assertEquals("\uFFFD", parse("\"\\ud83d\""), "a lone surrogate has no UTF-8 form");
        assertEquals("é😀", parse("\"é😀\""));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "", " ", "[1,]", "{\"a\":1,}", "[1 2]", "{a:1}", "{\"a\" 1}", "01", "1.", ".5", "-", "+1", "1e", "0x10",
        "'a'", "\"a", "\"\\x\"", "\"\\u12\"", "tru", "nul", "[1] 2", "// c\n1", "/* c */ 1", "NaN", "Infinity",
        "\"a\tb\"", "\uFEFF1",
    })
    void refuses(String text) {
        failure(text);
    }

    @Test
    void refusesBadUtf8() {
        failure(new byte[]{ '"', (byte) 0xFF, '"' });
        failure(new byte[]{ '"', (byte) 0xC0, (byte) 0x80, '"' });
        failure(new byte[]{ '"', (byte) 0xED, (byte) 0xA0, (byte) 0x80, '"' });
        failure(new byte[]{ '"', (byte) 0xE2, (byte) 0x82, '"' });
    }

    @Test
    void errorPositions() {
        var error = failure("{\"a\": 1,}");
        assertEquals(8, error.offset());
        assertEquals(1, error.line());
        assertEquals(9, error.column());
        assertEquals("Unexpected token '}' in JSON", error.getMessage());

        var lines = failure("[\n  \"é\",\n  x]");
        assertEquals(3, lines.line());
        assertEquals(3, lines.column());

        var columns = failure("[\"é\", x]");
        assertEquals(7, columns.offset(), "offsets count bytes");
        assertEquals(7, columns.column(), "columns count characters");

        assertEquals("Unexpected end of JSON input", failure("[1").getMessage());
    }

    @Test
    void nesting() throws JsonException {
        parse("[".repeat(JsonReader.MAX_DEPTH) + "]".repeat(JsonReader.MAX_DEPTH));
        failure("[".repeat(JsonReader.MAX_DEPTH + 1) + "]".repeat(JsonReader.MAX_DEPTH + 1));
    }

    private static String text(JsonWriter writer) {
        return new String(writer.toBytes(), StandardCharsets.UTF_8);
    }

    private static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static void sample(JsonWriter writer) throws JsonException {
        writer.startObject();
        writer.name(utf8("a"));
        writer.startArray();
        writer.integer(1);
        writer.number(2.5);
        writer.endArray();
        writer.name(utf8("b"));
        writer.startObject();
        writer.endObject();
        writer.name(utf8("c"));
        writer.startArray();
        writer.endArray();
        writer.name(utf8("d"));
        writer.nullValue();
        writer.endObject();
    }

    @Test
    void writesLikeStringify() throws JsonException {
        var compact = JsonWriter.compact();
        sample(compact);
        assertEquals("{\"a\":[1,2.5],\"b\":{},\"c\":[],\"d\":null}", text(compact));

        var indented = JsonWriter.indented(2);
        sample(indented);
        assertEquals("{\n  \"a\": [\n    1,\n    2.5\n  ],\n  \"b\": {},\n  \"c\": [],\n  \"d\": null\n}", text(indented));

        var tabs = JsonWriter.indented("\t");
        tabs.startArray();
        tabs.bool(true);
        tabs.endArray();
        assertEquals("[\n\ttrue\n]", text(tabs));

        var wide = JsonWriter.indented(20);
        wide.startArray();
        wide.integer(1);
        wide.endArray();
        assertEquals("[\n" + " ".repeat(10) + "1\n]", text(wide), "at most 10 spaces");
    }

    @Test
    void writesNumbersAsJavaScript() throws JsonException {
        var writer = JsonWriter.compact();
        writer.startArray();
        for (var value : new double[]{ 1, -0.0, 0.1, 1e21, 1.5e-7, 123456789012345680000.0, 2e53 }) writer.number(value);
        writer.endArray();
        assertEquals("[1,0,0.1,1e+21,1.5e-7,123456789012345680000,2e+53]", text(writer));

        assertThrows(JsonException.class, () -> JsonWriter.compact().number(Double.NaN));
        assertThrows(JsonException.class, () -> JsonWriter.compact().number(Double.POSITIVE_INFINITY));
    }

    @Test
    void writesStrings() throws JsonException {
        var writer = JsonWriter.compact();
        writer.string(utf8("say \"hi\"\\\n\u0001\u001f/é😀\u007f"));
        assertEquals("\"say \\\"hi\\\"\\\\\\n\\u0001\\u001f/é😀\u007f\"", text(writer));

        var bad = assertThrows(JsonException.class, () -> JsonWriter.compact().string(new byte[]{ (byte) 0xFF }));
        assertEquals(JsonException.Kind.VALUE, bad.kind());
    }

    @Test
    void roundTrip() throws JsonException {
        var text = "{\"a\":[1,2.5,\"x\",null,true],\"b\":{\"c\":{}}}";
        var writer = JsonWriter.compact();
        write(writer, parse(text));
        assertEquals(text, text(writer));
    }

    @SuppressWarnings("unchecked")
    private static void write(JsonWriter writer, Object value) throws JsonException {
        switch (value) {
            case Long number -> writer.integer(number);
            case Double number -> writer.number(number);
            case Boolean bool -> writer.bool(bool);
            case String string -> writer.string(utf8(string));
            case List<?> list -> {
                writer.startArray();
                for (var item : list) write(writer, item);
                writer.endArray();
            }
            case Map<?, ?> map -> {
                writer.startObject();
                for (var entry : ((Map<String, Object>) map).entrySet()) {
                    writer.name(utf8(entry.getKey()));
                    write(writer, entry.getValue());
                }
                writer.endObject();
            }
            default -> writer.nullValue();
        }
    }
}
