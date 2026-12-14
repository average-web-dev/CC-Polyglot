// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Bool;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ListValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Neutral errors for a bad argument, with where it is and what was wrong, so that each language binding can word
 * them its own way (the JS binding as Node's {@code ERR_INVALID_ARG_TYPE} &amp; co.). The generated argument parsing of
 * {@link ScriptFunction}s throws them; native code may throw them for checks of its own.
 * <p>
 * Fields of the {@link ScriptError}: {@code argument} (the index, from 0), {@code name} (the parameter's name, with
 * the path into it: {@code "options.encoding"}, {@code "args[2]"}), {@code path} (the keys and indexes from the
 * argument to the bad value), and per kind {@code expected} (neutral type names) and {@code actual},
 * {@code reason}, or {@code min} / {@code max} / {@code integer}.
 */
public final class ArgumentError {
    private ArgumentError() {
    }

    /**
     * Where a bad value is.
     *
     * @param argument The argument's index, from 0.
     * @param name     The name in messages, or {@code null} if unknown.
     * @param path     The keys ({@link String}) and list indexes ({@link Integer}) from the argument to the value.
     */
    public record Position(int argument, @Nullable String name, List<Object> path) {
        public Position {
            path = List.copyOf(path);
        }

        public static Position of(int argument, @Nullable String name) {
            return new Position(argument, name, List.of());
        }

        /** The field {@code key} of the value here. */
        public Position field(String key) {
            return new Position(argument, name == null ? null : name + "." + key, append(key));
        }

        /** The item {@code index} (from 0) of the list here. */
        public Position item(int index) {
            return new Position(argument, name == null ? null : name + "[" + index + "]", append(index));
        }

        /** This position, called {@code name} in messages. */
        public Position named(String name) {
            return new Position(argument, name, path);
        }

        private List<Object> append(Object key) {
            var out = new ArrayList<>(path);
            out.add(key);
            return out;
        }
    }

    /** A value of the wrong type ({@link ScriptError.Kind#ARGUMENT_TYPE}). */
    public static ScriptException type(Position at, Collection<ScriptValue.Type> expected, ScriptValue.Type actual) {
        var fields = fields(at);
        fields.put("expected", ListValue.of(expected.stream().map(t -> (ScriptValue) Text.of(t.displayName())).toList()));
        fields.put("actual", Text.of(actual.displayName()));
        var names = expected.stream().map(ScriptValue.Type::displayName).collect(Collectors.joining(" or "));
        return error(ScriptError.Kind.ARGUMENT_TYPE, at, names + " expected, got " + actual.displayName(), fields);
    }

    /** A value of the right type that is not allowed ({@link ScriptError.Kind#ARGUMENT_VALUE}). */
    public static ScriptException value(Position at, String reason) {
        var fields = fields(at);
        fields.put("reason", Text.of(reason));
        return error(ScriptError.Kind.ARGUMENT_VALUE, at, reason, fields);
    }

    /**
     * A number out of its range ({@link ScriptError.Kind#ARGUMENT_RANGE}).
     *
     * @param at      Where the number is.
     * @param min     The smallest allowed value ({@link Double#NEGATIVE_INFINITY}: none).
     * @param max     The largest allowed value ({@link Double#POSITIVE_INFINITY}: none).
     * @param integer Whether the number was not an integer (rather than out of {@code [min, max]}).
     */
    public static ScriptException range(Position at, double min, double max, boolean integer) {
        var fields = fields(at);
        if (min != Double.NEGATIVE_INFINITY) fields.put("min", ScriptValue.number(min));
        if (max != Double.POSITIVE_INFINITY) fields.put("max", ScriptValue.number(max));
        if (integer) fields.put("integer", Bool.TRUE);
        return error(ScriptError.Kind.ARGUMENT_RANGE, at, rangeReason(min, max, integer), fields);
    }

    /**
     * What a {@link #range} error says is wrong ({@code must be >= 0 and <= 15}): the part of its message in brackets.
     *
     * @param min     The smallest allowed value ({@link Double#NEGATIVE_INFINITY} for none).
     * @param max     The largest allowed value ({@link Double#POSITIVE_INFINITY} for none).
     * @param integer Whether the number was not an integer.
     * @return The reason.
     */
    public static String rangeReason(double min, double max, boolean integer) {
        if (integer) return "must be an integer";
        if (min != Double.NEGATIVE_INFINITY && max != Double.POSITIVE_INFINITY) {
            return "must be >= " + format(min) + " and <= " + format(max);
        }
        if (min != Double.NEGATIVE_INFINITY) return "must be >= " + format(min);
        if (max != Double.POSITIVE_INFINITY) return "must be <= " + format(max);
        return "must be a finite number";
    }

    /**
     * An index or position out of its range: a {@link #range} error with the field {@code index}, so that a language
     * counting from another base than 0 shows the bounds in its own count.
     *
     * @param at  Where the index is.
     * @param min The smallest allowed index, counted from 0.
     * @param max The largest allowed index, counted from 0.
     */
    public static ScriptException indexRange(Position at, int min, int max) {
        var error = range(at, min, max, false).getError();
        return new ScriptException(error.withField("index", Bool.TRUE));
    }

    /**
     * An argument error of a function whose arguments were forwarded to it from a call with others in front (a device
     * method reached through {@code peripheral.call(device, method, ...args)}). Its positions stay those of the
     * function; the fields {@code function} (its name) and {@code offset} (where its arguments start in the call)
     * let a binding name the function and find the values in the call. Other errors are returned unchanged.
     *
     * @param e        The error the function raised.
     * @param function The function's name.
     * @param offset   The index in the call of the function's first argument.
     * @return The error to throw.
     */
    public static ScriptException forwarded(ScriptException e, String function, int offset) {
        var error = e.getError();
        if (error.code() != null || error.fields().containsKey("function")) return e;
        switch (error.kind()) {
            case ARGUMENT_TYPE, ARGUMENT_VALUE, ARGUMENT_RANGE -> {
                var forwarded = new ScriptException(error.withField("function", Text.of(function)).withField("offset", Int.of(offset)));
                forwarded.initCause(e);
                return forwarded;
            }
            default -> {
                return e;
            }
        }
    }

    private static Map<String, ScriptValue> fields(Position at) {
        var fields = new LinkedHashMap<String, ScriptValue>();
        fields.put("argument", Int.of(at.argument()));
        if (at.name() != null) fields.put("name", Text.of(at.name()));
        if (!at.path().isEmpty()) {
            fields.put("path", ListValue.of(at.path().stream()
                .map(key -> key instanceof Integer index ? (ScriptValue) Int.of(index) : Text.of(key.toString()))
                .toList()));
        }
        return fields;
    }

    private static ScriptException error(
        ScriptError.Kind kind, Position at, String detail, Map<String, ScriptValue> fields
    ) {
        var where = at.name() == null ? "" : " '" + at.name() + "'";
        var message = "bad argument #" + (at.argument() + 1) + where + " (" + detail + ")";
        return new ScriptException(new ScriptError(kind, null, message, fields));
    }

    private static String format(double value) {
        return value == Math.rint(value) && Math.abs(value) < 1e15 ? Long.toString((long) value) : Double.toString(value);
    }
}
