// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.lua;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Callable;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.KeyedValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.SetValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.jspecify.annotations.Nullable;
import org.squiddev.cobalt.Constants;
import org.squiddev.cobalt.LuaError;
import org.squiddev.cobalt.LuaInteger;
import org.squiddev.cobalt.LuaString;
import org.squiddev.cobalt.LuaTable;
import org.squiddev.cobalt.LuaValue;
import org.squiddev.cobalt.ValueFactory;
import org.squiddev.cobalt.function.LuaFunction;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;

/**
 * Lua values ⇄ {@link ScriptValue} (D2), as CC: Tweaked converts them:
 * <ul>
 *     <li>a list is a sequence table from 1, a map a table with string keys; a Lua table is a list when its keys are
 *     exactly {@code 1..n} ({@code n > 0}) or its metatable has a true {@code __list} (an empty list), otherwise a map
 *     whose number and boolean keys become strings, or, if its metatable has a true {@code __keyed}, a
 *     {@link KeyedValue} whose keys keep their types (CraftOS's modem messages, as CC sends them);</li>
 *     <li>numbers: an integral double within ±2⁵³ is an {@link Int}, any other a {@link Float};</li>
 *     <li>strings are byte strings: text is UTF-8 and bytes are the string's bytes; a Lua string comes back as
 *     {@link Text} when it is valid UTF-8, otherwise as {@link Bytes} (design question Q11 of Phase 20);</li>
 *     <li>a handle (a Java object with script methods) is the table its {@code handles} function makes, and that table
 *     converts back to the same handle.</li>
 * </ul>
 */
final class LuaValues {
    private static final ScriptValue.Limits LIMITS = ScriptValue.Limits.DEFAULT;
    private static final double MAX_SAFE_INTEGER = 9007199254740991.0;

    /** How handles cross: the table of a Java object, and the Java object behind a table (or {@code null}). */
    interface Handles {
        LuaValue toLua(Handle handle) throws LuaError;

        @Nullable Object target(LuaTable table);

        /** A Java function as a Lua function; {@code owner}: the table it is a field of, which a ":" call drops. */
        LuaValue function(IFunction function, @Nullable LuaTable owner);
    }

    static final Handles NO_HANDLES = new Handles() {
        @Override
        public LuaValue toLua(Handle handle) throws LuaError {
            throw new LuaError("Cannot convert a " + handle.target().getClass().getSimpleName() + " to Lua");
        }

        @Override
        public LuaValue function(IFunction function, @Nullable LuaTable owner) {
            return Constants.NIL;
        }

        @Override
        public @Nullable Object target(LuaTable table) {
            return null;
        }
    };

    private final Handles handles;

    LuaValues(Handles handles) {
        this.handles = handles;
    }

    // ── ScriptValue → Lua ───────────────────────────────────────────────────────────

    LuaValue toLua(ScriptValue value) throws LuaError {
        return switch (value) {
            case Absent ignored -> Constants.NIL;
            case Bool bool -> ValueFactory.valueOf(bool.value());
            case Int integer -> LuaInteger.valueOf(integer.value());
            case Float number -> ValueFactory.valueOf(number.value());
            case Text text -> utf8(text.value());
            case Bytes bytes -> ValueFactory.valueOf(bytes.toByteArray());
            case ListValue list -> {
                var table = new LuaTable(list.size(), 0);
                for (var i = 0; i < list.size(); i++) table.rawset(i + 1, toLua(list.get(i)));
                yield table;
            }
            case MapValue map -> {
                var table = new LuaTable(0, map.size());
                for (var entry : map.entries().entrySet()) {
                    var item = entry.getValue();
                    table.rawset(entry.getKey(), item instanceof Callable callable && callable.function() != null
                        ? handles.function(callable.function(), table) : toLua(item));
                }
                yield table;
            }
            case KeyedValue map -> {
                var table = new LuaTable(0, map.size());
                for (var entry : map.entries().entrySet()) table.rawset(toLua(entry.getKey()), toLua(entry.getValue()));
                yield table;
            }
            // A set is a table mapping each item to true.
            case SetValue set -> {
                var table = new LuaTable(0, set.size());
                for (var item : set) table.rawset(toLua(item), Constants.TRUE);
                yield table;
            }
            case Handle handle -> handles.toLua(handle);
            case Callable callable -> callable.target() instanceof LuaFunction function ? function
                : callable.function() != null ? handles.function(callable.function(), null) : Constants.NIL;
        };
    }

    // ── Lua → ScriptValue ───────────────────────────────────────────────────────────

    ScriptValue toValue(LuaValue value) throws ScriptException {
        return toValue(value, new Walk(), 0);
    }

    /** The tables on the current path (cycles) and how many values were made (the limit). */
    private static final class Walk {
        final IdentityHashMap<LuaTable, Boolean> path = new IdentityHashMap<>();
        int count;
    }

    private ScriptValue toValue(LuaValue value, Walk walk, int depth) throws ScriptException {
        if (++walk.count > LIMITS.maxValues()) throw limit("Cannot convert a value: too many values");
        return switch (value.type()) {
            case Constants.TNIL -> Absent.INSTANCE;
            case Constants.TBOOLEAN -> Bool.of(value.toBoolean());
            case Constants.TNUMBER -> number(value);
            case Constants.TSTRING -> string((LuaString) value);
            case Constants.TFUNCTION -> Callable.guest(value);
            case Constants.TTABLE -> table((LuaTable) value, walk, depth);
            default -> throw new ScriptException(ScriptError.of(ScriptError.Kind.ARGUMENT_TYPE,
                "Cannot convert a " + value.typeName() + " to a value"));
        };
    }

    private static ScriptValue number(LuaValue value) {
        if (value instanceof LuaInteger) return Int.of(value.toInteger());
        var number = value.toDouble();
        if (number == Math.rint(number) && Math.abs(number) <= MAX_SAFE_INTEGER) return Int.of((long) number);
        return new Float(number);
    }

    private ScriptValue table(LuaTable table, Walk walk, int depth) throws ScriptException {
        var target = handles.target(table);
        if (target != null) return Handle.of(target);
        if (walk.path.containsKey(table)) throw new ScriptException("Cannot convert a recursive table");
        if (depth >= LIMITS.maxDepth()) throw limit("Cannot convert a value: nested too deeply");
        walk.path.put(table, true);
        try {
            var length = table.length();
            if (length > 0 && table.size() == length || length == 0 && table.size() == 0 && marked(table, "__list")) {
                var list = ListValue.builder(length);
                for (var i = 1; i <= length; i++) list.add(toValue(table.rawget(i), walk, depth + 1));
                return list.build();
            }
            if (marked(table, "__keyed")) return keyed(table, walk, depth);
            var map = MapValue.builder(table.size());
            LuaValue key = Constants.NIL;
            while (true) {
                var next = next(table, key);
                key = next[0];
                if (key.isNil()) break;
                var name = key(key);
                if (name != null) map.put(name, toValue(next[1], walk, depth + 1));
            }
            return map.build();
        } finally {
            walk.path.remove(table);
        }
    }

    /**
     * Whether {@code table}'s metatable has a true {@code field}: {@code __list} (a list, even when empty) or
     * {@code __keyed} (a map whose keys keep their types).
     */
    private static boolean marked(LuaTable table, String field) {
        var meta = table.getMetatable(null);
        return meta != null && meta.rawget(field).toBoolean();
    }

    /** A table as a {@link KeyedValue}: number, string and boolean keys as they are, other keys left out. */
    private ScriptValue keyed(LuaTable table, Walk walk, int depth) throws ScriptException {
        var entries = new LinkedHashMap<ScriptValue, ScriptValue>(table.size() * 2);
        LuaValue key = Constants.NIL;
        while (true) {
            var next = next(table, key);
            key = next[0];
            if (key.isNil()) break;
            var type = key.type();
            if (type != Constants.TNUMBER && type != Constants.TSTRING && type != Constants.TBOOLEAN) continue;
            entries.put(toValue(key, walk, depth + 1), toValue(next[1], walk, depth + 1));
        }
        return KeyedValue.of(entries);
    }

    private static LuaValue[] next(LuaTable table, LuaValue key) throws ScriptException {
        try {
            var next = table.next(key);
            return new LuaValue[]{ next.first(), next.arg(2) };
        } catch (LuaError e) {
            throw new ScriptException(e.getMessage());
        }
    }

    /** A map key: strings as they are, numbers and booleans as their text; other keys are left out. */
    private static @Nullable String key(LuaValue key) {
        return switch (key.type()) {
            case Constants.TSTRING -> text(key);
            case Constants.TNUMBER -> key.toDouble() == Math.rint(key.toDouble()) ? Long.toString((long) key.toDouble()) : key.toString();
            case Constants.TBOOLEAN -> Boolean.toString(key.toBoolean());
            default -> null;
        };
    }

    private static ScriptException limit(String message) {
        return new ScriptException(ScriptError.of(ScriptError.Kind.LIMIT, message));
    }

    // ── Names ───────────────────────────────────────────────────────────────────────

    /** The Lua name of a neutral type, for messages ({@code nothing} → {@code nil}, a list or map → {@code table}). */
    static String luaTypeName(String neutral) {
        return switch (neutral) {
            case "nothing" -> "nil";
            case "list", "map" -> "table";
            case "bytes", "text" -> "string";
            default -> neutral;
        };
    }

    /** The bytes of a Lua string. */
    static byte[] bytes(LuaString string) {
        var bytes = new byte[string.length()];
        string.copyTo(0, bytes, 0, bytes.length);
        return bytes;
    }

    /** UTF-8 text as a Lua string of its bytes (what a CC program reads from a file). */
    static LuaString utf8(String text) {
        return ValueFactory.valueOf(text.getBytes(StandardCharsets.UTF_8));
    }

    /** A Lua string as text if it is valid UTF-8, otherwise as its bytes. */
    static ScriptValue string(LuaString string) {
        var bytes = bytes(string);
        try {
            return Text.of(StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString());
        } catch (CharacterCodingException e) {
            return Bytes.of(bytes);
        }
    }

    /** A Lua value as text for a message or a name: a string decoded as UTF-8 (bad bytes replaced), else its tostring. */
    static String text(LuaValue value) {
        return value instanceof LuaString string ? new String(bytes(string), StandardCharsets.UTF_8) : value.toString();
    }
}
