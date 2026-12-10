// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.value;

/**
 * A number that is not an {@link Int}: fractional, too large for a {@code long}, NaN, infinite or {@code -0.0}. Make
 * numbers with {@link ScriptValue#number(double)}, which picks {@link Int} for integral ones.
 *
 * @param value The number.
 */
@SuppressWarnings("JavaLangClash") // The name of the decided hierarchy; use it qualified where it clashes.
public record Float(double value) implements ScriptValue {
    @Override
    public Type type() {
        return Type.NUMBER;
    }

    @Override
    public Double toJava() {
        return value;
    }
}
