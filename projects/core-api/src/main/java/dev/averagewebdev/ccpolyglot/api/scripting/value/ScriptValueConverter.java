// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** {@link ScriptValue#from(Object, ScriptValue.Limits)}: Java objects → values. */
final class ScriptValueConverter {
    private static final BigInteger LONG_MIN = BigInteger.valueOf(Long.MIN_VALUE);
    private static final BigInteger LONG_MAX = BigInteger.valueOf(Long.MAX_VALUE);

    private final ScriptValue.Limits limits;
    /** The containers being converted (the current path): one seen again is a cycle. */
    private final IdentityHashMap<Object, Boolean> path = new IdentityHashMap<>();
    private int count;

    private ScriptValueConverter(ScriptValue.Limits limits) {
        this.limits = limits;
    }

    static ScriptValue from(@Nullable Object value, ScriptValue.Limits limits) throws ScriptException {
        var simple = simple(value);
        return simple != null ? simple : new ScriptValueConverter(limits).convert(value, 0, false);
    }

    /** A value that needs no traversal, or {@code null}. */
    private static @Nullable ScriptValue simple(@Nullable Object value) {
        if (value == null) return Absent.INSTANCE;
        if (value instanceof ScriptValue v) return v;
        if (value instanceof Boolean b) return Bool.of(b);
        if (value instanceof String s) return Text.of(s);
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return Int.of(((Number) value).longValue());
        }
        if (value instanceof Double || value instanceof java.lang.Float) return ScriptValue.number(((Number) value).doubleValue());
        if (value instanceof BigInteger big) {
            return big.compareTo(LONG_MIN) >= 0 && big.compareTo(LONG_MAX) <= 0 ? Int.of(big.longValue()) : new Float(big.doubleValue());
        }
        if (value instanceof BigDecimal decimal) {
            try {
                return Int.of(decimal.longValueExact());
            } catch (ArithmeticException e) {
                return ScriptValue.number(decimal.doubleValue());
            }
        }
        if (value instanceof Number n) return ScriptValue.number(n.doubleValue());
        if (value instanceof Character c) return Text.of(c.toString());
        if (value instanceof CharSequence s) return Text.of(s.toString());
        if (value instanceof Enum<?> e) return Text.of(e.name());
        if (value instanceof byte[] bytes) return Bytes.of(bytes);
        if (value instanceof ByteBuffer buffer) return Bytes.of(buffer);
        if (value instanceof IFunction function) return Callable.of(function);
        return null;
    }

    static ScriptValue.Type typeOf(@Nullable Object value) {
        if (value == null) return ScriptValue.Type.NOTHING;
        if (value instanceof ScriptValue v) return v.type();
        if (value instanceof Optional<?> optional) return optional.isPresent() ? typeOf(optional.get()) : ScriptValue.Type.NOTHING;
        if (value instanceof Outcome<?> outcome) return typeOf(outcome.value());
        if (value instanceof Boolean) return ScriptValue.Type.BOOLEAN;
        if (value instanceof Number) return ScriptValue.Type.NUMBER;
        if (value instanceof CharSequence || value instanceof Character || value instanceof Enum<?>) return ScriptValue.Type.STRING;
        if (value instanceof byte[] || value instanceof ByteBuffer) return ScriptValue.Type.BYTES;
        if (value instanceof Collection<?> || value.getClass().isArray()) return ScriptValue.Type.LIST;
        if (value instanceof Map<?, ?> || value instanceof Record) return ScriptValue.Type.MAP;
        if (value instanceof IFunction) return ScriptValue.Type.FUNCTION;
        return ScriptValue.Type.OBJECT;
    }

    /**
     * @param objects Whether the value is inside a {@link ScriptObject}: a map there is an object too.
     */
    private ScriptValue convert(@Nullable Object value, int depth, boolean objects) throws ScriptException {
        if (++count > limits.maxValues()) throw limit("Cannot convert value: too many values");
        if (value == null) return Absent.INSTANCE;
        var simple = simple(value);
        if (simple != null) return simple;
        if (value instanceof Optional<?> optional) {
            count--;
            return optional.isPresent() ? convert(optional.get(), depth, objects) : Absent.INSTANCE;
        }
        // An outcome renders as its value (D9).
        if (value instanceof Outcome<?> outcome) {
            count--;
            return convert(outcome.value(), depth, objects);
        }

        if (value instanceof Map<?, ?> || value instanceof Collection<?> || value.getClass().isArray() || value instanceof Record) {
            if (depth >= limits.maxDepth()) throw limit("Cannot convert value: nested too deeply");
            if (path.put(value, Boolean.TRUE) != null) {
                throw new ScriptException(ScriptError.of(ScriptError.Kind.ARGUMENT_VALUE, "Cannot convert a recursive value"));
            }
            try {
                return container(value, depth + 1, objects || value instanceof ScriptObject<?, ?>);
            } finally {
                path.remove(value);
            }
        }

        return Handle.of(value);
    }

    private ScriptValue container(Object value, int depth, boolean objects) throws ScriptException {
        if (value instanceof Map<?, ?> map) {
            // An object (a ScriptObject, and every map inside one), else a map.
            if (objects) {
                var builder = MapValue.builder(map.size());
                for (var entry : map.entrySet()) {
                    var key = key(entry.getKey());
                    if (key != null) builder.put(key, convert(entry.getValue(), depth, true));
                }
                return builder.build();
            }
            var entries = new LinkedHashMap<ScriptValue, ScriptValue>(map.size() * 2);
            for (var entry : map.entrySet()) {
                if (entry.getKey() == null) continue;
                var key = simple(entry.getKey());
                entries.put(key != null && KeyedValue.isKey(key) ? key : Text.of(entry.getKey().toString()), convert(entry.getValue(), depth, false));
            }
            return KeyedValue.of(entries);
        }
        if (value instanceof Set<?> set) {
            var items = new ArrayList<ScriptValue>(set.size());
            var scalars = true;
            for (var item : set) {
                var converted = convert(item, depth, objects);
                scalars &= KeyedValue.isKey(converted);
                items.add(converted);
            }
            // Only scalars make a set; a set of objects is a list of them.
            return scalars ? SetValue.of(items) : ListValue.of(items);
        }
        if (value instanceof Collection<?> collection) {
            var builder = ListValue.builder(collection.size());
            for (var item : collection) builder.add(convert(item, depth, objects));
            return builder.build();
        }
        if (value instanceof Record record) return record(record, depth, objects);

        var length = Array.getLength(value);
        var builder = ListValue.builder(length);
        for (var i = 0; i < length; i++) builder.add(convert(Array.get(value, i), depth, objects));
        return builder.build();
    }

    private MapValue record(Record record, int depth, boolean objects) throws ScriptException {
        var components = record.getClass().getRecordComponents();
        var builder = MapValue.builder(components.length);
        for (var component : components) {
            Object item;
            try {
                var accessor = component.getAccessor();
                if (!accessor.canAccess(record)) accessor.trySetAccessible();
                item = accessor.invoke(record);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot read record component " + component, e);
            }
            builder.put(component.getName(), convert(item, depth, objects));
        }
        return builder.build();
    }

    private static @Nullable String key(@Nullable Object key) {
        if (key == null) return null;
        if (key instanceof String s) return s;
        if (key instanceof Integer || key instanceof Long || key instanceof Short || key instanceof Byte) return key.toString();
        if (key instanceof Number n && ScriptValue.number(n.doubleValue()) instanceof Int i) return Long.toString(i.value());
        return key.toString();
    }

    private static ScriptException limit(String message) {
        return new ScriptException(ScriptError.of(ScriptError.Kind.LIMIT, message));
    }
}
