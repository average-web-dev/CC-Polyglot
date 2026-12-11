// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.RandomAccess;

/**
 * A list of values, indexed from 0 (a Lua binding maps it onto a table indexed from 1). A missing item (a JS array's
 * hole) is {@link Absent}.
 */
public final class ListValue implements ScriptValue, Iterable<ScriptValue> {
    public static final ListValue EMPTY = new ListValue(new ScriptValue[0]);

    private final ScriptValue[] items;
    private @org.jspecify.annotations.Nullable List<ScriptValue> view;

    private ListValue(ScriptValue[] items) {
        this.items = items;
    }

    public static ListValue of(ScriptValue... items) {
        return of(Arrays.asList(items));
    }

    public static ListValue of(List<? extends ScriptValue> items) {
        if (items.isEmpty()) return EMPTY;
        var copy = items.toArray(new ScriptValue[0]);
        for (var item : copy) Objects.requireNonNull(item, "items must not contain null (use Absent)");
        return new ListValue(copy);
    }

    public static Builder builder(int capacity) {
        return new Builder(capacity);
    }

    public int size() {
        return items.length;
    }

    public boolean isEmpty() {
        return items.length == 0;
    }

    /** The item at {@code index}, or {@link Absent} past the end. */
    public ScriptValue get(int index) {
        return index >= 0 && index < items.length ? items[index] : Absent.INSTANCE;
    }

    /** The items as an unmodifiable list (no copy). */
    public List<ScriptValue> items() {
        var view = this.view;
        if (view == null) this.view = view = new View(items);
        return view;
    }

    @Override
    public Iterator<ScriptValue> iterator() {
        return items().iterator();
    }

    // Typed access, for natives reading a list argument. Indexes in messages start at 0.

    public String getString(int index) throws ScriptException {
        if (get(index) instanceof Text text) return text.value();
        throw bad(index, ScriptValue.Type.STRING);
    }

    public long getLong(int index) throws ScriptException {
        var value = get(index);
        if (value instanceof Int i) return i.value();
        if (value instanceof Float f && Double.isFinite(f.value())) return (long) f.value();
        throw bad(index, ScriptValue.Type.NUMBER);
    }

    public int getInt(int index) throws ScriptException {
        return (int) getLong(index);
    }

    public double getDouble(int index) throws ScriptException {
        var value = get(index);
        if (value instanceof Int i) return i.value();
        if (value instanceof Float f) return f.value();
        throw bad(index, ScriptValue.Type.NUMBER);
    }

    public boolean getBoolean(int index) throws ScriptException {
        if (get(index) instanceof Bool b) return b.value();
        throw bad(index, ScriptValue.Type.BOOLEAN);
    }

    public MapValue getMap(int index) throws ScriptException {
        if (get(index) instanceof MapValue map) return map;
        throw bad(index, ScriptValue.Type.MAP);
    }

    public ListValue getList(int index) throws ScriptException {
        if (get(index) instanceof ListValue list) return list;
        throw bad(index, ScriptValue.Type.LIST);
    }

    private ScriptException bad(int index, ScriptValue.Type expected) {
        return ScriptValues.badItem(index, expected.displayName(), get(index).type().displayName());
    }

    @Override
    public Type type() {
        return Type.LIST;
    }

    @Override
    public List<Object> toJava() {
        var out = new ArrayList<>(items.length);
        for (var item : items) out.add(item.toJava());
        return Collections.unmodifiableList(out);
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof ListValue that && Arrays.equals(items, that.items);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(items);
    }

    @Override
    public String toString() {
        return Arrays.toString(items);
    }

    private static final class View extends AbstractList<ScriptValue> implements RandomAccess {
        private final ScriptValue[] items;

        View(ScriptValue[] items) {
            this.items = items;
        }

        @Override
        public ScriptValue get(int index) {
            return items[index];
        }

        @Override
        public int size() {
            return items.length;
        }
    }

    /** Builds a list without copying it again; for bindings and converters. */
    public static final class Builder {
        private ScriptValue[] items;
        private int size;

        private Builder(int capacity) {
            items = new ScriptValue[Math.max(capacity, 0)];
        }

        public Builder add(ScriptValue value) {
            Objects.requireNonNull(value, "value");
            if (size == items.length) items = Arrays.copyOf(items, Math.max(4, size * 2));
            items[size++] = value;
            return this;
        }

        public ListValue build() {
            if (size == 0) return EMPTY;
            var result = new ListValue(size == items.length ? items : Arrays.copyOf(items, size));
            items = new ScriptValue[0];
            size = 0;
            return result;
        }
    }
}
