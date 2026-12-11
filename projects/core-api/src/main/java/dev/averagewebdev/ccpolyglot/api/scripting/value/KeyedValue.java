// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A map from scalar keys (numbers, text, booleans) to values, in insertion order: a JS {@code Map}, a Lua table. A Java
 * {@link Map} returned to a script becomes one; an object with named fields is a {@link MapValue} instead.
 */
public final class KeyedValue implements ScriptValue {
    public static final KeyedValue EMPTY = new KeyedValue(Map.of());

    private final Map<ScriptValue, ScriptValue> entries;

    private KeyedValue(Map<ScriptValue, ScriptValue> entries) {
        this.entries = entries;
    }

    /**
     * A copy of {@code entries}, in their iteration order.
     *
     * @param entries The entries. Keys must be {@link Bool}, {@link Int}, {@link Float} or {@link Text}.
     * @return The map.
     */
    public static KeyedValue of(Map<? extends ScriptValue, ? extends ScriptValue> entries) {
        if (entries.isEmpty()) return EMPTY;
        var copy = new LinkedHashMap<ScriptValue, ScriptValue>(entries.size() * 2);
        for (var entry : entries.entrySet()) {
            checkKey(entry.getKey());
            copy.put(entry.getKey(), entry.getValue());
        }
        return new KeyedValue(Collections.unmodifiableMap(copy));
    }

    /** Whether {@code key} can be a key: a scalar. */
    public static boolean isKey(ScriptValue key) {
        return key instanceof Bool || key instanceof Int || key instanceof Float || key instanceof Text;
    }

    private static void checkKey(ScriptValue key) {
        if (!isKey(key)) throw new IllegalArgumentException("A map key must be a number, text or boolean, not " + key.type().displayName());
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    /** The value of {@code key}, or {@code null} if it is missing. */
    public @Nullable ScriptValue get(ScriptValue key) {
        return entries.get(key);
    }

    /** The entries as an unmodifiable, insertion-ordered map (no copy). */
    public Map<ScriptValue, ScriptValue> entries() {
        return entries;
    }

    @Override
    public Type type() {
        return Type.MAP;
    }

    @Override
    public Map<Object, Object> toJava() {
        var out = new LinkedHashMap<Object, Object>(entries.size() * 2);
        for (var entry : entries.entrySet()) out.put(entry.getKey().toJava(), entry.getValue().toJava());
        return Collections.unmodifiableMap(out);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof KeyedValue that && entries.equals(that.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

    @Override
    public String toString() {
        return "Map" + entries;
    }
}
