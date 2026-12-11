// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.constraint;

import java.lang.annotation.*;

/**
 * A finite number within {@code [min, max]} (both inclusive); without bounds, any finite number (not {@code NaN} or
 * an infinity). Out of range is an {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptError.Kind#ARGUMENT_RANGE}
 * error.
 * <p>
 * On a {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction} parameter (for an {@link java.util.Optional},
 * its value), or on a component of a record taken as an argument.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
public @interface Range {
    /** The smallest allowed value. */
    double min() default Double.NEGATIVE_INFINITY;

    /** The largest allowed value. */
    double max() default Double.POSITIVE_INFINITY;
}
