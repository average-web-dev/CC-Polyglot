// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import org.jspecify.annotations.Nullable;

import dev.averagewebdev.ccpolyglot.api.scripting.value.Int;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.api.scripting.value.Text;

import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Various utility functions for operating with script values.
 *
 * @see IArguments
 */
public final class ScriptValues {
    private ScriptValues() {
    }

    /**
     * Encode a script string into a read-only {@link ByteBuffer}.
     *
     * @param string The string to encode.
     * @return The encoded string.
     */
    public static ByteBuffer encode(String string) {
        var chars = new byte[string.length()];
        for (var i = 0; i < chars.length; i++) {
            var c = string.charAt(i);
            chars[i] = c < 256 ? (byte) c : 63;
        }

        return ByteBuffer.wrap(chars).asReadOnlyBuffer();
    }

    /**
     * Returns a more detailed representation of this number's type. If this is finite, it will just return "number",
     * otherwise it returns whether it is infinite or NaN.
     *
     * @param value The value to extract the type for.
     * @return This value's numeric type.
     */
    public static String getNumericType(double value) {
        if (Double.isNaN(value)) return "nan";
        if (value == Double.POSITIVE_INFINITY) return "inf";
        if (value == Double.NEGATIVE_INFINITY) return "-inf";
        return "number";
    }

    /**
     * Get the neutral name of the given value's type.
     *
     * @param value The value whose type we are trying to compute.
     * @return The type's neutral name ({@link ScriptValue.Type#displayName()}), such as {@code "string"},
     * {@code "list"} or {@code "nothing"}.
     */
    public static String getType(@Nullable Object value) {
        return ScriptValue.typeOf(value).displayName();
    }

    /**
     * Construct a "bad argument" exception, from an {@link IArguments} argument and an expected type.
     *
     * @param arguments The current arguments.
     * @param index     The argument number, starting from 0.
     * @param expected  The expected type for this argument.
     * @return The constructed exception, which should be thrown immediately.
     */
    public static ScriptException badArgumentOf(IArguments arguments, int index, String expected) {
        return badArgument(index, expected, arguments.getType(index));
    }

    /**
     * Construct a "bad argument" exception (kind {@link ScriptError.Kind#ARGUMENT_TYPE}), from an expected and actual
     * type. Its fields are {@code argument} (the index, from 0), {@code expected} and {@code actual}.
     *
     * @param index    The argument number, starting from 0.
     * @param expected The expected type for this argument.
     * @param actual   The provided type for this argument.
     * @return The constructed exception, which should be thrown immediately.
     */
    public static ScriptException badArgument(int index, String expected, String actual) {
        return typeError("bad argument #" + (index + 1) + " (" + expected + " expected, got " + actual + ")",
            "argument", Int.of(index), expected, actual);
    }

    /**
     * Construct an exception for a list item of the wrong type (kind {@link ScriptError.Kind#ARGUMENT_TYPE}).
     *
     * @param index    The index in the list, starting from 0.
     * @param expected The expected type for this item.
     * @param actual   The provided type for this item.
     * @return The constructed exception, which should be thrown immediately.
     */
    public static ScriptException badItem(int index, String expected, String actual) {
        return typeError("bad item #" + index + " (" + expected + " expected, got " + actual + ")",
            "item", Int.of(index), expected, actual);
    }

    /**
     * Construct a field exception (kind {@link ScriptError.Kind#ARGUMENT_TYPE}), from an expected and actual type.
     *
     * @param key      The name of the field.
     * @param expected The expected type for this field.
     * @param actual   The provided type for this field.
     * @return The constructed exception, which should be thrown immediately.
     */
    public static ScriptException badField(String key, String expected, String actual) {
        return typeError("bad field '" + key + "' (" + expected + " expected, got " + actual + ")",
            "field", Text.of(key), expected, actual);
    }

    private static ScriptException typeError(String message, String where, ScriptValue position, String expected, String actual) {
        var fields = new LinkedHashMap<String, ScriptValue>();
        fields.put(where, position);
        fields.put("expected", Text.of(expected));
        fields.put("actual", Text.of(actual));
        return new ScriptException(new ScriptError(ScriptError.Kind.ARGUMENT_TYPE, null, message, fields));
    }

    /**
     * Ensure a numeric argument is finite (i.e. not infinite or {@link Double#NaN}.
     *
     * @param index The argument index to check.
     * @param value The value to check.
     * @return The input {@code value}.
     * @throws ScriptException If this is not a finite number.
     */
    public static Number checkFiniteNum(int index, Number value) throws ScriptException {
        checkFinite(index, value.doubleValue());
        return value;
    }

    /**
     * Ensure a numeric argument is finite (i.e. not infinite or {@link Double#NaN}.
     *
     * @param index The argument index to check.
     * @param value The value to check.
     * @return The input {@code value}.
     * @throws ScriptException If this is not a finite number.
     */
    public static double checkFinite(int index, double value) throws ScriptException {
        if (!Double.isFinite(value)) throw badArgument(index, "number", getNumericType(value));
        return value;
    }

    /**
     * Ensure a string is a valid enum value.
     *
     * @param index The argument index to check.
     * @param klass The class of the enum instance.
     * @param value The value to extract.
     * @param <T>   The type of enum we are extracting.
     * @return The parsed enum value.
     * @throws ScriptException If this is not a known enum value.
     */
    public static <T extends Enum<T>> T checkEnum(int index, Class<T> klass, String value) throws ScriptException {
        for (var possibility : klass.getEnumConstants()) {
            if (possibility.name().equalsIgnoreCase(value)) return possibility;
        }

        throw new ScriptException(new ScriptError(ScriptError.Kind.ARGUMENT_VALUE, null,
            "bad argument #" + (index + 1) + " (unknown option " + value + ")", Map.of("argument", Int.of(index))));
    }
}
