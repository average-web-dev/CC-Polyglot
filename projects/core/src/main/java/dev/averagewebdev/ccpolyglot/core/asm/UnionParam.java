// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import com.google.common.primitives.Primitives;
import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptValues;
import dev.averagewebdev.ccpolyglot.api.scripting.Wraps;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.util.Constraints;
import dev.averagewebdev.ccpolyglot.core.util.ScriptUtil;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Constructor;
import java.nio.ByteBuffer;
import java.util.*;

/**
 * A union parameter: a sealed interface whose permitted records are the variants. A {@link Wraps} record is made from
 * a bare value of its one component's type, any other record from a map. The argument's neutral type picks the
 * variant; where two variants take a type, the one taking fewer types wins (a {@code String} variant before a
 * {@code ByteBuffer} one, which also takes strings).
 */
final class UnionParam {
    private record Variant(Class<?> type, boolean wraps, Set<ScriptValue.Type> shape, Constructor<?> constructor,
                           @Nullable Constraints constraints) {
    }

    private final Class<?> type;
    private final Map<ScriptValue.Type, Variant> byType;
    private final Set<ScriptValue.Type> shape;

    private UnionParam(Class<?> type, Map<ScriptValue.Type, Variant> byType) {
        this.type = type;
        this.byType = byType;
        shape = Collections.unmodifiableSet(EnumSet.copyOf(byType.keySet()));
    }

    /** The types the union takes. */
    Set<ScriptValue.Type> shape() {
        return shape;
    }

    /**
     * Describe the union {@code type}.
     *
     * @throws IllegalArgumentException If it is not a sealed interface of records, or two variants take the same types.
     */
    static UnionParam of(Class<?> type) {
        if (!type.isSealed() || !type.isInterface()) throw new IllegalArgumentException(type + " is not a sealed interface");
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
        return new UnionParam(type, byType);
    }

    /** The neutral types a {@link Wraps} component (or a rest element) is read from. */
    static Set<ScriptValue.Type> shapeOf(Class<?> type) {
        type = Primitives.wrap(type);
        if (type == ByteBuffer.class) return EnumSet.of(ScriptValue.Type.BYTES, ScriptValue.Type.STRING);
        if (type == Object.class || type == ScriptValue.class) return Signature.ANY;
        return EnumSet.of(ScriptUtil.expectedType(type));
    }

    /** Read the union argument at {@code index}. */
    Object get(IArguments args, int index, Signature.Param param) throws ScriptException {
        var value = load(args, index, param);
        if (value == null) throw ArgumentError.type(param.at(args), shape, ScriptValue.Type.NOTHING);
        return value;
    }

    /** Read an optional union argument: absent is empty. */
    Optional<?> opt(IArguments args, int index, Signature.Param param) throws ScriptException {
        return Optional.ofNullable(load(args, index, param));
    }

    private @Nullable Object load(IArguments args, int index, Signature.Param param) throws ScriptException {
        var actual = args.typeOf(index);
        if (actual == ScriptValue.Type.NOTHING) return null;
        var variant = byType.get(actual);
        var at = param.at(args);
        if (variant == null) throw ArgumentError.type(at, shape, actual);
        var raw = args.get(index);
        if (!variant.wraps()) return ScriptUtil.toRecord((Map<?, ?>) Objects.requireNonNull(raw), variant.type(), at);

        if (variant.constraints() != null) variant.constraints().check(at, raw);
        var component = variant.constructor().getParameterTypes()[0];
        try {
            return variant.constructor().newInstance(convert(raw, component));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot construct " + variant.type().getName() + " of union " + type.getName(), e);
        }
    }

    private static @Nullable Object convert(@Nullable Object raw, Class<?> target) {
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
