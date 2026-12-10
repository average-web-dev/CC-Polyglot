// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.util;

import com.google.common.primitives.Primitives;
import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;
import dev.averagewebdev.ccpolyglot.api.scripting.Wraps;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.nio.ByteBuffer;
import java.util.*;

/**
 * A union type: a sealed interface whose permitted records are the variants. A {@link Wraps} record is made from a
 * bare value of its one component's type, any other record from a map. The value's neutral type picks the variant;
 * where two variants take a type, the one taking fewer types wins (a {@code String} variant before a
 * {@code ByteBuffer} one, which also takes strings). Used for union parameters and union components of records.
 */
public final class ScriptUnion {
    /** Every neutral type: what an {@link Object} or {@link ScriptValue} takes. */
    public static final Set<ScriptValue.Type> ANY = Collections.unmodifiableSet(EnumSet.allOf(ScriptValue.Type.class));

    private record Variant(Class<?> type, boolean wraps, Set<ScriptValue.Type> shape, Constructor<?> constructor,
                           @Nullable Constraints constraints) {
    }

    private static final ClassValue<ScriptUnion> CACHE = new ClassValue<>() {
        @Override
        protected ScriptUnion computeValue(Class<?> type) {
            return create(type);
        }
    };

    private final Class<?> type;
    private final Map<ScriptValue.Type, Variant> byType;
    private final Set<ScriptValue.Type> shape;

    private ScriptUnion(Class<?> type, Map<ScriptValue.Type, Variant> byType) {
        this.type = type;
        this.byType = byType;
        shape = Collections.unmodifiableSet(EnumSet.copyOf(byType.keySet()));
    }

    /** Whether {@code type} is a union: a sealed interface (the value model's own {@link ScriptValue} is not one). */
    public static boolean isUnion(Class<?> type) {
        return type.isSealed() && type.isInterface() && type != ScriptValue.class;
    }

    /**
     * The union {@code type}.
     *
     * @throws IllegalArgumentException If it is not a sealed interface of records, or two variants take the same types.
     */
    public static ScriptUnion of(Class<?> type) {
        return CACHE.get(type);
    }

    private static ScriptUnion create(Class<?> type) {
        if (!isUnion(type)) throw new IllegalArgumentException(type + " is not a sealed interface");
        var byType = new EnumMap<ScriptValue.Type, Variant>(ScriptValue.Type.class);
        for (var permitted : type.getPermittedSubclasses()) {
            if (!permitted.isRecord()) throw new IllegalArgumentException(permitted + " in union " + type.getName() + " is not a record");
            var components = permitted.getRecordComponents();
            var wraps = permitted.isAnnotationPresent(Wraps.class);
            Set<ScriptValue.Type> shape;
            Constructor<?> constructor;
            Constraints constraints = null;
            try {
                if (wraps) {
                    if (components.length != 1) throw new IllegalArgumentException("@Wraps record " + permitted + " must have one component");
                    shape = shapeOf(components[0].getType());
                    constructor = permitted.getDeclaredConstructor(components[0].getType());
                    constraints = Constraints.of(components[0]);
                } else {
                    shape = EnumSet.of(ScriptValue.Type.MAP);
                    constructor = permitted.getDeclaredConstructor(Arrays.stream(components).map(c -> c.getType()).toArray(Class[]::new));
                }
            } catch (NoSuchMethodException e) {
                throw new IllegalArgumentException("No canonical constructor for " + permitted, e);
            }
            constructor.setAccessible(true);
            var variant = new Variant(permitted, wraps, shape, constructor, constraints);
            for (var accepted : shape) {
                var other = byType.get(accepted);
                if (other == null || other.shape().size() > shape.size()) {
                    byType.put(accepted, variant);
                } else if (other.shape().size() == shape.size()) {
                    throw new IllegalArgumentException("Union " + type.getName() + ": " + other.type().getSimpleName() +
                        " and " + permitted.getSimpleName() + " both take " + accepted.displayName());
                }
            }
        }
        return new ScriptUnion(type, byType);
    }

    /** The types the union takes. */
    public Set<ScriptValue.Type> shape() {
        return shape;
    }

    /** The neutral types a {@link Wraps} component (or a rest element) is read from. */
    public static Set<ScriptValue.Type> shapeOf(Class<?> type) {
        type = Primitives.wrap(type);
        if (type == ByteBuffer.class) return EnumSet.of(ScriptValue.Type.BYTES, ScriptValue.Type.STRING);
        if (type == Object.class || type == ScriptValue.class) return ANY;
        return EnumSet.of(ScriptUtil.expectedType(type));
    }

    /**
     * Make the variant for {@code raw}, a value of the neutral type {@code actual} (not {@code NOTHING}).
     *
     * @param raw    The value, as {@link dev.averagewebdev.ccpolyglot.api.scripting.IArguments#get} gives it.
     * @param actual Its neutral type.
     * @param at     Where it is, for errors.
     * @return The record of the variant.
     * @throws ScriptException If no variant takes the value, or it breaks a constraint.
     */
    public Object convert(@Nullable Object raw, ScriptValue.Type actual, ArgumentError.Position at) throws ScriptException {
        var variant = byType.get(actual);
        if (variant == null) throw ArgumentError.type(at, shape, actual);
        if (!variant.wraps()) return ScriptUtil.toRecord((Map<?, ?>) Objects.requireNonNull(raw), variant.type(), at);

        if (variant.constraints() != null) variant.constraints().check(at, raw);
        var component = variant.constructor().getParameterTypes()[0];
        try {
            return variant.constructor().newInstance(convertComponent(raw, component));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot construct " + variant.type().getName() + " of union " + type.getName(), e);
        }
    }

    private static @Nullable Object convertComponent(@Nullable Object raw, Class<?> target) {
        var wrapped = Primitives.wrap(target);
        if (raw instanceof Number number) {
            if (wrapped == Integer.class) return (int) number.longValue();
            if (wrapped == Long.class) return number.longValue();
            if (wrapped == Double.class) return number.doubleValue();
        }
        if (wrapped == ByteBuffer.class && raw instanceof String string) return ScriptValues.encode(string);
        return raw;
    }
}
