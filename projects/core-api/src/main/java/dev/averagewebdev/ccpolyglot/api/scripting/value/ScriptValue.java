// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import org.jspecify.annotations.Nullable;

/**
 * A value of the language-neutral value model: what crosses between a language binding and native code, between
 * processes and between computers.
 * <p>
 * The hierarchy is closed and every value is immutable, so a value can be shared by any number of processes and
 * threads. Java code keeps writing records, maps, lists, strings and numbers; {@link #from(Object)} turns them into a
 * value once, at the boundary, and {@link #toJava()} turns a value back into plain Java objects. The Java type decides
 * the script's: a record or {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptObject} is an object, a
 * {@link java.util.Map} a map, a {@link java.util.Set} a set, any other collection or array a list.
 *
 * <ul>
 *   <li>{@link Absent}: no value (JS {@code undefined} / {@code null}, Lua {@code nil}).</li>
 *   <li>{@link Bool}, {@link Int} (integral numbers that fit in a {@code long}), {@link Float} (every other number),
 *   {@link Text}, {@link Bytes} (binary data).</li>
 *   <li>{@link ListValue} (0-based), {@link MapValue} (an object: text keys, in insertion order), {@link KeyedValue}
 *   (a map: scalar keys, in insertion order) and {@link SetValue} (distinct scalars, in insertion order).</li>
 *   <li>{@link Callable} (a function) and {@link Handle} (an object with script methods): references, compared by
 *   identity.</li>
 * </ul>
 */
public sealed interface ScriptValue permits Absent, Bool, Int, Float, Text, Bytes, ListValue, MapValue, KeyedValue, SetValue, Callable, Handle {
    /** The kind of a value, with its neutral name for messages. */
    enum Type {
        NOTHING("nothing"),
        BOOLEAN("boolean"),
        NUMBER("number"),
        STRING("string"),
        BYTES("bytes"),
        LIST("list"),
        MAP("map"),
        FUNCTION("function"),
        OBJECT("object");

        private final String displayName;

        Type(String displayName) {
            this.displayName = displayName;
        }

        /** The neutral name of this type, as used in error messages ({@code "number"}, {@code "list"}, …). */
        public String displayName() {
            return displayName;
        }
    }

    /**
     * How large a converted value may be.
     *
     * @param maxDepth  How deeply lists and maps may be nested.
     * @param maxValues How many values a conversion may produce in all (every list item and map entry counts).
     */
    record Limits(int maxDepth, int maxValues) {
        /** The limits used unless a caller gives others. */
        public static final Limits DEFAULT = new Limits(128, 1 << 20);

        public Limits {
            if (maxDepth < 1) throw new IllegalArgumentException("maxDepth must be positive");
            if (maxValues < 1) throw new IllegalArgumentException("maxValues must be positive");
        }
    }

    /** The kind of this value. */
    Type type();

    /**
     * This value as plain Java objects: {@code null}, {@link Boolean}, {@link Long}, {@link Double}, {@link String}, a
     * read-only {@link java.nio.ByteBuffer}, an unmodifiable {@link java.util.List} or insertion-ordered
     * {@link java.util.Map} of such objects (an {@link Absent} item or entry is {@code null}), or the target of a
     * {@link Callable} / {@link Handle}.
     *
     * @return The Java object.
     */
    @Nullable Object toJava();

    /**
     * Convert a Java object with the {@linkplain Limits#DEFAULT default limits}.
     *
     * @param value The Java object.
     * @return The value.
     * @throws ScriptException If the object is cyclic or exceeds the limits.
     * @see #from(Object, Limits)
     */
    static ScriptValue from(@Nullable Object value) throws ScriptException {
        return ScriptValueConverter.from(value, Limits.DEFAULT);
    }

    /**
     * Convert a Java object:
     * <ul>
     *   <li>{@code null} and an empty {@link java.util.Optional} are {@link Absent}; a present {@code Optional} is its
     *   value.</li>
     *   <li>{@link Boolean} is {@link Bool}; a {@link Number} is {@link Int} when it is integral and fits in a
     *   {@code long} (also a {@code double} such as {@code 2.0}), else {@link Float} (also NaN, the infinities and
     *   {@code -0.0}).</li>
     *   <li>{@link CharSequence}, {@link Character} and an {@link Enum} (its {@link Enum#name()}) are {@link Text}.</li>
     *   <li>{@code byte[]} and {@link java.nio.ByteBuffer} (its remaining bytes) are copied into {@link Bytes}.</li>
     *   <li>Other arrays (also of primitives) and every {@link java.util.Collection} are {@link ListValue}s.</li>
     *   <li>A {@link java.util.Map} is a {@link MapValue}: an integral number key becomes its decimal text, another
     *   key its {@code toString()}; {@code null} keys are skipped, {@code null} values kept as {@link Absent}. A record
     *   is a {@link MapValue} of its components.</li>
     *   <li>An {@link dev.averagewebdev.ccpolyglot.api.scripting.IFunction} is a {@link Callable}; a {@link ScriptValue}
     *   stays itself; any other object is a {@link Handle} (a binding shows its script methods, if it has any).</li>
     * </ul>
     *
     * @param value  The Java object.
     * @param limits The limits of this conversion.
     * @return The value.
     * @throws ScriptException If the object is cyclic or exceeds the limits (kind
     *                         {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptError.Kind#LIMIT}).
     */
    static ScriptValue from(@Nullable Object value, Limits limits) throws ScriptException {
        return ScriptValueConverter.from(value, limits);
    }

    /** The neutral type name of a plain Java object, as {@link #from(Object)} would convert it. */
    static Type typeOf(@Nullable Object value) {
        return ScriptValueConverter.typeOf(value);
    }

    /**
     * A number value: {@link Int} when {@code value} is integral and fits in a {@code long} (but not {@code -0.0}),
     * else {@link Float}.
     *
     * @param value The number.
     * @return The value.
     */
    static ScriptValue number(double value) {
        if (value == Math.rint(value) && value >= -0x1p63 && value < 0x1p63 && !(value == 0 && Double.doubleToRawLongBits(value) != 0)) {
            return Int.of((long) value);
        }
        return new Float(value);
    }

    /** A number value of a {@code long}: always {@link Int}. */
    static ScriptValue number(long value) {
        return Int.of(value);
    }
}
