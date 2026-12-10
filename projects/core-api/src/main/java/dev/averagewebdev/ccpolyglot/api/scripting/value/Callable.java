// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import dev.averagewebdev.ccpolyglot.api.scripting.IFunction;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * A function: a Java {@link IFunction}, or a function of a guest language, which only the binding (and the process)
 * that made it can call. Compared by identity of the target.
 */
public final class Callable implements ScriptValue {
    private final Object target;

    private Callable(Object target) {
        this.target = target;
    }

    public static Callable of(IFunction function) {
        return new Callable(function);
    }

    /** A guest function: {@code target} is the binding's own opaque reference to it. */
    public static Callable guest(Object target) {
        return new Callable(Objects.requireNonNull(target, "target"));
    }

    /** The Java function, or {@code null} for a guest function. */
    public @Nullable IFunction function() {
        return target instanceof IFunction function ? function : null;
    }

    public Object target() {
        return target;
    }

    @Override
    public Type type() {
        return Type.FUNCTION;
    }

    @Override
    public Object toJava() {
        return target;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Callable that && target == that.target;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(target);
    }

    @Override
    public String toString() {
        return "Callable";
    }
}
