// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.constraint;

import java.lang.annotation.*;

/**
 * A number that must be an integer: {@code 1.5} is an {@link
 * dev.averagewebdev.ccpolyglot.api.scripting.ScriptError.Kind#ARGUMENT_RANGE} error instead of being cut to {@code 1}
 * (an {@code int} or {@code long} parameter without this annotation truncates).
 * <p>
 * On a {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction} parameter (for an {@link java.util.Optional},
 * its value), or on a component of a record taken as an argument.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
public @interface IntegerValued {
}
