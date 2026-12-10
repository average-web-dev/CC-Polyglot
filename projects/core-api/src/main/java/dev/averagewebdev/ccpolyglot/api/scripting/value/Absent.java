// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

/** No value: JS's {@code undefined} and {@code null}, Lua's {@code nil}. */
public enum Absent implements ScriptValue {
    INSTANCE;

    @Override
    public Type type() {
        return Type.NOTHING;
    }

    @Override
    public @org.jspecify.annotations.Nullable Object toJava() {
        return null;
    }
}
