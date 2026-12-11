// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;
import org.jspecify.annotations.Nullable;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A map from text keys to values, in insertion order (a JS object, a record, a Lua table with string keys). An entry
 * may hold {@link Absent}: the key is present without a value (JS {@code null}).
 */
public final class MapValue implements ScriptValue {
    public static final MapValue EMPTY = new MapValue(new String[0], new ScriptValue[0]);

    /** Below this size a lookup scans the keys; above it builds an index once. */
    private static final int INDEX_THRESHOLD = 8;

    private final String[] keys;
    private final ScriptValue[] values;
    private volatile @Nullable Map<String, Integer> index;
    private @Nullable Map<String, ScriptValue> view;

    private MapValue(String[] keys, ScriptValue[] values) {
        this.keys = keys;
        this.values = values;
    }

    /** A copy of {@code entries}, in their iteration order. */
    public static MapValue of(Map<String, ? extends ScriptValue> entries) {
        if (entries.isEmpty()) return EMPTY;
        var builder = builder(entries.size());
        for (var entry : entries.entrySet()) builder.put(entry.getKey(), entry.getValue());
        return builder.build();
    }

    public static Builder builder(int capacity) {
        return new Builder(capacity);
    }

    public int size() {
        return keys.length;
    }

    public boolean isEmpty() {
        return keys.length == 0;
    }

    public boolean containsKey(String key) {
        return indexOf(key) >= 0;
    }

    /** The value of {@code key}, or {@code null} if the key is missing ({@link Absent} if present without a value). */
    public @Nullable ScriptValue get(String key) {
        var i = indexOf(key);
        return i < 0 ? null : values[i];
    }

    /** The value of {@code key}, {@link Absent} if missing. */
    public ScriptValue getOrAbsent(String key) {
        var i = indexOf(key);
        return i < 0 ? Absent.INSTANCE : values[i];
    }

    /** The entries as an unmodifiable, insertion-ordered map (no copy). */
    public Map<String, ScriptValue> entries() {
        var view = this.view;
        if (view == null) this.view = view = new View();
        return view;
    }

    private int indexOf(String key) {
        if (keys.length <= INDEX_THRESHOLD) {
            for (var i = 0; i < keys.length; i++) if (keys[i].equals(key)) return i;
            return -1;
        }
        var index = this.index;
        if (index == null) {
            var built = new HashMap<String, Integer>(keys.length * 2);
            for (var i = 0; i < keys.length; i++) built.put(keys[i], i);
            this.index = index = built;
        }
        var found = index.get(key);
        return found == null ? -1 : found;
    }

    // Typed access, for natives reading an options object. A missing key or Absent is "not given".

    public String getString(String key) throws ScriptException {
        if (getOrAbsent(key) instanceof Text text) return text.value();
        throw bad(key, ScriptValue.Type.STRING);
    }

    public Optional<String> optString(String key) throws ScriptException {
        return isMissing(key) ? Optional.empty() : Optional.of(getString(key));
    }

    public long getLong(String key) throws ScriptException {
        var value = getOrAbsent(key);
        if (value instanceof Int i) return i.value();
        if (value instanceof Float f && Double.isFinite(f.value())) return (long) f.value();
        throw bad(key, ScriptValue.Type.NUMBER);
    }

    public Optional<Long> optLong(String key) throws ScriptException {
        return isMissing(key) ? Optional.empty() : Optional.of(getLong(key));
    }

    public int getInt(String key) throws ScriptException {
        return (int) getLong(key);
    }

    public double getDouble(String key) throws ScriptException {
        var value = getOrAbsent(key);
        if (value instanceof Int i) return i.value();
        if (value instanceof Float f) return f.value();
        throw bad(key, ScriptValue.Type.NUMBER);
    }

    public Optional<Double> optDouble(String key) throws ScriptException {
        return isMissing(key) ? Optional.empty() : Optional.of(getDouble(key));
    }

    public boolean getBoolean(String key) throws ScriptException {
        if (getOrAbsent(key) instanceof Bool b) return b.value();
        throw bad(key, ScriptValue.Type.BOOLEAN);
    }

    public Optional<Boolean> optBoolean(String key) throws ScriptException {
        return isMissing(key) ? Optional.empty() : Optional.of(getBoolean(key));
    }

    public MapValue getMap(String key) throws ScriptException {
        if (getOrAbsent(key) instanceof MapValue map) return map;
        throw bad(key, ScriptValue.Type.MAP);
    }

    public Optional<MapValue> optMap(String key) throws ScriptException {
        return isMissing(key) ? Optional.empty() : Optional.of(getMap(key));
    }

    public ListValue getList(String key) throws ScriptException {
        if (getOrAbsent(key) instanceof ListValue list) return list;
        throw bad(key, ScriptValue.Type.LIST);
    }

    public Optional<ListValue> optList(String key) throws ScriptException {
        return isMissing(key) ? Optional.empty() : Optional.of(getList(key));
    }

    private boolean isMissing(String key) {
        return getOrAbsent(key) instanceof Absent;
    }

    private ScriptException bad(String key, ScriptValue.Type expected) {
        return ScriptValues.badField(key, expected.displayName(), getOrAbsent(key).type().displayName());
    }

    @Override
    public Type type() {
        return Type.MAP;
    }

    @Override
    public Map<String, Object> toJava() {
        var out = new LinkedHashMap<String, Object>(keys.length * 2);
        for (var i = 0; i < keys.length; i++) out.put(keys[i], values[i].toJava());
        // An object stays an object when it goes back to a script.
        return ScriptObject.readOnly(out);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof MapValue that && entries().equals(that.entries());
    }

    @Override
    public int hashCode() {
        return entries().hashCode();
    }

    @Override
    public String toString() {
        return entries().toString();
    }

    private final class View extends AbstractMap<String, ScriptValue> {
        private final Set<Entry<String, ScriptValue>> entrySet = new AbstractSet<>() {
            @Override
            public Iterator<Entry<String, ScriptValue>> iterator() {
                return new Iterator<>() {
                    private int next;

                    @Override
                    public boolean hasNext() {
                        return next < keys.length;
                    }

                    @Override
                    public Entry<String, ScriptValue> next() {
                        if (next >= keys.length) throw new NoSuchElementException();
                        var i = next++;
                        return new SimpleImmutableEntry<>(keys[i], values[i]);
                    }
                };
            }

            @Override
            public int size() {
                return keys.length;
            }
        };

        @Override
        public Set<Entry<String, ScriptValue>> entrySet() {
            return entrySet;
        }

        @Override
        public @Nullable ScriptValue get(Object key) {
            return key instanceof String s ? MapValue.this.get(s) : null;
        }

        @Override
        public boolean containsKey(Object key) {
            return key instanceof String s && MapValue.this.containsKey(s);
        }
    }

    /** Builds a map; a key put twice keeps its first position and its last value. */
    public static final class Builder {
        private String[] keys;
        private ScriptValue[] values;
        private int size;
        private @Nullable Map<String, Integer> positions;

        private Builder(int capacity) {
            capacity = Math.max(capacity, 0);
            keys = new String[capacity];
            values = new ScriptValue[capacity];
        }

        public Builder put(String key, ScriptValue value) {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(value, "value");
            var existing = find(key);
            if (existing >= 0) {
                values[existing] = value;
                return this;
            }
            if (size == keys.length) {
                var capacity = Math.max(4, size * 2);
                keys = Arrays.copyOf(keys, capacity);
                values = Arrays.copyOf(values, capacity);
            }
            if (positions != null) positions.put(key, size);
            keys[size] = key;
            values[size++] = value;
            return this;
        }

        private int find(String key) {
            if (positions == null && size > INDEX_THRESHOLD) {
                positions = new HashMap<>(size * 2);
                for (var i = 0; i < size; i++) positions.put(keys[i], i);
            }
            if (positions != null) {
                var found = positions.get(key);
                return found == null ? -1 : found;
            }
            for (var i = 0; i < size; i++) if (keys[i].equals(key)) return i;
            return -1;
        }

        public MapValue build() {
            if (size == 0) return EMPTY;
            var result = new MapValue(
                size == keys.length ? keys : Arrays.copyOf(keys, size),
                size == values.length ? values : Arrays.copyOf(values, size)
            );
            keys = new String[0];
            values = new ScriptValue[0];
            size = 0;
            positions = null;
            return result;
        }
    }
}
