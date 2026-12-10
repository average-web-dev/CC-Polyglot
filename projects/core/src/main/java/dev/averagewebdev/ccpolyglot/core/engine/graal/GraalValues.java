// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.engine.graal;

import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Callable;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyArray;
import org.jspecify.annotations.Nullable;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.AbstractList;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.RandomAccess;
import java.util.Set;

/**
 * Java ⇄ JS values of one GraalJS process.
 * <p>
 * JS → Java, for the arguments of native methods ({@link #toJava}): numbers as {@link Long} when integral else
 * {@link Double}, arrays as unmodifiable {@link List}s (indexed from 0, holes are {@code null}), objects as
 * unmodifiable insertion-ordered {@link Map}s (own enumerable data properties only, so no user code runs), binary data
 * as a read-only {@link ByteBuffer} copy. JS → {@link ScriptValue}, for values that cross to other processes or
 * computers ({@link #toValue}). Back ({@link #toJs}): binary data as a {@code Uint8Array}, records, maps and
 * {@link MapValue}s as objects, collections and {@link ListValue}s as arrays, objects with script methods (and
 * {@link Handle}s) as plain JS objects of wrapped functions ({@link GraalBridge#wrap}).
 * <p>
 * Every JS value is made by the process's runtime ({@code runtime.js}) or by {@link Value} operations on its own
 * context: no host object reaches a script.
 */
final class GraalValues {
    private static final ScriptValue.Limits LIMITS = ScriptValue.Limits.DEFAULT;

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
     * An opaque JS function passed to Java (an {@link dev.averagewebdev.ccpolyglot.api.scripting.IArguments} value or
     * the target of a {@link Callable#guest guest Callable}): a callable handle of its own process only. Deliberately
     * no record, so no reflection (e.g. the conversion of records, when it reaches another computer in a modem
     * message) can read the value; every other process gets {@code undefined} for it.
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

    /** A JS array as {@link #toJava} gives it to Java: unmodifiable, holes {@code null}. */
    private static final class JsList extends AbstractList<@Nullable Object> implements RandomAccess {
        private final @Nullable Object[] items;

        JsList(@Nullable Object[] items) {
            this.items = items;
        }

        @Override
        public @Nullable Object get(int index) {
            return items[index];
        }

        @Override
        public int size() {
            return items.length;
        }
    }

    /** A JS object as {@link #toJava} gives it to Java: unmodifiable, in property order. */
    private static final class JsMap extends AbstractMap<String, Object> {
        private final Map<String, Object> entries;

        JsMap(LinkedHashMap<String, Object> entries) {
            this.entries = Collections.unmodifiableMap(entries);
        }

        @Override
        public Set<Entry<String, Object>> entrySet() {
            return entries.entrySet();
        }

        @Override
        public @Nullable Object get(@Nullable Object key) {
            return entries.get(key);
        }

        @Override
        public boolean containsKey(@Nullable Object key) {
            return entries.containsKey(key);
        }

        @Override
        public int size() {
            return entries.size();
        }
    }

    /** What {@link #toValue} does with values that are not data. */
    enum Mode {
        /**
         * A native parameter that takes any value (a modem payload): a function passed itself is a guest
         * {@link Callable}, functions nested in data are dropped, symbols and big integers are absent.
         */
        ARGUMENT,
        /** A structured clone for another process: a function, symbol or big integer anywhere is a DataCloneError. */
        CLONE,
        /** {@link #CLONE}, but a native handle object made by {@link GraalBridge#wrap} (a TTY, a pipe) is a {@link Handle}. */
        CLONE_WITH_HANDLES,
    }

    /** The state of one conversion: the limits, and the containers on the current path (cycles). */
    private static final class Walk {
        final Map<Value, Object> seen = new HashMap<>();
        int count;

        void count(long more) throws ScriptException {
            count += (int) Math.min(more, Integer.MAX_VALUE);
            if (count > LIMITS.maxValues() || count < 0) {
                throw new ScriptException(ScriptError.of(ScriptError.Kind.LIMIT, "Cannot serialise object: too many values"));
            }
        }
    }

    // ── JS → Java ───────────────────────────────────────────────────────────────────

    /**
     * Convert a JS value to plain Java. A function passed itself becomes an opaque {@link Function}; functions nested in
     * objects or arrays are dropped, so no JS value of this context leaves it inside data. Symbols and big integers
     * become {@code null}; properties holding {@code null} or {@code undefined} are left out.
     *
     * @throws ScriptException If the value contains a cycle, is nested too deeply or is too large.
     */
    @Nullable Object toJava(@Nullable Value value) throws ScriptException {
        return toJava(value, new Walk(), 0);
    }

    private @Nullable Object toJava(@Nullable Value value, Walk walk, int depth) throws ScriptException {
        if (value == null || value.isNull()) return null;
        if (value.isBoolean()) return value.asBoolean();
        if (value.isString()) return value.asString();
        if (value.isNumber()) return number(value);

        // Binary data (ArrayBuffer, typed arrays, DataView): the engine's own buffer, whatever a script redefined.
        if (value.hasBufferElements()) return ByteBuffer.wrap(bytesOf(value, 0, value.getBufferSize())).asReadOnlyBuffer();

        var kind = kindOf.execute(value).asInt();
        return switch (kind) {
            case KIND_VIEW -> ByteBuffer.wrap(viewBytes(value)).asReadOnlyBuffer();
            case KIND_FUNCTION -> depth == 0 ? new Function(value) : null;
            case KIND_ARRAY, KIND_OBJECT -> {
                var existing = walk.seen.get(value);
                if (existing == IN_PROGRESS) throw new ScriptException("Cannot serialise recursive object");
                if (existing != null) yield existing;
                if (depth >= LIMITS.maxDepth()) throw tooDeep();

                walk.seen.put(value, IN_PROGRESS);
                var entries = entriesOf.execute(value);
                var size = entries.getArraySize();
                Object result;
                if (kind == KIND_ARRAY) {
                    var length = entries.getArrayElement(0).asLong();
                    walk.count(length);
                    var items = new @Nullable Object[(int) length];
                    for (long i = 1; i + 1 < size; i += 2) {
                        var index = Integer.parseInt(entries.getArrayElement(i).asString());
                        items[index] = toJava(entries.getArrayElement(i + 1), walk, depth + 1);
                    }
                    result = new JsList(items);
                } else {
                    walk.count(size / 2);
                    var map = new LinkedHashMap<String, Object>((int) size);
                    for (long i = 0; i + 1 < size; i += 2) {
                        var converted = toJava(entries.getArrayElement(i + 1), walk, depth + 1);
                        if (converted != null) map.put(entries.getArrayElement(i).asString(), converted);
                    }
                    result = new JsMap(map);
                }
                walk.seen.put(value, result);
                yield result;
            }
            default -> null;
        };
    }

    /**
     * Convert a JS value to a {@link ScriptValue}: for a native parameter that takes any value, or a value for another
     * process or computer. {@code null} and {@code undefined} are {@link Absent}; a property holding {@code null} is
     * kept (as {@link Absent}), one holding {@code undefined} is left out; an array's holes and {@code undefined}
     * items are {@link Absent}.
     *
     * @throws ScriptException If the value is cyclic, nested too deeply or too large, or (in a clone) holds something
     *                         that cannot be cloned.
     */
    ScriptValue toValue(@Nullable Value value, Mode mode) throws ScriptException {
        return toValue(value, mode, new Walk(), 0);
    }

    private ScriptValue toValue(@Nullable Value value, Mode mode, Walk walk, int depth) throws ScriptException {
        if (value == null || value.isNull()) return Absent.INSTANCE;
        if (value.isBoolean()) return Bool.of(value.asBoolean());
        if (value.isString()) return Text.of(value.asString());
        if (value.isNumber()) {
            return value.fitsInLong() ? Int.of(value.asLong()) : ScriptValue.number(value.asDouble());
        }
        if (value.hasBufferElements()) return Bytes.adopt(bytesOf(value, 0, value.getBufferSize()));

        var kind = kindOf.execute(value).asInt();
        switch (kind) {
            case KIND_VIEW -> {
                return Bytes.adopt(viewBytes(value));
            }
            case KIND_FUNCTION -> {
                if (mode != Mode.ARGUMENT) throw dataClone("function");
                return depth == 0 ? Callable.guest(new Function(value)) : Absent.INSTANCE;
            }
            case KIND_ARRAY, KIND_OBJECT -> {
                if (mode == Mode.CLONE_WITH_HANDLES && kind == KIND_OBJECT) {
                    var target = bridge.handleTarget(value);
                    if (target != null) return Handle.of(target);
                }
                // Values are trees (D2): a cycle is refused, a shared (non-cyclic) reference becomes a copy.
                if (walk.seen.putIfAbsent(value, IN_PROGRESS) != null) {
                    throw mode == Mode.ARGUMENT ? new ScriptException("Cannot serialise recursive object") : dataClone("circular structure");
                }
                if (depth >= LIMITS.maxDepth()) throw tooDeep();
                try {
                    return kind == KIND_ARRAY ? toListValue(value, mode, walk, depth) : toMapValue(value, mode, walk, depth);
                } finally {
                    walk.seen.remove(value);
                }
            }
            default -> {
                if (mode != Mode.ARGUMENT && kind != KIND_NOTHING) throw dataClone(value.toString());
                return Absent.INSTANCE;
            }
        }
    }

    private ListValue toListValue(Value value, Mode mode, Walk walk, int depth) throws ScriptException {
        var entries = entriesOf.execute(value);
        var size = entries.getArraySize();
        var length = entries.getArrayElement(0).asLong();
        walk.count(length);
        var items = new ScriptValue[(int) length];
        for (long i = 1; i + 1 < size; i += 2) {
            var index = Integer.parseInt(entries.getArrayElement(i).asString());
            items[index] = toValue(entries.getArrayElement(i + 1), mode, walk, depth + 1);
        }
        var builder = ListValue.builder(items.length);
        for (var item : items) builder.add(item == null ? Absent.INSTANCE : item);
        return builder.build();
    }

    private MapValue toMapValue(Value value, Mode mode, Walk walk, int depth) throws ScriptException {
        var entries = entriesOf.execute(value);
        var size = entries.getArraySize();
        walk.count(size / 2);
        var builder = MapValue.builder((int) (size / 2));
        for (long i = 0; i + 1 < size; i += 2) {
            var item = entries.getArrayElement(i + 1);
            // undefined (not null) is left out, as a structured clone of a property holding undefined would keep
            // it but JSON would not: no neutral value tells the two apart.
            if (item.isNull() && isUndefined(item)) continue;
            var converted = toValue(item, mode, walk, depth + 1);
            // A native parameter's data keeps only properties with a value, as the plain conversion does.
            if (mode == Mode.ARGUMENT && converted instanceof Absent) continue;
            builder.put(entries.getArrayElement(i).asString(), converted);
        }
        return builder.build();
    }

    private boolean isUndefined(Value value) {
        return value.equals(undefined) || "undefined".equals(value.toString());
    }

    private static Object number(Value value) {
        if (value.fitsInLong()) return value.asLong();
        var d = value.asDouble();
        var l = (long) d;
        if (d == l) return l;
        return d;
    }

    private byte[] viewBytes(Value value) throws ScriptException {
        var view = viewOf.execute(value);
        var buffer = view.getArrayElement(0);
        if (!buffer.hasBufferElements()) throw new ScriptException("Cannot read binary data");
        return bytesOf(buffer, view.getArrayElement(1).asLong(), view.getArrayElement(2).asLong());
    }

    private static byte[] bytesOf(Value buffer, long offset, long size) throws ScriptException {
        if (size < 0 || size > CoreConfig.jsMaxArrayBufferSize) {
            throw new ScriptException(ScriptError.of(ScriptError.Kind.LIMIT, "Binary data too large"));
        }
        if (offset < 0 || offset + size > buffer.getBufferSize()) throw new ScriptException("Cannot read binary data");
        var bytes = new byte[(int) size];
        if (size > 0) buffer.readBuffer(offset, bytes, 0, (int) size);
        return bytes;
    }

    private static ScriptException tooDeep() {
        return new ScriptException(ScriptError.of(ScriptError.Kind.LIMIT, "Cannot serialise object: nested too deeply"));
    }

    /** The neutral code of a failed structured clone; the JS binding renders it as a {@code DataCloneError}. */
    static final String DATA_CLONE_CODE = "ERR_DATA_CLONE";

    private static ScriptException dataClone(String what) {
        return new ScriptException(ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE, DATA_CLONE_CODE, what + " could not be cloned."));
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
     * Convert a method's result: no result is {@code undefined}, as are an empty {@link Optional} and {@link Absent};
     * a {@code null} result is {@code null}. An {@link Outcome} is its value.
     *
     * @param promises Whether objects with script methods get promise-returning methods (a {@code /promises} call).
     */
    Value toJsResult(@Nullable Object @Nullable [] results, boolean promises) {
        if (results == null || results.length == 0) return undefined;
        var result = results[0];
        if (result instanceof Outcome<?> outcome) result = outcome.value();
        if (result instanceof Optional<?> optional) {
            if (optional.isEmpty()) return undefined;
            result = optional.get();
        }
        if (result == null) return context().asValue(null);
        if (result instanceof Absent) return undefined;
        return toJs(result, promises);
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
        if (java instanceof ScriptValue value) return fromValue(value, promises);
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
        if (java instanceof Optional<?> optional) return optional.isPresent() ? toJs(optional.get(), promises, seen) : undefined;
        if (java instanceof Outcome<?> outcome) return toJs(outcome.value(), promises, seen);

        var existing = seen.get(java);
        if (existing != null) return existing;
        var result = toJsTable(java, promises, seen);
        // A JS argument handed back keeps its shared references; other Java containers met twice become copies.
        if (!(java instanceof JsList || java instanceof JsMap)) seen.remove(java);
        return result;
    }

    private @Nullable Value toJsTable(Object java, boolean promises, IdentityHashMap<Object, Value> seen) {
        if (java instanceof Object[] items) return toJsArray(java, items, promises, seen);
        if (java instanceof Collection<?> collection) return toJsArray(java, collection.toArray(), promises, seen);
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
                    // A non-public record of another package reaches its own nestmates only.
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

    /**
     * Render a neutral value. {@link Absent} is {@code null} (inside a list or map, a present entry without a value);
     * a guest {@link Callable} of another process is {@code undefined}.
     */
    private @Nullable Value fromValue(ScriptValue value, boolean promises) {
        var context = context();
        return switch (value) {
            case Absent ignored -> context.asValue(null);
            case Bool b -> context.asValue(b.value());
            case Int i -> context.asValue((double) i.value());
            case dev.averagewebdev.ccpolyglot.api.scripting.value.Float f -> context.asValue(f.value());
            case Text t -> context.asValue(t.value());
            case Bytes b -> bytes(b);
            case ListValue list -> {
                var values = new ArrayList<Object>(list.size());
                for (var item : list) values.add(fromValue(item, promises));
                yield fillArray.execute(newArray.execute(), ProxyArray.fromList(values), (double) list.size());
            }
            case MapValue map -> {
                var names = new ArrayList<Object>(map.size());
                var values = new ArrayList<Object>(map.size());
                for (var entry : map.entries().entrySet()) {
                    names.add(entry.getKey());
                    values.add(fromValue(entry.getValue(), promises));
                }
                yield defineAll.execute(newObject.execute(), ProxyArray.fromList(names), ProxyArray.fromList(values));
            }
            case Callable callable -> {
                var function = callable.function();
                if (function != null) yield bridge.function(function);
                yield callable.target() instanceof Function guest ? ownValue(guest.value()) : undefined;
            }
            case Handle handle -> bridge.wrap(handle.target(), promises);
        };
    }

    private Value bytes(Bytes bytes) {
        if (bytes.length() == 0) return bytes(new byte[0]);
        var buffer = bytes.buffer();
        var copy = new byte[buffer.remaining()];
        buffer.get(copy);
        return bytes(copy);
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
