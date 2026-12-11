// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

import java.util.Objects;

/**
 * A string.
 *
 * @param value The string.
 */
public record Text(String value) implements ScriptValue {
    public static final Text EMPTY = new Text("");

    public Text {
        Objects.requireNonNull(value, "value");
    }

    public static Text of(String value) {
        return value.isEmpty() ? EMPTY : new Text(value);
    }

    @Override
    public Type type() {
        return Type.STRING;
    }

    @Override
    public String toJava() {
        return value;
    }
}
