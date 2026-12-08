// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.IFunction;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.engine.ArrayTable;
import dev.averagewebdev.ccrhino.core.engine.JSTable;
import org.graalvm.polyglot.Value;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Java ⇄ JS values of one GraalJS process, with the rules of {@code JSValues} (Rhino): numbers as {@link Long} when
 * integral else {@link Double}, arrays as {@link ArrayTable}, objects as {@link JSTable} (own enumerable data
 * properties only, so no user code runs), binary data as a read-only {@link ByteBuffer} copy. Back: binary data as a
 * {@code Uint8Array}, records and maps as objects, collections as arrays, objects with script methods as plain JS
 * objects of wrapped functions ({@link GraalBridge#wrap}).
 * <p>
 * Every JS value is made by the process's runtime ({@code runtime.js}) or by {@link Value} operations on its own
 * context: no host object reaches a script.
 */
final class GraalValues {
    /** How deep a value may be nested, as on Rhino. */
    static final int MAX_DEPTH = 128;

    private static final int KIND_NOTHING = 0;
    private static final int KIND_ARRAY = 4;
    private static final int KIND_BINARY = 5;
    private static final int KIND_FUNCTION = 6;
    private static final int KIND_OBJECT = 7;

    private static final Object IN_PROGRESS = new Object();

    private final GraalBridge bridge;
    private final Value runtime;
    private final Value kindOf;
    private final Value binaryOf;
    private final Value entriesOf;
    private final Value bytesFromLatin1;
    private final Value newObject;
    private final Value newArray;
    final Value undefined;

    GraalValues(GraalBridge bridge, Value runtime) {
        this.bridge = bridge;
        this.runtime = runtime;
        kindOf = runtime.getMember("kindOf");
        binaryOf = runtime.getMember("binaryOf");
        entriesOf = runtime.getMember("entriesOf");
        bytesFromLatin1 = runtime.getMember("bytesFromLatin1");
        newObject = runtime.getMember("newObject");
        newArray = runtime.getMember("newArray");
        undefined = runtime.getMember("undefined");
    }

    /** An opaque JS function passed to Java (an {@link dev.averagewebdev.ccrhino.api.scripting.IArguments} value). */
    record Function(Value value) {
    }

    // ── JS → Java ───────────────────────────────────────────────────────────────────

    /**
     * Convert a JS value to Java. Functions become an opaque {@link Function}, symbols and big integers {@code null}.
     *
     * @throws ScriptException If the value contains a cycle or is nested too deeply.
     */
    @Nullable Object toJava(@Nullable Value value) throws ScriptException {
        return toJava(value, false, new HashMap<>(), 0);
    }

    /**
     * Convert a JS value for another process (a structured clone through Java): a function, symbol or big integer
     * anywhere in it is a {@code DataCloneError}.
     */
    @Nullable Object toJavaForClone(@Nullable Value value) throws ScriptException {
        return toJava(value, true, new HashMap<>(), 0);
    }

    private @Nullable Object toJava(@Nullable Value value, boolean clone, Map<Value, Object> seen, int depth) throws ScriptException {
        if (value == null || value.isNull()) return null;
        if (value.isBoolean()) return value.asBoolean();
        if (value.isString()) return value.asString();
        if (value.isNumber()) {
            if (value.fitsInLong()) return value.asLong();
            var d = value.asDouble();
            var l = (long) d;
            if (d == l) return l;
            return d;
        }

        var kind = kindOf.execute(value).asInt();
        switch (kind) {
            case KIND_BINARY -> {
                var parts = binaryOf.execute(value);
                var buffer = parts.getArrayElement(0);
                var offset = parts.getArrayElement(1).asLong();
                var length = parts.getArrayElement(2).asInt();
                var bytes = new byte[length];
                if (length > 0) buffer.readBuffer(offset, bytes, 0, length);
                return ByteBuffer.wrap(bytes).asReadOnlyBuffer();
            }
            case KIND_FUNCTION -> {
                if (clone) throw dataClone("function");
                return new Function(value);
            }
            case KIND_ARRAY, KIND_OBJECT -> {
                return toJavaTable(value, kind == KIND_ARRAY, clone, seen, depth);
            }
            default -> {
                if (clone && kind != KIND_NOTHING) throw dataClone(value.toString());
                return null;
            }
        }
    }

    private Object toJavaTable(Value value, boolean array, boolean clone, Map<Value, Object> seen, int depth) throws ScriptException {
        var existing = seen.get(value);
        if (existing == IN_PROGRESS) throw new ScriptException("Cannot serialise recursive object");
        if (existing != null) return existing;
        if (depth >= MAX_DEPTH) throw new ScriptException("Cannot serialise object: nested too deeply");
        seen.put(value, IN_PROGRESS);

        var entries = entriesOf.execute(value);
        var size = entries.getArraySize();
        Map<Object, Object> result;
        if (array) {
            var length = entries.getArrayElement(0).asLong();
            var table = new ArrayTable(length);
            for (long i = 1; i + 1 < size; i += 2) {
                var index = Long.parseLong(entries.getArrayElement(i).asString());
                var converted = toJava(entries.getArrayElement(i + 1), clone, seen, depth + 1);
                if (converted != null) table.put(index + 1, converted);
            }
            result = table;
        } else {
            var table = new JSTable();
            for (long i = 0; i + 1 < size; i += 2) {
                var key = entries.getArrayElement(i).asString();
                var converted = toJava(entries.getArrayElement(i + 1), clone, seen, depth + 1);
                if (converted != null) table.put(key, converted);
            }
            result = table;
        }
        seen.put(value, result);
        return result;
    }

    private static ScriptException dataClone(String what) {
        return new ScriptException(what + " could not be cloned.", Map.of("name", "DataCloneError", "code", 25));
    }

    /** The type name of a JS value for error messages: {@code typeof}, but {@code null} is "null". */
    String typeOf(@Nullable Value value) {
        if (value == null) return "undefined";
        if (value.isNull()) return value.equals(undefined) ? "undefined" : "null";
        if (value.isBoolean()) return "boolean";
        if (value.isNumber()) return "number";
        if (value.isString()) return "string";
        return switch (kindOf.execute(value).asInt()) {
            case KIND_BINARY -> {
                var name = value.getMetaObject();
                yield name == null ? "object" : name.getMetaSimpleName();
            }
            case KIND_FUNCTION -> "function";
            default -> "object";
        };
    }

    // ── Java → JS ───────────────────────────────────────────────────────────────────

    /**
     * Convert a method's result: no result is {@code undefined}, a {@code null} result {@code null}.
     *
     * @param promises Whether objects with script methods get promise-returning methods (a {@code /promises} call).
     */
    Value toJsResult(@Nullable Object @Nullable [] results, boolean promises) {
        if (results == null || results.length == 0) return undefined;
        if (results[0] == null) return runtime.getContext().asValue(null);
        return toJs(results[0], promises);
    }

    /** Convert a Java value; {@code null} and objects without script methods become {@code null} / undefined. */
    Value toJs(@Nullable Object java, boolean promises) {
        var value = toJs(java, promises, new IdentityHashMap<>());
        return value == null ? undefined : value;
    }

    private @Nullable Value toJs(@Nullable Object java, boolean promises, IdentityHashMap<Object, Value> seen) {
        var context = runtime.getContext();
        if (java == null) return context.asValue(null);
        if (java instanceof Boolean || java instanceof String) return context.asValue(java);
        if (java instanceof Character c) return context.asValue(c.toString());
        if (java instanceof Number n) return context.asValue(n.doubleValue());
        if (java instanceof byte[] bytes) return bytesFromLatin1.execute(new String(bytes, StandardCharsets.ISO_8859_1));
        if (java instanceof ByteBuffer buffer) {
            var bytes = new byte[buffer.remaining()];
            buffer.get(buffer.position(), bytes);
            return bytesFromLatin1.execute(new String(bytes, StandardCharsets.ISO_8859_1));
        }
        if (java instanceof Value value) return value;
        if (java instanceof Function function) return function.value();
        if (java instanceof Enum<?> e) return context.asValue(e.name());

        var existing = seen.get(java);
        if (existing != null) return existing;
        var result = toJsTable(java, promises, seen);
        if (!(java instanceof JSTable)) seen.remove(java);
        return result;
    }

    private @Nullable Value toJsTable(Object java, boolean promises, IdentityHashMap<Object, Value> seen) {
        if (java instanceof Object[] items) return toJsArray(java, items, promises, seen);
        if (java instanceof Collection<?> collection) return toJsArray(java, collection.toArray(), promises, seen);
        if (java instanceof ArrayTable table) {
            var array = newArray.execute(0);
            seen.put(java, array);
            for (var entry : table.entrySet()) {
                if (!(entry.getKey() instanceof Long key) || key < 1 || key > table.length()) continue;
                array.setArrayElement(key - 1, toJs(entry.getValue(), promises, seen));
            }
            array.putMember("length", (double) table.length());
            return array;
        }
        if (java instanceof Map<?, ?> map) {
            var object = newObject.execute();
            seen.put(java, object);
            for (var entry : map.entrySet()) {
                var key = entry.getKey();
                if (key == null) continue;
                var name = key instanceof Number n && n.doubleValue() == n.longValue() ? Long.toString(n.longValue()) : key.toString();
                object.putMember(name, toJs(entry.getValue(), promises, seen));
            }
            return object;
        }
        if (java instanceof IFunction function) return bridge.function(function);
        if (java.getClass().isRecord()) {
            var object = newObject.execute();
            seen.put(java, object);
            for (var component : java.getClass().getRecordComponents()) {
                Object value;
                try {
                    // A non-public record of another package (JSValues, in core.engine, reaches its own nestmates).
                    var accessor = component.getAccessor();
                    if (!accessor.canAccess(java)) accessor.trySetAccessible();
                    value = accessor.invoke(java);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("Cannot read record component " + component, e);
                }
                object.putMember(component.getName(), toJs(value, promises, seen));
            }
            return object;
        }
        return bridge.wrap(java, promises);
    }

    private Value toJsArray(Object java, Object[] items, boolean promises, IdentityHashMap<Object, Value> seen) {
        var array = newArray.execute(0);
        seen.put(java, array);
        for (var i = 0; i < items.length; i++) array.setArrayElement(i, toJs(items[i], promises, seen));
        return array;
    }

    /** Convert event arguments for a listener of this process. */
    Value[] toJsArguments(@Nullable Object @Nullable [] arguments) {
        if (arguments == null) return new Value[0];
        var out = new Value[arguments.length];
        for (var i = 0; i < arguments.length; i++) out[i] = toJs(arguments[i], false);
        return out;
    }
}
