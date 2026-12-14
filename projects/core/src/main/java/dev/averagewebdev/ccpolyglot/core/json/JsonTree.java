// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.json;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON documents as plain Java values, for natives that look into JSON text the languages send (values cross as text,
 * as the value model has no null and no empty list): objects are {@link LinkedHashMap}s in the text's order, arrays
 * {@link List}s, numbers {@link Long}s (no fraction or exponent) or {@link Double}s, and null {@link #NULL}.
 */
public final class JsonTree {
    /** JSON's null. */
    public static final Object NULL = new Object() {
        @Override
        public String toString() {
            return "null";
        }
    };

    private JsonTree() {
    }

    /** Parse a whole document. */
    public static Object parse(String text) throws JsonException {
        return JsonReader.parse(text.getBytes(StandardCharsets.UTF_8), BUILDER);
    }

    /** Whether the text is one JSON document. */
    public static boolean isJson(String text) {
        try {
            parse(text);
            return true;
        } catch (JsonException e) {
            return false;
        }
    }

    /** A value as JSON.stringify writes it (on one line, objects in their order). */
    public static String write(Object value) throws JsonException {
        var writer = JsonWriter.compact();
        write(writer, value);
        return new String(writer.toBytes(), StandardCharsets.UTF_8);
    }

    private static void write(JsonWriter writer, Object value) throws JsonException {
        switch (value) {
            case Boolean bool -> writer.bool(bool);
            case Long number -> writer.integer(number);
            case Double number -> writer.number(number);
            case String text -> writer.string(text.getBytes(StandardCharsets.UTF_8));
            case List<?> list -> {
                writer.startArray();
                for (var item : list) write(writer, item);
                writer.endArray();
            }
            case Map<?, ?> map -> {
                writer.startObject();
                for (var entry : map.entrySet()) {
                    writer.name(((String) entry.getKey()).getBytes(StandardCharsets.UTF_8));
                    write(writer, entry.getValue());
                }
                writer.endObject();
            }
            default -> writer.nullValue();
        }
    }

    private static final JsonReader.Builder<Object, List<Object>, Map<String, Object>> BUILDER = new JsonReader.Builder<>() {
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
}
