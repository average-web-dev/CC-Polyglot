// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.util;

import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.constraint.*;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.AnnotatedElement;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The constraint annotations ({@link Range}, {@link IntegerValued}, {@link OneOf}, {@link NonEmpty},
 * {@link MaxLength}) of a parameter or record component, checked against its value before conversion.
 */
public final class Constraints {
    private final double min;
    private final double max;
    private final boolean integer;
    private final String @Nullable [] oneOf;
    private final boolean ignoreCase;
    private final boolean nonEmpty;
    private final int maxLength;

    private Constraints(double min, double max, boolean integer, String @Nullable [] oneOf, boolean ignoreCase, boolean nonEmpty, int maxLength) {
        this.min = min;
        this.max = max;
        this.integer = integer;
        this.oneOf = oneOf;
        this.ignoreCase = ignoreCase;
        this.nonEmpty = nonEmpty;
        this.maxLength = maxLength;
    }

    /** The constraints of {@code element}, or {@code null} if it has none. */
    public static @Nullable Constraints of(AnnotatedElement element) {
        var range = element.getAnnotation(Range.class);
        var integer = element.isAnnotationPresent(IntegerValued.class);
        var oneOf = element.getAnnotation(OneOf.class);
        var nonEmpty = element.isAnnotationPresent(NonEmpty.class);
        var maxLength = element.getAnnotation(MaxLength.class);
        if (range == null && !integer && oneOf == null && !nonEmpty && maxLength == null) return null;
        return new Constraints(
            range == null ? Double.NEGATIVE_INFINITY : range.min(), range == null ? Double.POSITIVE_INFINITY : range.max(),
            integer, oneOf == null ? null : oneOf.value(), oneOf != null && oneOf.ignoreCase(), nonEmpty,
            maxLength == null ? -1 : maxLength.value()
        );
    }

    /** Whether a number must be checked before it is converted to an {@code int} or {@code long}. */
    public boolean numeric() {
        return integer || min != Double.NEGATIVE_INFINITY || max != Double.POSITIVE_INFINITY;
    }

    /** The values {@link OneOf} allows, or {@code null}. */
    public String @Nullable [] oneOf() {
        return oneOf;
    }

    /**
     * Check a value (an {@link Optional}'s content; nothing for {@code null} or an empty one).
     *
     * @throws ScriptException If the value breaks a constraint.
     */
    public void check(ArgumentError.Position at, @Nullable Object value) throws ScriptException {
        if (value instanceof Optional<?> optional) value = optional.orElse(null);
        switch (value) {
            case null -> {
            }
            case Number number -> {
                var d = number.doubleValue();
                if (integer && (d != Math.rint(d) || Double.isInfinite(d))) throw ArgumentError.range(at, min, max, true);
                if (d < min || d > max || (Double.isNaN(d) && (integer || min != Double.NEGATIVE_INFINITY || max != Double.POSITIVE_INFINITY))) {
                    throw ArgumentError.range(at, min, max, false);
                }
            }
            case String string -> {
                var oneOf = this.oneOf;
                if (oneOf != null && !contains(oneOf, string)) {
                    throw ArgumentError.value(at, "must be one of: " + Arrays.stream(oneOf).map(v -> "'" + v + "'").collect(Collectors.joining(", ")));
                }
                if (nonEmpty && string.isEmpty()) throw ArgumentError.value(at, "must be a non-empty string");
                if (maxLength >= 0 && string.length() > maxLength) {
                    throw ArgumentError.value(at, "must be at most " + maxLength + " characters long");
                }
            }
            case Collection<?> list -> {
                if (nonEmpty && list.isEmpty()) throw ArgumentError.value(at, "must not be empty");
                if (maxLength >= 0 && list.size() > maxLength) throw ArgumentError.value(at, "must have at most " + maxLength + " items");
            }
            case ByteBuffer bytes -> {
                if (nonEmpty && !bytes.hasRemaining()) throw ArgumentError.value(at, "must not be empty");
                if (maxLength >= 0 && bytes.remaining() > maxLength) throw ArgumentError.value(at, "must be at most " + maxLength + " bytes long");
            }
            default -> {
            }
        }
    }

    private boolean contains(String[] oneOf, String value) {
        for (var allowed : oneOf) {
            if (ignoreCase ? allowed.toLowerCase(Locale.ROOT).equals(value.toLowerCase(Locale.ROOT)) : allowed.equals(value)) return true;
        }
        return false;
    }
}
