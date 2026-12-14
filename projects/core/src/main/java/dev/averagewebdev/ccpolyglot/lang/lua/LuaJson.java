// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.core.json.JsonException;
import dev.averagewebdev.ccpolyglot.core.json.JsonReader;
import dev.averagewebdev.ccpolyglot.core.json.JsonWriter;
import org.squiddev.cobalt.*;

import java.util.ArrayList;
import java.util.IdentityHashMap;

/**
 * Lua's {@code json} ({@code internal/json}, wrapped by {@code /rom/lib/json.lua}): JSON straight to and from Cobalt
 * tables over {@link JsonReader} / {@link JsonWriter}, without the value model, which knows neither JSON's null nor an
 * empty array. The sentinels ({@code json.null}, {@code json.empty_array}, {@code json.array_mt}) are the Lua module's
 * tables, passed in on each call.
 * <p>
 * A failure is returned, not raised ({@code false, kind, message, offset, line, column}), so that the Lua side raises
 * it as an error object.
 */
final class LuaJson {
    /** How deep {@code encode} follows tables, as cjson's default. */
    static final int MAX_ENCODE_DEPTH = 128;

    private LuaJson() {
    }

    /** {@code decode(text, null, array_mt)} → {@code true, value} or a failure. */
    static Varargs decode(LuaValue text, LuaValue nullValue, LuaValue arrayMt) throws LuaError {
        var meta = arrayMt.checkTable();
        try {
            var value = JsonReader.parse(LuaValues.bytes(text.checkLuaString()), new Builder(nullValue, meta));
            return ValueFactory.varargsOf(Constants.TRUE, value);
        } catch (JsonException e) {
            return failure(e);
        }
    }

    /** {@code encode(value, indent, null, empty_array, array_mt)} → {@code true, text} or a failure. */
    static Varargs encode(Varargs args) throws LuaError {
        var indent = args.arg(2);
        var writer = switch (indent.type()) {
            case Constants.TNIL -> JsonWriter.compact();
            case Constants.TNUMBER -> JsonWriter.indented(indent.checkInteger());
            default -> JsonWriter.indented(LuaValues.text(indent.checkLuaString()));
        };
        var encoder = new Encoder(writer, args.arg(3), args.arg(4), args.arg(5));
        try {
            encoder.value(args.arg(1));
            return ValueFactory.varargsOf(Constants.TRUE, ValueFactory.valueOf(writer.toBytes()));
        } catch (JsonException e) {
            return failure(e);
        }
    }

    private static Varargs failure(JsonException e) {
        return ValueFactory.varargsOf(new LuaValue[]{
            Constants.FALSE, ValueFactory.valueOf(e.kind().name()), LuaValues.utf8(java.util.Objects.requireNonNullElse(e.getMessage(), "")),
            ValueFactory.valueOf(e.offset()), ValueFactory.valueOf(e.line()), ValueFactory.valueOf(e.column()),
        });
    }

    private static LuaValue number(long value) {
        return value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE
            ? ValueFactory.valueOf((int) value) : ValueFactory.valueOf((double) value);
    }

    /** Every array gets {@code array_mt}, so that {@code []} comes back as {@code []}. */
    private record Builder(LuaValue nullValue, LuaTable arrayMt) implements JsonReader.Builder<LuaValue, LuaTable, LuaTable> {
        @Override
        public LuaValue nullValue() {
            return nullValue;
        }

        @Override
        public LuaValue bool(boolean value) {
            return ValueFactory.valueOf(value);
        }

        @Override
        public LuaValue integer(long value) {
            return number(value);
        }

        @Override
        public LuaValue number(double value) {
            return ValueFactory.valueOf(value);
        }

        @Override
        public LuaValue string(byte[] utf8) {
            return ValueFactory.valueOf(utf8);
        }

        @Override
        public LuaTable startArray() {
            var table = new LuaTable();
            table.setMetatable(null, arrayMt);
            return table;
        }

        @Override
        public void add(LuaTable array, LuaValue item) {
            array.rawset(array.length() + 1, item);
        }

        @Override
        public LuaValue endArray(LuaTable array) {
            return array;
        }

        @Override
        public LuaTable startObject() {
            return new LuaTable();
        }

        @Override
        public void put(LuaTable object, byte[] key, LuaValue value) {
            // A string key needs none of rawset's checks (nil, NaN).
            object.rawsetImpl(ValueFactory.valueOf(key), value);
        }

        @Override
        public LuaValue endObject(LuaTable object) {
            return object;
        }
    }

    private static final class Encoder {
        private final JsonWriter writer;
        private final LuaValue nullValue;
        private final LuaValue emptyArray;
        private final LuaValue arrayMt;
        private final IdentityHashMap<LuaTable, Boolean> path = new IdentityHashMap<>();

        Encoder(JsonWriter writer, LuaValue nullValue, LuaValue emptyArray, LuaValue arrayMt) {
            this.writer = writer;
            this.nullValue = nullValue;
            this.emptyArray = emptyArray;
            this.arrayMt = arrayMt;
        }

        void value(LuaValue value) throws JsonException, LuaError {
            switch (value.type()) {
                case Constants.TNIL -> writer.nullValue();
                case Constants.TBOOLEAN -> writer.bool(value.toBoolean());
                case Constants.TNUMBER -> writer.number(value.toDouble());
                case Constants.TSTRING -> writer.string(LuaValues.bytes((LuaString) value));
                case Constants.TTABLE -> table((LuaTable) value);
                default -> throw new JsonException(JsonException.Kind.VALUE, "Cannot write a " + value.typeName() + " as JSON");
            }
        }

        private void table(LuaTable table) throws JsonException, LuaError {
            if (table == nullValue) {
                writer.nullValue();
                return;
            }
            if (table == emptyArray) {
                writer.startArray();
                writer.endArray();
                return;
            }
            if (path.containsKey(table)) {
                throw new JsonException(JsonException.Kind.CYCLE, "Converting circular structure to JSON");
            }
            if (path.size() >= MAX_ENCODE_DEPTH) {
                throw new JsonException(JsonException.Kind.VALUE, "Cannot write JSON nested more than " + MAX_ENCODE_DEPTH + " deep");
            }
            path.put(table, true);
            try {
                var length = table.length();
                var size = table.size();
                var marked = table.getMetatable(null) == arrayMt;
                if (length > 0 && size == length || size == 0 && marked) {
                    array(table, length);
                } else if (marked || size > 0 && sparse(table)) {
                    throw new JsonException(JsonException.Kind.VALUE,
                        "Cannot write an array with holes as JSON (use json.null for a missing item)");
                } else {
                    object(table);
                }
            } finally {
                path.remove(table);
            }
        }

        private void array(LuaTable table, int length) throws JsonException, LuaError {
            writer.startArray();
            for (var i = 1; i <= length; i++) value(table.rawget(i));
            writer.endArray();
        }

        /** Whether every key is a positive integer: a list with holes, not an object. */
        private static boolean sparse(LuaTable table) throws LuaError {
            LuaValue key = Constants.NIL;
            while (true) {
                key = table.next(key).first();
                if (key.isNil()) return true;
                if (key.type() != Constants.TNUMBER) return false;
                var number = key.toDouble();
                if (number < 1 || number != Math.rint(number)) return false;
            }
        }

        private void object(LuaTable table) throws JsonException, LuaError {
            var members = new ArrayList<Member>(table.size());
            LuaValue key = Constants.NIL;
            while (true) {
                var next = table.next(key);
                key = next.first();
                if (key.isNil()) break;
                members.add(new Member(name(key), next.arg(2)));
            }
            members.sort((a, b) -> java.util.Arrays.compareUnsigned(a.name, b.name));
            writer.startObject();
            for (var member : members) {
                writer.name(member.name);
                value(member.value);
            }
            writer.endObject();
        }

        /** A member's name: strings as they are, numbers as JavaScript writes them (cjson, JSON.stringify). */
        private static byte[] name(LuaValue key) throws JsonException {
            return switch (key.type()) {
                case Constants.TSTRING -> LuaValues.bytes((LuaString) key);
                case Constants.TNUMBER -> {
                    var writer = JsonWriter.compact();
                    writer.number(key.toDouble());
                    yield writer.toBytes();
                }
                default -> throw new JsonException(JsonException.Kind.VALUE,
                    "Cannot write a table with a " + key.typeName() + " key as JSON");
            };
        }

        private record Member(byte[] name, LuaValue value) {
        }
    }
}
