// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A set of distinct scalar values (numbers, text, booleans), in insertion order: a JS {@code Set}, a Lua table mapping
 * each item to {@code true}. A Java {@link Set} returned to a script becomes one.
 */
public final class SetValue implements ScriptValue, Iterable<ScriptValue> {
    public static final SetValue EMPTY = new SetValue(Set.of());

    private final Set<ScriptValue> items;

    private SetValue(Set<ScriptValue> items) {
        this.items = items;
    }

    /**
     * A copy of {@code items}, in their iteration order.
     *
     * @param items The items, each a {@link Bool}, {@link Int}, {@link Float} or {@link Text}.
     * @return The set.
     */
    public static SetValue of(Iterable<? extends ScriptValue> items) {
        var copy = new LinkedHashSet<ScriptValue>();
        for (var item : items) {
            if (!KeyedValue.isKey(item)) {
                throw new IllegalArgumentException("A set item must be a number, text or boolean, not " + item.type().displayName());
            }
            copy.add(item);
        }
        return copy.isEmpty() ? EMPTY : new SetValue(Collections.unmodifiableSet(copy));
    }

    public int size() {
        return items.size();
    }

    public boolean contains(ScriptValue item) {
        return items.contains(item);
    }

    /** The items as an unmodifiable, insertion-ordered set (no copy). */
    public Set<ScriptValue> items() {
        return items;
    }

    @Override
    public Iterator<ScriptValue> iterator() {
        return items.iterator();
    }

    @Override
    public Type type() {
        return Type.LIST;
    }

    @Override
    public Set<Object> toJava() {
        var out = new LinkedHashSet<Object>(items.size() * 2);
        for (var item : items) out.add(item.toJava());
        return Collections.unmodifiableSet(out);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof SetValue that && items.equals(that.items);
    }

    @Override
    public int hashCode() {
        return items.hashCode();
    }

    @Override
    public String toString() {
        return "Set" + items;
    }
}
