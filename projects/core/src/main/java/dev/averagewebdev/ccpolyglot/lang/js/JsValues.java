// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js;

import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bytes;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Callable;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Handle;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.KeyedValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.SetValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import dev.averagewebdev.ccpolyglot.core.CoreConfig;
import org.graalvm.polyglot.Value;
import org.graalvm.polyglot.proxy.ProxyArray;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * {@link ScriptValue} ⇄ JS values of one GraalJS process (Phase 19.4: the binding works on the value model).
 * <p>
 * JS → {@link ScriptValue} ({@link #toValue}), eagerly, on the process's thread: the arguments of every native call
 * (by the rule its declared signature gives each: {@link Mode#ARGUMENT}, or {@link Mode#CLONE} for a
 * {@link dev.averagewebdev.ccpolyglot.api.scripting.Cloned} parameter), and the values that cross to other processes.
 * Objects and arrays give their own enumerable data properties only, so no user code runs; binary data is a copy of
 * the engine's own buffer, whatever a script redefined; a native object made by {@link JsBridge#wrap} (a TTY, a pipe)
 * is a {@link Handle} of its Java object.
 * <p>
 * Java → JS ({@link #toJs}, {@link #toJsResult}) through {@link ScriptValue#from}: binary data as a {@code Uint8Array},
 * maps as objects, lists as arrays, {@link Handle}s (objects with script methods) as plain JS objects of wrapped
 * functions ({@link JsBridge#wrap}). Every JS value is made by the process's runtime ({@code runtime.js}) or by
 * {@link Value} operations on its own context: no host object reaches a script.
 */
final class JsValues {
    private static final ScriptValue.Limits LIMITS = ScriptValue.Limits.DEFAULT;

    private static final int KIND_NOTHING = 0;
    private static final int KIND_ARRAY = 4;
    private static final int KIND_VIEW = 5;
    private static final int KIND_FUNCTION = 6;
    private static final int KIND_OBJECT = 7;
    /** An object made by {@link JsBridge#wrap}. */
    private static final int KIND_HANDLE = 9;
    private static final int KIND_MAP = 10;
    private static final int KIND_SET = 11;

    private static final Object IN_PROGRESS = new Object();

    private final JsBridge bridge;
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
    private final Value mapEntriesOf;
    private final Value setItemsOf;
    private final Value newMap;
    private final Value newSet;
    final Value undefined;

    JsValues(JsBridge bridge, Value runtime) {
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
        mapEntriesOf = runtime.getMember("mapEntriesOf");
        setItemsOf = runtime.getMember("setItemsOf");
        newMap = runtime.getMember("newMap");
        newSet = runtime.getMember("newSet");
        undefined = runtime.getMember("undefined");
    }

    /**
     * An opaque JS function passed to Java (the target of a {@link Callable#guest guest Callable}): a callable handle
     * of its own process only. Deliberately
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

    /** What {@link #toValue} does with values that are not data. */
    enum Mode {
        /**
         * An argument of a native call: a function passed itself is a guest {@link Callable}, functions nested in data
         * are dropped, symbols and big integers are absent, a property holding {@code null} is left out.
         */
        ARGUMENT,
        /**
         * A structured clone (for another process, a {@link dev.averagewebdev.ccpolyglot.api.scripting.Cloned}
         * parameter): a function, symbol or big integer anywhere is a DataCloneError, a property holding {@code null}
         * is kept.
         */
        CLONE,
    }

    /**
     * The state of one conversion: the limits, the containers on the current path (cycles), and the ones converted
     * already. A container met again is the same immutable value, but counted again (as the tree it stands for).
     */
    private static final class Walk {
        final Map<Value, Object> seen = new HashMap<>();
        final Map<Value, Done> done = new HashMap<>();
        int count;

        void count(long more) throws ScriptException {
            count += (int) Math.min(more, Integer.MAX_VALUE);
            if (count > LIMITS.maxValues() || count < 0) {
                throw new ScriptException(ScriptError.of(ScriptError.Kind.LIMIT, "Cannot serialise object: too many values"));
            }
        }
    }

    private record Done(ScriptValue value, int count) {
    }

    // ── JS → values ─────────────────────────────────────────────────────────────────

    /**
     * Convert a JS value to a {@link ScriptValue}: an argument of a native call, or a value for another process or
     * computer. {@code null} and {@code undefined} are {@link Absent}; a property holding {@code null} is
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
            case KIND_HANDLE -> {
                var target = bridge.handleTarget(value);
                return target == null ? Absent.INSTANCE : Handle.of(target);
            }
            case KIND_ARRAY, KIND_OBJECT, KIND_MAP, KIND_SET -> {
                // Values are trees (D2): a cycle is refused, a shared (non-cyclic) reference becomes a copy.
                if (walk.seen.putIfAbsent(value, IN_PROGRESS) != null) {
                    throw mode == Mode.ARGUMENT ? new ScriptException("Cannot serialise recursive object") : dataClone("circular structure");
                }
                if (depth >= LIMITS.maxDepth()) throw tooDeep();
                try {
                    var done = walk.done.get(value);
                    if (done != null) {
                        walk.count(done.count());
                        return done.value();
                    }
                    var before = walk.count;
                    var converted = switch (kind) {
                        case KIND_ARRAY -> toListValue(value, mode, walk, depth);
                        case KIND_MAP -> toKeyedValue(value, mode, walk, depth);
                        case KIND_SET -> toSetValue(value, mode, walk, depth);
                        default -> toMapValue(value, mode, walk, depth);
                    };
                    walk.done.put(value, new Done(converted, walk.count - before));
                    return converted;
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

    /** A JS Map: its keys must be numbers, strings or booleans. */
    private KeyedValue toKeyedValue(Value value, Mode mode, Walk walk, int depth) throws ScriptException {
        var entries = mapEntriesOf.execute(value);
        var size = entries.getArraySize();
        walk.count(size / 2);
        var out = new LinkedHashMap<ScriptValue, ScriptValue>((int) size);
        for (long i = 0; i + 1 < size; i += 2) {
            var key = toValue(entries.getArrayElement(i), mode, walk, depth + 1);
            if (!KeyedValue.isKey(key)) throw mapKey(mode, "Map key");
            out.put(key, toValue(entries.getArrayElement(i + 1), mode, walk, depth + 1));
        }
        return KeyedValue.of(out);
    }

    /** A JS Set: its items must be numbers, strings or booleans. */
    private SetValue toSetValue(Value value, Mode mode, Walk walk, int depth) throws ScriptException {
        var items = setItemsOf.execute(value);
        var size = items.getArraySize();
        walk.count(size);
        var out = new ArrayList<ScriptValue>((int) size);
        for (long i = 0; i < size; i++) {
            var item = toValue(items.getArrayElement(i), mode, walk, depth + 1);
            if (!KeyedValue.isKey(item)) throw mapKey(mode, "Set item");
            out.add(item);
        }
        return SetValue.of(out);
    }

    private static ScriptException mapKey(Mode mode, String what) {
        return mode == Mode.ARGUMENT
            ? new ScriptException(what + " must be a number, string or boolean")
            : dataClone(what + " that is not a number, string or boolean");
    }

    private boolean isUndefined(Value value) {
        return value.equals(undefined) || "undefined".equals(value.toString());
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

    /**
     * The type name of an argument (see {@link #typeOf}), from its conversion where that tells: no call into the guest
     * unless the value was absent.
     */
    String typeName(Value value, ScriptValue converted) {
        return switch (converted) {
            case Bool ignored -> "boolean";
            case Int ignored -> "number";
            case dev.averagewebdev.ccpolyglot.api.scripting.value.Float ignored -> "number";
            case Text ignored -> "string";
            case Callable ignored -> "function";
            case ListValue ignored -> "object";
            case MapValue ignored -> "object";
            case KeyedValue ignored -> "object";
            case SetValue ignored -> "object";
            case Handle ignored -> "object";
            case Bytes ignored -> value.hasBufferElements() ? "ArrayBuffer" : "ArrayBufferView";
            case Absent ignored -> typeOf(value);
        };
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
     * @throws ScriptException If the result cannot be converted (it is cyclic or too large).
     */
    Value toJsResult(@Nullable Object @Nullable [] results, boolean promises) throws ScriptException {
        if (results == null || results.length == 0) return undefined;
        var result = results[0];
        if (result instanceof Outcome<?> outcome) result = outcome.value();
        if (result instanceof Optional<?> optional) {
            if (optional.isEmpty()) return undefined;
            result = optional.get();
        }
        if (result == null) return context().asValue(null);
        if (result instanceof Absent) return undefined;
        return fromValue(ScriptValue.from(result), promises);
    }

    /**
     * Convert a Java value through {@link ScriptValue#from} ({@code null} is {@code null}); a value that cannot be
     * converted is thrown into the guest as its error.
     */
    Value toJs(@Nullable Object java, boolean promises) {
        return toJsValue(java, promises);
    }

    /**
     * Like {@link #toJs}, but a {@link Map} is a JS object (with every map inside it), not a JS {@code Map}: for the
     * binding's own objects (a module's constants, an error's fields, a resolved module).
     */
    Value toJsObject(@Nullable Object java, boolean promises) {
        return toJsValue(java instanceof Map<?, ?> map && !(map instanceof ScriptObject<?, ?>) ? ScriptObject.of(map) : java, promises);
    }

    private Value toJsValue(@Nullable Object java, boolean promises) {
        ScriptValue value;
        try {
            value = ScriptValue.from(java);
        } catch (ScriptException e) {
            throw bridge.scriptError(e);
        }
        return fromValue(value, promises);
    }

    private org.graalvm.polyglot.Context context() {
        return runtime.getContext();
    }

    /**
     * Render a neutral value. {@link Absent} is {@code null} (inside a list or map, a present entry without a value);
     * a guest {@link Callable} of another process is {@code undefined}.
     */
    Value fromValue(ScriptValue value, boolean promises) {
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
            case KeyedValue map -> {
                var keys = new ArrayList<Object>(map.size());
                var values = new ArrayList<Object>(map.size());
                for (var entry : map.entries().entrySet()) {
                    keys.add(fromValue(entry.getKey(), promises));
                    values.add(fromValue(entry.getValue(), promises));
                }
                yield newMap.execute(ProxyArray.fromList(keys), ProxyArray.fromList(values));
            }
            case SetValue set -> {
                var items = new ArrayList<Object>(set.size());
                for (var item : set) items.add(fromValue(item, promises));
                yield newSet.execute(ProxyArray.fromList(items));
            }
            case Callable callable -> {
                var function = callable.function();
                if (function != null) yield bridge.function(function);
                yield callable.target() instanceof Function guest ? ownValue(guest.value()) : undefined;
            }
            case Handle handle -> {
                var target = handle.target();
                // A JS value handed back to Java (a guest function, a value of a context) is no object with methods.
                if (target instanceof Function guest) yield ownValue(guest.value());
                if (target instanceof Value guest) yield ownValue(guest);
                var wrapped = bridge.wrap(target, promises);
                yield wrapped == null ? undefined : wrapped;
            }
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
}
