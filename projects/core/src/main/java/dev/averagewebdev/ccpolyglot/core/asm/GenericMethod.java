// SPDX-FileCopyrightText: 2021 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import com.google.common.reflect.TypeToken;
import dev.averagewebdev.ccpolyglot.api.scripting.GenericSource;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.peripheral.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralType;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * A generic method is a method belonging to a {@link GenericSource} with a known target.
 */
public final class GenericMethod {
    private static final Logger LOG = LoggerFactory.getLogger(GenericMethod.class);

    final GenericSource source;
    final Method method;
    final ScriptFunction annotation;
    final Class<?> target;
    final @Nullable PeripheralType peripheralType;

    private GenericMethod(GenericSource source, Method method, ScriptFunction annotation, Class<?> target, @Nullable PeripheralType peripheralType) {
        this.source = source;
        this.method = method;
        this.annotation = annotation;
        this.target = target;
        this.peripheralType = peripheralType;
    }

    public String id() {
        return source.id() + "#" + name();
    }

    public String name() {
        return method.getName();
    }

    /**
     * Find all public static methods annotated with {@link ScriptFunction} which belong to a {@link GenericSource}.
     *
     * @param source The given generic source.
     * @return All available generic methods.
     */
    public static Stream<GenericMethod> getMethods(GenericSource source) {
        Class<?> klass = source.getClass();
        var type = source instanceof GenericPeripheral generic ? generic.getType() : null;
        var typeToken = TypeToken.of(klass);

        return Arrays.stream(klass.getMethods())
            .map(method -> {
                var annotation = method.getAnnotation(ScriptFunction.class);
                if (annotation == null) return null;

                var types = method.getGenericParameterTypes();
                if (types.length == 0) {
                    LOG.error("GenericSource method {}.{} has no parameters.", method.getDeclaringClass(), method.getName());
                    return null;
                }

                var targetType = typeToken.resolveType(types[0]).getType();
                var target = Reflect.getRawType(method, targetType, false);
                if (target == null) return null;

                return new GenericMethod(source, method, annotation, target, type);
            })
            .filter(Objects::nonNull);
    }
}
