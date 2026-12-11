// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.methods;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptCallback;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Absent;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Callable;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/**
 * The arguments of a call, converted by the language binding into {@link ScriptValue}s before the call (Phase 19.4):
 * immutable, so they may be read on any thread. {@link #get} is the value's {@link ScriptValue#toJava()}, made once.
 * The binding also gives the type name of each argument in its language ({@link #getType}), as a script would see it.
 */
public final class ValueArguments implements IArguments {
    /** How the binding makes a {@link ScriptCallback} of a function of its own. */
    @FunctionalInterface
    public interface Callbacks {
        /**
         * @param function A function argument.
         * @return The callback, or {@code null} if the function is none of this binding's.
         */
        @Nullable ScriptCallback<Object> callback(Callable function);
    }

    private static final Object UNSET = new Object();

    /** What every {@link #drop} of one call shares. */
    private static final class Shared {
        final ScriptValue[] values;
        final String[] types;
        final @Nullable Callbacks callbacks;
        final int indexBase;
        @Nullable Object @Nullable [] java;
        boolean escaped;

        Shared(ScriptValue[] values, String[] types, @Nullable Callbacks callbacks, int indexBase) {
            this.values = values;
            this.types = types;
            this.callbacks = callbacks;
            this.indexBase = indexBase;
        }
    }

    private final Shared shared;
    private final int offset;

    /**
     * @param values    The arguments.
     * @param types     Their type names in the calling language, one per value.
     * @param callbacks How a function argument becomes a callback, or {@code null} if none can.
     */
    public ValueArguments(ScriptValue[] values, String[] types, @Nullable Callbacks callbacks) {
        this(values, types, callbacks, 0);
    }

    /**
     * @param values    The arguments.
     * @param types     Their type names in the calling language, one per value.
     * @param callbacks How a function argument becomes a callback, or {@code null} if none can.
     * @param indexBase What the calling language counts indices from (see {@link IArguments#indexBase()}).
     */
    public ValueArguments(ScriptValue[] values, String[] types, @Nullable Callbacks callbacks, int indexBase) {
        if (values.length != types.length) throw new IllegalArgumentException("One type name per value");
        this.shared = new Shared(values, types, callbacks, indexBase);
        this.offset = 0;
    }

    @Override
    public int indexBase() {
        return shared.indexBase;
    }

    /**
     * These arguments with the indices of the given positions counted from 0 (shifted down by the base).
     *
     * @param shapes Where the indices are, by argument position ({@code null}: none there).
     * @return The shifted arguments: base 0 from now on.
     */
    ValueArguments fromZero(@Nullable IndexShape[] shapes) {
        var values = new ScriptValue[count()];
        var types = new String[values.length];
        for (var i = 0; i < values.length; i++) {
            var shape = i < shapes.length ? shapes[i] : null;
            values[i] = shape == null ? value(i) : shape.shift(value(i), -shared.indexBase);
            types[i] = getType(i);
        }
        var shifted = new ValueArguments(values, types, shared.callbacks, 0);
        shifted.shared.escaped = shared.escaped;
        return shifted;
    }

    private ValueArguments(Shared shared, int offset) {
        this.shared = shared;
        this.offset = offset;
    }

    @Override
    public int count() {
        return shared.values.length - offset;
    }

    private ScriptValue value(int index) {
        return index < 0 || index >= count() ? Absent.INSTANCE : shared.values[offset + index];
    }

    @Override
    public @Nullable Object get(int index) {
        if (index < 0 || index >= count()) return null;
        var converted = shared.java;
        if (converted == null) {
            converted = shared.java = new Object[shared.values.length];
            Arrays.fill(converted, UNSET);
        }
        var absolute = offset + index;
        var value = converted[absolute];
        if (value == UNSET) value = converted[absolute] = shared.values[absolute].toJava();
        return value;
    }

    @Override
    public String getType(int index) {
        return index < 0 || index >= count() ? "undefined" : shared.types[offset + index];
    }

    @Override
    public ScriptValue.Type typeOf(int index) {
        return value(index).type();
    }

    @Override
    public ScriptValue getValue(int index) {
        return value(index);
    }

    @Override
    public String getString(int index) throws ScriptException {
        if (value(index) instanceof Text(var text)) return text;
        throw ScriptValues.badArgumentOf(this, index, "string");
    }

    @Override
    public ScriptCallback<Object> getCallback(int index) throws ScriptException {
        var callbacks = shared.callbacks;
        if (value(index) instanceof Callable function && callbacks != null && !shared.escaped) {
            var callback = callbacks.callback(function);
            if (callback != null) return callback;
        }
        throw ScriptValues.badArgumentOf(this, index, "function");
    }

    @Override
    public IArguments drop(int count) {
        if (count < 0) throw new IllegalArgumentException("count cannot be negative");
        return count == 0 ? this : new ValueArguments(shared, offset + count);
    }

    /**
     * The values are immutable, but a function of the calling script can only be called on its own thread: before a
     * main-thread task the functions among the arguments are dropped, as unsupported values.
     */
    @Override
    public void escapes() {
        var shared = this.shared;
        if (shared.escaped) return;
        shared.escaped = true;
        for (var i = 0; i < shared.values.length; i++) {
            if (shared.values[i] instanceof Callable function && function.function() == null) {
                shared.values[i] = Absent.INSTANCE;
                if (shared.java != null) shared.java[i] = null;
            }
        }
    }
}
