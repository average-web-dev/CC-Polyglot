// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The arguments passed to a function, as the generated argument parsing of a {@link ScriptFunction} reads them.
 * <p>
 * A {@link ScriptFunction} declares its parameters instead of taking these (see there). A function receives them only
 * where it passes a call on unchanged: {@code peripheral.call} forwards a device method's arguments,
 * {@link IDynamicObject} and {@link dev.averagewebdev.ccpolyglot.api.peripheral.IDynamicPeripheral} receive the
 * arguments of a method chosen at run time. Code that reads them by hand gets no named argument errors; throw an
 * {@link ArgumentError} to report a bad one.
 */
public interface IArguments {
    /**
     * Get the number of arguments passed to this function.
     *
     * @return The number of passed arguments.
     */
    int count();

    /**
     * The number the calling language counts indices and positions from: 0 in JavaScript, 1 in Lua. Natives count
     * from 0; a parameter or result marked {@link dev.averagewebdev.ccpolyglot.api.scripting.constraint.Index @Index}
     * is shifted by this. Code that reads the arguments by hand shifts with {@link #getIndex} / {@link #optIndex}.
     *
     * @return The base of the calling language.
     */
    default int indexBase() {
        return 0;
    }

    /**
     * Get an argument that is an index or position, counted from 0 whatever language called.
     *
     * @param index The argument number.
     * @return The index, from 0.
     * @throws ScriptException If the value is not an integer.
     */
    default int getIndex(int index) throws ScriptException {
        return getInt(index) - indexBase();
    }

    /**
     * Get an optional argument that is an index or position, counted from 0 whatever language called.
     *
     * @param index The argument number.
     * @return The index, from 0, or empty if not given.
     * @throws ScriptException If the value is not an integer.
     */
    default Optional<Integer> optIndex(int index) throws ScriptException {
        return optInt(index).map(x -> x - indexBase());
    }

    /**
     * Get the argument at the specific index. The returned value must obey the following conversion rules:
     *
     * <ul>
     *   <li>Script strings will be represented by a {@link String}.</li>
     *   <li>Script numbers will be represented by a {@link Number}.</li>
     *   <li>Script booleans will be represented by a {@link Boolean}.</li>
     *   <li>Script objects will be represented by an unmodifiable {@link Map} with {@link String} keys.</li>
     *   <li>Script arrays will be represented by an unmodifiable {@link List}, indexed from 0 (a hole is
     *   {@code null}).</li>
     *   <li>Binary data (a JS {@code Uint8Array}, any other typed array, {@code DataView} or {@code ArrayBuffer}) will
     *   be represented by a read-only {@link ByteBuffer} holding a copy of its bytes.</li>
     *   <li>Script values of any other type will be represented by a {@code null} value.</li>
     * </ul>
     *
     * @param index The argument number.
     * @return The argument's value, or {@code null} if not present.
     * @throws ScriptException          If the argument cannot be converted to Java. This should be thrown in extraneous
     *                               circumstances (if the conversion would allocate too much memory) and should
     *                               <em>not</em> be thrown if the original argument is not present or is an unsupported
     *                               data type (such as a function).
     * @throws IllegalStateException If accessing these arguments outside the scope of the original function. See
     *                               {@link #escapes()}.
     */
    @Nullable
    Object get(int index) throws ScriptException;

    /**
     * Get the type name of the argument at the specific index.
     * <p>
     * This method is meant to be used in error reporting (namely with {@link ScriptValues#badArgumentOf(IArguments, int, String)}),
     * and should not be used to determine the actual type of an argument.
     *
     * @param index The argument number.
     * @return The name of this type.
     * @see ScriptValues#getType(Object)
     */
    String getType(int index);

    /**
     * Get the neutral type of the argument at the specific index, e.g. to choose between overloads. A missing argument
     * is {@link ScriptValue.Type#NOTHING}.
     *
     * @param index The argument number.
     * @return The argument's type.
     * @throws ScriptException If the argument cannot be converted to Java (see {@link #get(int)}).
     */
    default ScriptValue.Type typeOf(int index) throws ScriptException {
        return ScriptValue.typeOf(get(index));
    }

    /**
     * Get a function argument as a callback native code may call later (see {@link ScriptCallback}).
     *
     * @param index The argument number.
     * @return The callback.
     * @throws ScriptException If the value is not a function, or these arguments cannot hand out callbacks.
     */
    default ScriptCallback<Object> getCallback(int index) throws ScriptException {
        throw ScriptValues.badArgumentOf(this, index, "function");
    }

    /**
     * Drop a number of arguments. The returned arguments instance will access arguments at position {@code i + count},
     * rather than {@code i}. However, errors will still use the given argument index.
     *
     * @param count The number of arguments to drop.
     * @return The new {@link IArguments} instance.
     */
    IArguments drop(int count);

    /**
     * Get an array containing all as {@link Object}s.
     *
     * @return All arguments.
     * @throws ScriptException If an error occurred while fetching an argument.
     * @see #get(int) To get a single argument.
     */
    default Object[] getAll() throws ScriptException {
        var result = new Object[count()];
        for (var i = 0; i < result.length; i++) result[i] = get(i);
        return result;
    }

    /**
     * Get an argument as a double.
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not a number.
     * @see #getFiniteDouble(int) if you require this to be finite (i.e. not infinite or NaN).
     */
    default double getDouble(int index) throws ScriptException {
        var value = get(index);
        if (!(value instanceof Number number)) throw ScriptValues.badArgumentOf(this, index, "number");
        return number.doubleValue();
    }

    /**
     * Get an argument as an integer.
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not an integer.
     */
    default int getInt(int index) throws ScriptException {
        return (int) getLong(index);
    }

    /**
     * Get an argument as a long.
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not a long.
     */
    default long getLong(int index) throws ScriptException {
        var value = get(index);
        if (!(value instanceof Number number)) throw ScriptValues.badArgumentOf(this, index, "number");
        return ScriptValues.checkFiniteNum(index, number).longValue();
    }

    /**
     * Get an argument as a finite number (not infinite or NaN).
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not finite.
     */
    default double getFiniteDouble(int index) throws ScriptException {
        return ScriptValues.checkFinite(index, getDouble(index));
    }

    /**
     * Get an argument as a boolean.
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not a boolean.
     */
    default boolean getBoolean(int index) throws ScriptException {
        var value = get(index);
        if (!(value instanceof Boolean bool)) throw ScriptValues.badArgumentOf(this, index, "boolean");
        return bool;
    }

    /**
     * Get an argument as a string.
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not a string.
     */
    default String getString(int index) throws ScriptException {
        var value = get(index);
        if (!(value instanceof String string)) throw ScriptValues.badArgumentOf(this, index, "string");
        return string;
    }

    /**
     * Get the argument, converting it to a string by following script conventions.
     * <p>
     * Unlike {@code Objects.toString(arguments.get(i))}, this follows JS's {@code String(v)} for primitives, so
     * {@code undefined} (or a missing argument) is converted to {@code "undefined"} and {@code null} to {@code "null"}.
     * Objects and functions use their type and hash.
     *
     * @param index The argument number.
     * @return The argument's representation as a string.
     * @throws ScriptException          If the argument cannot be converted to Java. This should be thrown in extraneous
     *                               circumstances (if the conversion would allocate too much memory) and should
     *                               <em>not</em> be thrown if the original argument is not present or is an unsupported
     *                               data type (such as a function).
     * @throws IllegalStateException If accessing these arguments outside the scope of the original function. See
     *                               {@link #escapes()}.
     * @see Coerced
     */
    default String getStringCoerced(int index) throws ScriptException {
        var value = get(index);
        if (value == null) return "undefined".equals(getType(index)) ? "undefined" : "null";
        if (value instanceof Boolean || value instanceof String) return value.toString();
        if (value instanceof Number number) {
            var asDouble = number.doubleValue();
            var asInt = (int) asDouble;
            return asInt == asDouble ? Integer.toString(asInt) : Double.toString(asDouble);
        }

        // This is somewhat bogus - the hash codes don't match up - but it's a good approximation.
        return String.format("%s: %08x", getType(index), value.hashCode());
    }

    /**
     * Get a binary argument (a {@code Uint8Array} or other typed array, {@code DataView} or {@code ArrayBuffer}) or a
     * string as a byte array. A string gives one byte per character (Latin-1, see {@link ScriptValues#encode(String)}).
     *
     * @param index The argument number.
     * @return The argument's value. This is a <em>read only</em> buffer.
     * @throws ScriptException If the value is neither binary data nor a string.
     */
    default ByteBuffer getBytes(int index) throws ScriptException {
        var value = get(index);
        if (value instanceof ByteBuffer bytes) return bytes.asReadOnlyBuffer();
        if (value instanceof String string) return ScriptValues.encode(string);
        throw ScriptValues.badArgumentOf(this, index, "string or Uint8Array");
    }

    /**
     * Get the argument as bytes: binary data as it is (see {@link #getBytes(int)}), anything else as the Latin-1 bytes
     * of {@link #getStringCoerced(int)}.
     *
     * @param index The argument number.
     * @return The argument's value. This is a <em>read only</em> buffer.
     * @throws ScriptException If the argument cannot be converted to Java.
     */
    default ByteBuffer getBytesCoerced(int index) throws ScriptException {
        if (get(index) instanceof ByteBuffer bytes) return bytes.asReadOnlyBuffer();
        return ScriptValues.encode(getStringCoerced(index));
    }

    /**
     * Get a string argument as an enum value.
     *
     * @param index The argument number.
     * @param klass The type of enum to parse.
     * @param <T>   The type of enum to parse.
     * @return The argument's value.
     * @throws ScriptException If the value is not a string or not a valid option for this enum.
     */
    default <T extends Enum<T>> T getEnum(int index, Class<T> klass) throws ScriptException {
        return ScriptValues.checkEnum(index, klass, getString(index));
    }

    /**
     * Get an argument as a table (a script object).
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not a table.
     */
    default Map<?, ?> getTable(int index) throws ScriptException {
        var value = get(index);
        if (!(value instanceof Map)) throw ScriptValues.badArgumentOf(this, index, "object");
        return (Map<?, ?>) value;
    }

    /**
     * Get an argument as a list (a script array), indexed from 0. An empty map is an empty list too: a language
     * without arrays (Lua) cannot tell an empty table's kind.
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value is not a list.
     */
    default List<?> getList(int index) throws ScriptException {
        var value = get(index);
        if (value instanceof Map<?, ?> map && map.isEmpty()) return List.of();
        if (!(value instanceof List)) throw ScriptValues.badArgumentOf(this, index, "array");
        return (List<?>) value;
    }

    /**
     * Get an argument as a list (a script array), indexed from 0.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not a list.
     */
    default Optional<List<?>> optList(int index) throws ScriptException {
        var value = get(index);
        if (value == null) return Optional.empty();
        if (value instanceof Map<?, ?> map && map.isEmpty()) return Optional.of(List.of());
        if (!(value instanceof List)) throw ScriptValues.badArgumentOf(this, index, "array");
        return Optional.of((List<?>) value);
    }

    /**
     * Get an argument as a neutral {@link ScriptValue}, for natives that take any value (a modem payload, an event
     * argument). A missing argument is {@link dev.averagewebdev.ccpolyglot.api.scripting.value.Absent}.
     *
     * @param index The argument number.
     * @return The argument's value.
     * @throws ScriptException If the value cannot be converted (it is too large or nested too deeply).
     */
    default ScriptValue getValue(int index) throws ScriptException {
        return ScriptValue.from(get(index));
    }


    /**
     * Get an argument as a double.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not a number.
     */
    default Optional<Double> optDouble(int index) throws ScriptException {
        var value = get(index);
        if (value == null) return Optional.empty();
        if (!(value instanceof Number number)) throw ScriptValues.badArgumentOf(this, index, "number");
        return Optional.of(number.doubleValue());
    }

    /**
     * Get an argument as an int.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not a number.
     */
    default Optional<Integer> optInt(int index) throws ScriptException {
        return optLong(index).map(Long::intValue);
    }

    /**
     * Get an argument as a long.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not a number.
     */
    default Optional<Long> optLong(int index) throws ScriptException {
        var value = get(index);
        if (value == null) return Optional.empty();
        if (!(value instanceof Number number)) throw ScriptValues.badArgumentOf(this, index, "number");
        return Optional.of(ScriptValues.checkFiniteNum(index, number).longValue());
    }

    /**
     * Get an argument as a finite number (not infinite or NaN).
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not finite.
     */
    default Optional<Double> optFiniteDouble(int index) throws ScriptException {
        var value = optDouble(index);
        if (value.isPresent()) ScriptValues.checkFiniteNum(index, value.get());
        return value;
    }

    /**
     * Get an argument as a boolean.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not a boolean.
     */
    default Optional<Boolean> optBoolean(int index) throws ScriptException {
        var value = get(index);
        if (value == null) return Optional.empty();
        if (!(value instanceof Boolean bool)) throw ScriptValues.badArgumentOf(this, index, "boolean");
        return Optional.of(bool);
    }

    /**
     * Get an argument as a string.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not a string.
     */
    default Optional<String> optString(int index) throws ScriptException {
        var value = get(index);
        if (value == null) return Optional.empty();
        if (!(value instanceof String string)) throw ScriptValues.badArgumentOf(this, index, "string");
        return Optional.of(string);
    }

    /**
     * Get a binary or string argument as a byte array, see {@link #getBytes(int)}.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present. This is a <em>read only</em> buffer.
     * @throws ScriptException If the value is neither binary data nor a string.
     */
    default Optional<ByteBuffer> optBytes(int index) throws ScriptException {
        return get(index) == null ? Optional.empty() : Optional.of(getBytes(index));
    }

    /**
     * Get a string argument as an enum value.
     *
     * @param index The argument number.
     * @param klass The type of enum to parse.
     * @param <T>   The type of enum to parse.
     * @return The argument's value.
     * @throws ScriptException If the value is not a string or not a valid option for this enum.
     */
    default <T extends Enum<T>> Optional<T> optEnum(int index, Class<T> klass) throws ScriptException {
        var str = optString(index);
        return str.isPresent() ? Optional.of(ScriptValues.checkEnum(index, klass, str.get())) : Optional.empty();
    }

    /**
     * Get an argument as a table.
     *
     * @param index The argument number.
     * @return The argument's value, or {@link Optional#empty()} if not present.
     * @throws ScriptException If the value is not a table.
     */
    default Optional<Map<?, ?>> optTable(int index) throws ScriptException {
        var value = get(index);
        if (value == null) return Optional.empty();
        if (!(value instanceof Map)) throw ScriptValues.badArgumentOf(this, index, "object");
        return Optional.of((Map<?, ?>) value);
    }


    /**
     * Get an argument as a double.
     *
     * @param index The argument number.
     * @param def   The default value, if this argument is not given.
     * @return The argument's value, or {@code def} if none was provided.
     * @throws ScriptException If the value is not a number.
     */
    default double optDouble(int index, double def) throws ScriptException {
        return optDouble(index).orElse(def);
    }

    /**
     * Get an argument as an int.
     *
     * @param index The argument number.
     * @param def   The default value, if this argument is not given.
     * @return The argument's value, or {@code def} if none was provided.
     * @throws ScriptException If the value is not a number.
     */
    default int optInt(int index, int def) throws ScriptException {
        return optInt(index).orElse(def);
    }

    /**
     * Get an argument as a long.
     *
     * @param index The argument number.
     * @param def   The default value, if this argument is not given.
     * @return The argument's value, or {@code def} if none was provided.
     * @throws ScriptException If the value is not a number.
     */
    default long optLong(int index, long def) throws ScriptException {
        return optLong(index).orElse(def);
    }

    /**
     * Get an argument as a finite number (not infinite or NaN).
     *
     * @param index The argument number.
     * @param def   The default value, if this argument is not given.
     * @return The argument's value, or {@code def} if none was provided.
     * @throws ScriptException If the value is not finite.
     */
    default double optFiniteDouble(int index, double def) throws ScriptException {
        return optFiniteDouble(index).orElse(def);
    }

    /**
     * Get an argument as a boolean.
     *
     * @param index The argument number.
     * @param def   The default value, if this argument is not given.
     * @return The argument's value, or {@code def} if none was provided.
     * @throws ScriptException If the value is not a boolean.
     */
    default boolean optBoolean(int index, boolean def) throws ScriptException {
        return optBoolean(index).orElse(def);
    }

    /**
     * Get an argument as a string.
     *
     * @param index The argument number.
     * @param def   The default value, if this argument is not given.
     * @return The argument's value, or {@code def} if none was provided.
     * @throws ScriptException If the value is not a string.
     */
    @Nullable
    @Contract("_, !null -> !null")
    default String optString(int index, @Nullable String def) throws ScriptException {
        return optString(index).orElse(def);
    }

    /**
     * Get an argument as a table.
     *
     * @param index The argument number.
     * @param def   The default value, if this argument is not given.
     * @return The argument's value, or {@code def} if none was provided.
     * @throws ScriptException If the value is not a table.
     */
    @Nullable
    @Contract("_, !null -> !null")
    default Map<?, ?> optTable(int index, @Nullable Map<Object, Object> def) throws ScriptException {
        return optTable(index).orElse(def);
    }

    /**
     * Mark these arguments as escaping the scope of the current function call.
     * <p>
     * Some {@link IArguments} implementations provide a view over the underlying script data structures, allowing for
     * zero-copy implementations of some methods (such as {@link #getBytes(int)}).
     * However, this means the arguments can only be accessed inside the current function call.
     * <p>
     * If the arguments escape the scope of the current call (for instance, are later accessed on the main server
     * thread), then these arguments must be marked as "escaping", which may choose to perform a copy of the underlying
     * arguments.
     * <p>
     * If you are using {@link ScriptFunction#mainThread()}, this will be done automatically. However, if you call
     * {@link IContext#issueMainThreadTask(ScriptTask)} (or similar), then you will need to mark arguments as escaping
     * yourself.
     *
     * @throws ScriptException          For the same reasons as {@link #get(int)}.
     * @throws IllegalStateException If marking these arguments as escaping outside the scope of the original function.
     */
    default void escapes() throws ScriptException {
    }
}
