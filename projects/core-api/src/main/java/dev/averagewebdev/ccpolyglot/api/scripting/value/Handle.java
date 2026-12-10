// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import java.util.Objects;

/**
 * A reference to a Java object with script methods (a file handle, a TTY, …): a binding shows it as an object of its
 * language with those methods. Compared by identity of the target.
 */
public final class Handle implements ScriptValue {
    private final Object target;

    private Handle(Object target) {
        this.target = target;
    }

    public static Handle of(Object target) {
        return new Handle(Objects.requireNonNull(target, "target"));
    }

    public Object target() {
        return target;
    }

    @Override
    public Type type() {
        return Type.OBJECT;
    }

    @Override
    public Object toJava() {
        return target;
    }

    @Override
    public boolean equals(Object other) {
        return this == other || other instanceof Handle that && target == that.target;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(target);
    }

    @Override
    public String toString() {
        return "Handle[" + target.getClass().getSimpleName() + "]";
    }
}
