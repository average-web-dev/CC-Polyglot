// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.methods;

import dev.averagewebdev.ccpolyglot.api.scripting.Events;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Float;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.KeyedValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.MapValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.SetValue;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where the {@link Index @Index} values of a parameter, result or event are: a language that counts from another
 * base than Java (Lua, from 1) shifts exactly those. {@code null} wherever a type holds none.
 */
public sealed interface IndexShape {
    /**
     * Shift the indices in a value.
     *
     * @param value The value.
     * @param delta What to add: the language's base for a result, minus it for an argument.
     * @return The shifted value.
     */
    ScriptValue shift(ScriptValue value, int delta);

    /** The value itself is an index. */
    record Scalar() implements IndexShape {
        @Override
        public ScriptValue shift(ScriptValue value, int delta) {
            if (value instanceof Int(var n)) return Int.of(n + delta);
            if (value instanceof Float(var n) && n == Math.rint(n)) return ScriptValue.number(n + delta);
            return value;
        }
    }

    /** The items of a list or set. */
    record Items(IndexShape item) implements IndexShape {
        @Override
        public ScriptValue shift(ScriptValue value, int delta) {
            if (value instanceof ListValue list) {
                var out = new ArrayList<ScriptValue>(list.size());
                for (var element : list) out.add(item.shift(element, delta));
                return ListValue.of(out);
            }
            if (value instanceof SetValue set) {
                var out = new ArrayList<ScriptValue>(set.size());
                for (var element : set) out.add(item.shift(element, delta));
                return SetValue.of(out);
            }
            return value;
        }
    }

    /** The keys of a map (if {@code keys}) and its values (by {@code values}, or {@code null}). */
    record Entries(boolean keys, @Nullable IndexShape values) implements IndexShape {
        private static final IndexShape KEY = new Scalar();

        @Override
        public ScriptValue shift(ScriptValue value, int delta) {
            if (!(value instanceof KeyedValue map)) return value;
            var out = new LinkedHashMap<ScriptValue, ScriptValue>(map.size() * 2);
            for (var entry : map.entries().entrySet()) {
                out.put(
                    keys ? KEY.shift(entry.getKey(), delta) : entry.getKey(),
                    values == null ? entry.getValue() : values.shift(entry.getValue(), delta)
                );
            }
            return KeyedValue.of(out);
        }
    }

    /** The fields of an object (a record's components). */
    record Fields(Map<String, IndexShape> fields) implements IndexShape {
        @Override
        public ScriptValue shift(ScriptValue value, int delta) {
            if (!(value instanceof MapValue object)) return value;
            var out = MapValue.builder(object.size());
            for (var entry : object.entries().entrySet()) {
                var shape = fields.get(entry.getKey());
                out.put(entry.getKey(), shape == null ? entry.getValue() : shape.shift(entry.getValue(), delta));
            }
            return out.build();
        }
    }

    /** The arguments of an event, by position. */
    record Positions(Map<Integer, IndexShape> positions) implements IndexShape {
        @Override
        public ScriptValue shift(ScriptValue value, int delta) {
            if (!(value instanceof ListValue list)) return value;
            var out = new ArrayList<ScriptValue>(list.size());
            for (var i = 0; i < list.size(); i++) {
                var shape = positions.get(i);
                out.add(shape == null ? list.get(i) : shape.shift(list.get(i), delta));
            }
            return ListValue.of(out);
        }
    }

    /**
     * Where the indices of a native event's arguments are ({@code ListValue} of its record's components), or
     * {@code null}: what a language that counts from another base shifts before a listener gets them.
     *
     * @param name The event name.
     * @return The shape of its arguments.
     */
    static @Nullable Positions ofEvent(String name) {
        return Cache.EVENTS.computeIfAbsent(name, Cache::event).orElse(null);
    }

    /** The shape of a method's result, or {@code null}. */
    static @Nullable IndexShape ofResult(Method method) {
        return of(method.getAnnotatedReturnType(), method.isAnnotationPresent(Index.class));
    }

    /** The shape of a parameter or record component, or {@code null}. */
    static @Nullable IndexShape of(AnnotatedElement element, AnnotatedType type) {
        return of(type, element.isAnnotationPresent(Index.class));
    }

    /** The shape of a record's components (an event's arguments, an object), or {@code null}. */
    static @Nullable Fields ofRecord(Class<?> type) {
        // Not computeIfAbsent: building a record's shape builds those of the records it holds.
        var cached = Cache.RECORDS.get(type);
        if (cached != null) return cached.orElse(null);
        var built = Cache.build(type);
        Cache.RECORDS.putIfAbsent(type, built);
        return built.orElse(null);
    }

    private static @Nullable IndexShape of(AnnotatedType type, boolean marked) {
        if (marked || type.isAnnotationPresent(Index.class)) return new Scalar();
        if (type instanceof AnnotatedArrayType array) {
            var item = of(array.getAnnotatedGenericComponentType(), false);
            return item == null ? null : new Items(item);
        }
        if (type instanceof AnnotatedParameterizedType parameterized
            && parameterized.getType() instanceof ParameterizedType generic
            && generic.getRawType() instanceof Class<?> raw) {
            var arguments = parameterized.getAnnotatedActualTypeArguments();
            if (Map.class.isAssignableFrom(raw) && arguments.length == 2) {
                var keys = arguments[0].isAnnotationPresent(Index.class);
                var values = of(arguments[1], false);
                return keys || values != null ? new Entries(keys, values) : null;
            }
            if (Collection.class.isAssignableFrom(raw) && arguments.length == 1) {
                var item = of(arguments[0], false);
                return item == null ? null : new Items(item);
            }
            // A wrapper whose value is its one type argument: Optional, Outcome, Detail.
            if (arguments.length == 1 && (raw == Optional.class || !Collection.class.isAssignableFrom(raw))) {
                var inner = of(arguments[0], false);
                if (inner != null) return inner;
            }
        }
        if (type.getType() instanceof Class<?> raw && raw.isRecord()) return ofRecord(raw);
        return null;
    }

    /** The shapes of records, built once each. */
    final class Cache {
        private static final Map<Class<?>, Optional<Fields>> RECORDS = new ConcurrentHashMap<>();
        private static final Map<String, Optional<Positions>> EVENTS = new ConcurrentHashMap<>();
        /** Records whose shape is being built: a record that holds itself has no shape from there on. */
        private static final ThreadLocal<java.util.Set<Class<?>>> BUILDING = ThreadLocal.withInitial(java.util.HashSet::new);

        private Cache() {
        }

        private static Optional<Positions> event(String name) {
            var type = Events.recordOf(name);
            if (type == null || !type.isRecord()) return Optional.empty();
            var components = type.getRecordComponents();
            var positions = new LinkedHashMap<Integer, IndexShape>();
            for (var i = 0; i < components.length; i++) {
                var shape = of(components[i], components[i].getAnnotatedType());
                if (shape != null) positions.put(i, shape);
            }
            return positions.isEmpty() ? Optional.empty() : Optional.of(new Positions(Map.copyOf(positions)));
        }

        private static Optional<Fields> build(Class<?> type) {
            var building = BUILDING.get();
            if (!building.add(type)) return Optional.empty();
            try {
                var fields = new LinkedHashMap<String, IndexShape>();
                for (var component : type.getRecordComponents()) {
                    var shape = of(component, component.getAnnotatedType());
                    if (shape != null) fields.put(component.getName(), shape);
                }
                return fields.isEmpty() ? Optional.empty() : Optional.of(new Fields(Map.copyOf(fields)));
            } finally {
                building.remove(type);
            }
        }
    }
}
