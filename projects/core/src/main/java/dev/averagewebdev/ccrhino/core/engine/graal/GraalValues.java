// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.core.engine.graal;

import dev.averagewebdev.ccrhino.api.scripting.IFunction;
import dev.averagewebdev.ccrhino.api.scripting.ScriptException;
import dev.averagewebdev.ccrhino.core.engine.ArrayTable;
import dev.averagewebdev.ccrhino.core.engine.JSTable;
import dev.averagewebdev.ccrhino.core.CoreConfig;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyArray;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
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
    private static final int KIND_VIEW = 5;
    private static final int KIND_FUNCTION = 6;
    private static final int KIND_OBJECT = 7;

    private static final Object IN_PROGRESS = new Object();

    private final GraalBridge bridge;
    private final Value runtime;
    private final Value kindOf;
    private final Value viewOf;
    private final Value entriesOf;
    private final Value bytesFrom;
    private final boolean base64;
    private final Value newObject;
    private final Value newArray;
    private final Value defineAll;
    private final Value fillArray;
    final Value undefined;

    GraalValues(GraalBridge bridge, Value runtime) {
        this.bridge = bridge;
        this.runtime = runtime;
        kindOf = runtime.getMember("kindOf");
        viewOf = runtime.getMember("viewOf");
        entriesOf = runtime.getMember("entriesOf");
        bytesFrom = runtime.getMember("bytesFrom");
        base64 = runtime.getMember("base64").asBoolean();
        newObject = runtime.getMember("newObject");
        newArray = runtime.getMember("newArray");
        defineAll = runtime.getMember("defineAll");
        fillArray = runtime.getMember("fillArray");
        undefined = runtime.getMember("undefined");
    }

    /**
     * An opaque JS function passed to Java (an {@link dev.averagewebdev.ccrhino.api.scripting.IArguments} value): a
     * callable handle of its own process only. Deliberately no record, so no reflection (e.g. Rhino's conversion of
     * records, when it reaches another computer in a modem message) can read the value; every other process gets
     * {@code undefined} for it.
     */
    static final class Function {
        private final Value value;

        Function(Value value) {
            this.value = value;
        }

        Value value() {
            return value;
        }

        @Override
        public String toString() {
            return "function";
        }
    }

    // ── JS → Java ───────────────────────────────────────────────────────────────────

    /**
     * Convert a JS value to Java. A function passed itself becomes an opaque {@link Function}; functions nested in
     * objects or arrays are dropped (as on Rhino), so no JS value of this context leaves it inside data. Symbols and big
     * integers become {@code null}.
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
    /**
     * A JS {@code null} inside a structured clone, which keeps it apart from {@code undefined} (a property holding
     * {@code null} stays, one holding {@code undefined} is dropped). Only clones carry it, and only to another process.
     */
    private static final Object CLONED_NULL = new Object() {
        @Override
        public String toString() {
            return "null";
        }
    };

    @Nullable Object toJavaForClone(@Nullable Value value) throws ScriptException {
        return toJava(value, true, new HashMap<>(), 0);
    }

    /**
     * Convert a JS value for another process, like {@link #toJavaForClone}, but a native handle object made by
     * {@link GraalBridge#wrap} (a TTY, a pipe) passes as its Java object, which the other process wraps again.
     */
    @Nullable Object toJavaWithHandles(@Nullable Value value) throws ScriptException {
        handles = true;
        try {
            return toJava(value, true, new HashMap<>(), 0);
        } finally {
            handles = false;
        }
    }

    private boolean handles;

    private @Nullable Object toJava(@Nullable Value value, boolean clone, Map<Value, Object> seen, int depth) throws ScriptException {
        if (value == null) return null;
        // Polyglot null is null or undefined: only a nested null survives a clone.
        if (value.isNull()) return clone && depth > 0 && !"undefined".equals(value.toString()) ? CLONED_NULL : null;
        if (value.isBoolean()) return value.asBoolean();
        if (value.isString()) return value.asString();
        if (value.isNumber()) {
            if (value.fitsInLong()) return value.asLong();
            var d = value.asDouble();
            var l = (long) d;
            if (d == l) return l;
            return d;
        }

        // Binary data (ArrayBuffer, typed arrays, DataView): the engine's own buffer, whatever a script redefined.
        if (value.hasBufferElements()) return bytesOf(value, 0, value.getBufferSize());

        var kind = kindOf.execute(value).asInt();
        switch (kind) {
            case KIND_VIEW -> {
                var view = viewOf.execute(value);
                var buffer = view.getArrayElement(0);
                if (!buffer.hasBufferElements()) throw new ScriptException("Cannot read binary data");
                return bytesOf(buffer, view.getArrayElement(1).asLong(), view.getArrayElement(2).asLong());
            }
            case KIND_FUNCTION -> {
                if (clone) throw dataClone("function");
                return depth == 0 ? new Function(value) : null;
            }
            case KIND_ARRAY, KIND_OBJECT -> {
                if (handles && kind == KIND_OBJECT) {
                    var target = bridge.handleTarget(value);
                    if (target != null) return target;
                }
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

        var entries = entriesOf.execute(value);
        var size = entries.getArraySize();
        Map<Object, Object> result;
        if (array) {
            var length = entries.getArrayElement(0).asLong();
            var table = new ArrayTable(length);
            // A structured clone keeps cycles: the table is known before its items are converted.
            seen.put(value, clone ? table : IN_PROGRESS);
            for (long i = 1; i + 1 < size; i += 2) {
                var index = Long.parseLong(entries.getArrayElement(i).asString());
                var converted = toJava(entries.getArrayElement(i + 1), clone, seen, depth + 1);
                if (converted != null) table.put(index + 1, converted);
            }
            result = table;
        } else {
            var table = new JSTable();
            seen.put(value, clone ? table : IN_PROGRESS);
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

    private static ByteBuffer bytesOf(Value buffer, long offset, long size) throws ScriptException {
        if (size < 0 || size > CoreConfig.jsMaxArrayBufferSize) throw new ScriptException("Binary data too large");
        if (offset < 0 || offset + size > buffer.getBufferSize()) throw new ScriptException("Cannot read binary data");
        var bytes = new byte[(int) size];
        if (size > 0) buffer.readBuffer(offset, bytes, 0, (int) size);
        return ByteBuffer.wrap(bytes).asReadOnlyBuffer();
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
        if (value.hasBufferElements()) return "ArrayBuffer";
        return switch (kindOf.execute(value).asInt()) {
            case KIND_FUNCTION -> "function";
            case KIND_VIEW -> "ArrayBufferView";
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
        if (results[0] == null) return context().asValue(null);
        return toJs(results[0], promises);
    }

    /** Convert a Java value; {@code null} and objects without script methods become {@code null} / undefined. */
    Value toJs(@Nullable Object java, boolean promises) {
        var value = toJs(java, promises, new IdentityHashMap<>());
        return value == null ? undefined : value;
    }

    private org.graalvm.polyglot.Context context() {
        return runtime.getContext();
    }

    private @Nullable Value toJs(@Nullable Object java, boolean promises, IdentityHashMap<Object, Value> seen) {
        var context = context();
        if (java == null) return context.asValue(null);
        if (java == CLONED_NULL) return context.asValue(null);
        if (java instanceof Boolean || java instanceof String) return context.asValue(java);
        if (java instanceof Character c) return context.asValue(c.toString());
        if (java instanceof Number n) return context.asValue(n.doubleValue());
        if (java instanceof byte[] bytes) return bytes(bytes);
        if (java instanceof ByteBuffer buffer) {
            var bytes = new byte[buffer.remaining()];
            buffer.get(buffer.position(), bytes);
            return bytes(bytes);
        }
        // A JS value of another process (e.g. inside a modem message) cannot cross: it is dropped.
        if (java instanceof Value value) return ownValue(value);
        if (java instanceof Function function) return ownValue(function.value());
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
            var array = newArray.execute();
            seen.put(java, array);
            var length = table.length();
            var items = new ArrayList<@Nullable Object>();
            for (var entry : table.entrySet()) {
                if (!(entry.getKey() instanceof Long key) || key < 1 || key > length || key > Integer.MAX_VALUE) continue;
                var index = (int) (key - 1);
                while (items.size() <= index) items.add(undefined);
                items.set(index, toJs(entry.getValue(), promises, seen));
            }
            return fillArray.execute(array, ProxyArray.fromList(items), (double) length);
        }
        if (java instanceof Map<?, ?> map) {
            var object = newObject.execute();
            seen.put(java, object);
            var names = new ArrayList<Object>();
            var values = new ArrayList<Object>();
            for (var entry : map.entrySet()) {
                var key = entry.getKey();
                if (key == null) continue;
                names.add(key instanceof Number n && n.doubleValue() == n.longValue() ? Long.toString(n.longValue()) : key.toString());
                values.add(toJs(entry.getValue(), promises, seen));
            }
            return defineAll.execute(object, ProxyArray.fromList(names), ProxyArray.fromList(values));
        }
        if (java instanceof IFunction function) return bridge.function(function);
        if (java.getClass().isRecord()) {
            var object = newObject.execute();
            seen.put(java, object);
            var names = new ArrayList<Object>();
            var values = new ArrayList<Object>();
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
                names.add(component.getName());
                values.add(toJs(value, promises, seen));
            }
            return defineAll.execute(object, ProxyArray.fromList(names), ProxyArray.fromList(values));
        }
        return bridge.wrap(java, promises);
    }

    private Value toJsArray(Object java, Object[] items, boolean promises, IdentityHashMap<Object, Value> seen) {
        var array = newArray.execute();
        seen.put(java, array);
        var values = new ArrayList<Object>(items.length);
        for (var item : items) values.add(toJs(item, promises, seen));
        return fillArray.execute(array, ProxyArray.fromList(values), (double) items.length);
    }

    private Value bytes(byte[] bytes) {
        return base64
            ? bytesFrom.execute(Base64.getEncoder().encodeToString(bytes), true)
            : bytesFrom.execute(new String(bytes, StandardCharsets.ISO_8859_1), false);
    }

    private Value ownValue(Value value) {
        return value.getContext() == context() ? value : undefined;
    }

    /** Convert event arguments for a listener of this process. */
    Value[] toJsArguments(@Nullable Object @Nullable [] arguments) {
        if (arguments == null) return new Value[0];
        var out = new Value[arguments.length];
        for (var i = 0; i < arguments.length; i++) out[i] = toJs(arguments[i], false);
        return out;
    }
}
