// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

/**
 * An integral number that fits in a {@code long}. {@link ScriptValue#number(double)} makes every integral number an
 * {@code Int}, so equal numbers are equal values.
 *
 * @param value The number.
 */
public record Int(long value) implements ScriptValue {
    private static final int CACHE_LOW = -128;
    private static final Int[] CACHE = new Int[1024 - CACHE_LOW];

    static {
        for (var i = 0; i < CACHE.length; i++) CACHE[i] = new Int(i + CACHE_LOW);
    }

    public static Int of(long value) {
        return value >= CACHE_LOW && value < CACHE_LOW + CACHE.length ? CACHE[(int) value - CACHE_LOW] : new Int(value);
    }

    @Override
    public Type type() {
        return Type.NUMBER;
    }

    @Override
    public Long toJava() {
        return value;
    }
}
