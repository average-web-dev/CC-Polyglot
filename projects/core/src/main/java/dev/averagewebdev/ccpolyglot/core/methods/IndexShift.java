// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.methods;

import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.scripting.Outcome;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import org.jspecify.annotations.Nullable;

/**
 * Shifts {@link dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index @Index} values between the calling
 * language's base ({@link IArguments#indexBase()}) and Java's (0). Nothing happens for a language that counts from 0.
 */
public final class IndexShift {
    private IndexShift() {
    }

    /**
     * The arguments with their indices counted from 0.
     *
     * @param shapes Where the indices are, by argument position.
     * @param args   The arguments as the language passed them.
     * @return The arguments a native reads.
     * @throws ScriptException If an argument cannot be read.
     */
    public static IArguments arguments(@Nullable IndexShape[] shapes, IArguments args) throws ScriptException {
        var base = args.indexBase();
        if (base == 0) return args;
        if (args instanceof ValueArguments values) return values.fromZero(shapes);

        var values = new ScriptValue[args.count()];
        var types = new String[values.length];
        for (var i = 0; i < values.length; i++) {
            var shape = i < shapes.length ? shapes[i] : null;
            values[i] = shape == null ? args.getValue(i) : shape.shift(args.getValue(i), -base);
            types[i] = args.getType(i);
        }
        return new ValueArguments(values, types, null, 0);
    }

    /**
     * A result with its indices counted from the calling language's base.
     *
     * @param shape  Where the indices are.
     * @param result The native's result.
     * @param args   The arguments as the language passed them (their base).
     * @return The result the language gets.
     * @throws ScriptException If the result cannot be converted.
     */
    public static MethodResult result(IndexShape shape, MethodResult result, IArguments args) throws ScriptException {
        var base = args.indexBase();
        if (base == 0 || result.getCallback() != null || result.getDestination() != null) return result;
        var values = result.getResult();
        if (values == null || values.length == 0 || values[0] == null) return result;
        var value = values[0];
        // A "nothing to do" outcome keeps its reason; its value is shifted like any other.
        if (value instanceof Outcome.Nothing<?> nothing) {
            return MethodResult.of(Outcome.nothing(shift(shape, nothing.value(), base), nothing.reason()));
        }
        if (value instanceof Outcome.Done<?> done) value = done.value();
        return MethodResult.of(shift(shape, value, base));
    }

    /**
     * A value with its indices shifted by {@code delta}.
     *
     * @param shape Where the indices are.
     * @param value The value.
     * @param delta What to add.
     * @return The shifted value.
     * @throws ScriptException If the value cannot be converted.
     */
    public static ScriptValue shift(IndexShape shape, @Nullable Object value, int delta) throws ScriptException {
        return shape.shift(ScriptValue.from(value), delta);
    }

    /**
     * Mark a range error of an index argument: a language that counts from another base shows the bounds shifted.
     *
     * @param e The error.
     * @return The error to throw.
     */
    public static ScriptException indexError(ScriptException e) {
        var error = e.getError();
        if (error.kind() != ScriptError.Kind.ARGUMENT_RANGE || error.fields().containsKey("index")) return e;
        var marked = new ScriptException(error.withField("index", Bool.of(true)));
        marked.setStackTrace(e.getStackTrace());
        return marked;
    }
}
