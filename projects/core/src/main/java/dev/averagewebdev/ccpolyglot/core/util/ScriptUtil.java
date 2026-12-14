// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.util;

import com.google.common.primitives.Primitives;
import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.lang.reflect.RecordComponent;
import java.nio.ByteBuffer;
import java.util.Collection;
import java.util.List;
import java.util.Map;

public class ScriptUtil {
    public static Object[] consArray(Object value, Collection<?> rest) {
        if (rest.isEmpty()) return new Object[]{ value };

        // I'm not proud of this code.
        var out = new Object[rest.size() + 1];
        out[0] = value;
        var i = 1;
        for (var additionalType : rest) out[i++] = additionalType;
        return out;
    }

    /**
     * Read a required, typed field from a table argument (e.g. a {@code { x, y }} position object).
     * <p>
     * Numbers are coerced to the requested numeric type ({@code int}/{@link Integer}, {@code long}/{@link Long} or
     * {@code double}/{@link Double}); a nested {@code record} type is coerced from a sub-table (see
     * {@link #toRecord(Map, Class)}), a union ({@link ScriptUnion}) from the value its variants take; other types ({@link String}, {@link Boolean}, {@link Map}, {@link List},
     * {@link ByteBuffer}) must match exactly.
     *
     * @param table The table to read from.
     * @param key   The field to read.
     * @param type  The expected field type.
     * @param <T>   The expected field type.
     * @return The field's value, coerced to {@code type}.
     * @throws ScriptException If the field is missing or not of the expected type.
     */
    public static <T> T getField(Map<?, ?> table, String key, Class<T> type) throws ScriptException {
        return getField(table, key, type, null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T getField(Map<?, ?> table, String key, Class<T> type, ArgumentError.@Nullable Position at) throws ScriptException {
        var value = table.get(key);
        if (at != null) return convert(value, type, at);
        if (type.isRecord() && value instanceof Map<?, ?> sub) return toRecord(sub, type, null);
        if (ScriptUnion.isUnion(type)) {
            var union = ScriptUnion.of(type);
            var actual = ScriptValue.typeOf(value);
            if (union.shape().contains(actual)) return (T) union.convert(value, actual, ArgumentError.Position.of(0, key));
            throw ScriptValues.badField(key, union.shape().stream().map(ScriptValue.Type::displayName)
                .collect(java.util.stream.Collectors.joining(" or ")), ScriptValues.getType(value));
        }

        var wrapped = Primitives.wrap(type);
        if (value instanceof Number number) {
            if (wrapped == Integer.class) return (T) Integer.valueOf((int) number.longValue());
            if (wrapped == Long.class) return (T) Long.valueOf(number.longValue());
            if (wrapped == Double.class) return (T) Double.valueOf(number.doubleValue());
        }
        if (wrapped.isInstance(value)) return (T) value;
        throw ScriptValues.badField(key, expectedTypeName(wrapped), ScriptValues.getType(value));
    }

    /**
     * Convert one value (a field, a list's item) to {@code type}, as {@link #getField(Map, String, Class)} does, failing
     * with an {@link ArgumentError} at {@code at}.
     *
     * @param value The value, as the arguments hold it.
     * @param type  The expected type.
     * @param at    Where the value is, for errors.
     * @param <T>   The expected type.
     * @return The value, coerced to {@code type}.
     * @throws ScriptException If the value is missing or not of the expected type.
     */
    @SuppressWarnings("unchecked")
    public static <T> T convert(@Nullable Object value, Class<T> type, ArgumentError.Position at) throws ScriptException {
        if (type.isRecord() && value instanceof Map<?, ?> sub) return toRecord(sub, type, at);
        if (ScriptUnion.isUnion(type)) {
            var union = ScriptUnion.of(type);
            var actual = ScriptValue.typeOf(value);
            if (actual == ScriptValue.Type.NOTHING) throw ArgumentError.type(at, union.shape(), actual);
            return (T) union.convert(value, actual, at);
        }

        var wrapped = Primitives.wrap(type);
        if (value instanceof Number number) {
            if (wrapped == Integer.class) return (T) Integer.valueOf((int) number.longValue());
            if (wrapped == Long.class) return (T) Long.valueOf(number.longValue());
            if (wrapped == Double.class) return (T) Double.valueOf(number.doubleValue());
        }
        if (wrapped.isInstance(value)) return (T) value;
        throw ArgumentError.type(at, List.of(expectedType(wrapped)), ScriptValue.typeOf(value));
    }

    /**
     * Coerce a table into a {@code record}, reading each {@linkplain Class#getRecordComponents() record component} from
     * the table by name (recursively, via {@link #getField(Map, String, Class)}) and invoking the canonical constructor.
     * A component annotated {@link Nullable @Nullable} is optional: a missing (or {@code null}) field becomes
     * {@code null}. Every other component is required.
     *
     * @param table The table to read from.
     * @param type  The record type to construct.
     * @param <T>   The record type to construct.
     * @return The constructed record.
     * @throws ScriptException If any field is missing or of the wrong type.
     */
    public static <T> T toRecord(Map<?, ?> table, Class<T> type) throws ScriptException {
        return toRecord(table, type, null);
    }

    /**
     * {@link #toRecord(Map, Class)} for an argument at {@code at}: a bad field is an {@link ArgumentError} at
     * {@code at.field(name)}, and the components' constraint annotations ({@link Constraints}) are checked.
     */
    public static <T> T toRecord(Map<?, ?> table, Class<T> type, ArgumentError.@Nullable Position at) throws ScriptException {
        var shape = RECORDS.get(type);
        var components = shape.components();
        var arguments = new Object[components.length];
        for (var i = 0; i < components.length; i++) {
            var component = components[i];
            var raw = table.get(component.name());
            var field = at == null ? null : at.field(component.name());
            if (field != null && component.constraints() != null) component.constraints().check(field, raw);
            arguments[i] = raw == null && component.nullable() ? null : getField(table, component.name(), component.type(), field);
        }

        try {
            return type.cast(shape.constructor().newInstance(arguments));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot construct record " + type.getName(), e);
        }
    }

    /** What {@link #toRecord} needs of a record, looked up once per class. */
    private record RecordShape(Component[] components, Constructor<?> constructor) {
    }

    private record Component(String name, Class<?> type, boolean nullable, @Nullable Constraints constraints) {
    }

    private static final ClassValue<RecordShape> RECORDS = new ClassValue<>() {
        @Override
        protected RecordShape computeValue(Class<?> type) {
            var components = type.getRecordComponents();
            if (components == null) throw new IllegalArgumentException(type + " is not a record");
            var out = new Component[components.length];
            var parameterTypes = new Class<?>[components.length];
            for (var i = 0; i < components.length; i++) {
                var component = components[i];
                parameterTypes[i] = component.getType();
                out[i] = new Component(component.getName(), component.getType(), isNullable(component), Constraints.of(component));
            }
            try {
                var constructor = type.getDeclaredConstructor(parameterTypes);
                constructor.setAccessible(true);
                return new RecordShape(out, constructor);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException("Cannot construct record " + type.getName(), e);
            }
        }
    };

    private static boolean isNullable(RecordComponent component) {
        return !component.getType().isPrimitive()
            && (component.isAnnotationPresent(Nullable.class) || component.getAnnotatedType().isAnnotationPresent(Nullable.class));
    }

    /** The neutral type a Java parameter or field type is read from. */
    public static ScriptValue.Type expectedType(Class<?> type) {
        type = Primitives.wrap(type);
        if (Number.class.isAssignableFrom(type)) return ScriptValue.Type.NUMBER;
        if (type == String.class || type.isEnum()) return ScriptValue.Type.STRING;
        if (type == Boolean.class) return ScriptValue.Type.BOOLEAN;
        if (Map.class.isAssignableFrom(type) || type.isRecord()) return ScriptValue.Type.MAP;
        if (List.class.isAssignableFrom(type)) return ScriptValue.Type.LIST;
        if (type == ByteBuffer.class) return ScriptValue.Type.BYTES;
        return ScriptValue.Type.OBJECT;
    }

    private static String expectedTypeName(Class<?> type) {
        if (Number.class.isAssignableFrom(type)) return "number";
        if (type == String.class) return "string";
        if (type == Boolean.class) return "boolean";
        if (Map.class.isAssignableFrom(type) || type.isRecord()) return "object";
        return type.getSimpleName();
    }
}
