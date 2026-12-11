// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import org.jspecify.annotations.Nullable;

import java.util.AbstractMap;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * An object whose fields are not known up front (a JS object, a Lua table with text keys), in insertion order.
 * <p>
 * A {@link Map} returned to a script is a map there (a JS {@code Map}), a record an object with its components. Use
 * this type only for an object whose fields are really open: an item's components, a block's state, the fields other
 * mods add to details. Everything inside it is an object too: a {@link Map} nested in it is an object, not a JS
 * {@code Map}. Give the reason in the Javadoc of the method or record component with {@code @cc.open}.
 * <p>
 * Keys are text: a {@link String}, an enum (its script name, as enum values are) or a number (its decimal text). The
 * TypeScript declarations type it as {@code Record<K, V>}: {@code ScriptObject<String, Integer>} is
 * {@code Record<string, number>}, {@code ScriptObject<Dye, Boolean>} is {@code Record<Dye, boolean>}, and a
 * {@code @OneOf} on a {@code String} key narrows it to those names.
 *
 * @param <K> The type of the keys.
 * @param <V> The type of the values.
 */
public class ScriptObject<K, V extends @Nullable Object> extends AbstractMap<K, V> {
    private final Map<K, V> fields;

    public ScriptObject() {
        fields = new LinkedHashMap<>();
    }

    public ScriptObject(int capacity) {
        fields = new LinkedHashMap<>(capacity);
    }

    private ScriptObject(Map<K, V> fields, boolean ignored) {
        this.fields = fields;
    }

    /**
     * A read-only object over {@code map} (no copy): what an object a script passed in becomes in Java, so it is an
     * object again when it goes back.
     *
     * @param map The entries.
     * @param <K> The type of the keys.
     * @param <V> The type of the values.
     * @return The object.
     */
    public static <K, V extends @Nullable Object> ScriptObject<K, V> readOnly(Map<K, V> map) {
        return new ScriptObject<>(Collections.unmodifiableMap(map), true);
    }

    /**
     * An object with the entries of {@code map}, in its iteration order.
     *
     * @param map The entries.
     * @param <K> The type of the keys.
     * @param <V> The type of the values.
     * @return A new object.
     */
    public static <K, V extends @Nullable Object> ScriptObject<K, V> of(Map<? extends K, ? extends V> map) {
        var object = new ScriptObject<K, V>(map.size());
        object.putAll(map);
        return object;
    }

    @Override
    public @Nullable V put(K key, V value) {
        return fields.put(key, value);
    }

    @Override
    public @Nullable V get(Object key) {
        return fields.get(key);
    }

    @Override
    public boolean containsKey(Object key) {
        return fields.containsKey(key);
    }

    @Override
    public @Nullable V remove(Object key) {
        return fields.remove(key);
    }

    @Override
    public Set<Entry<K, V>> entrySet() {
        return fields.entrySet();
    }
}
