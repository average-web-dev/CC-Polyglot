// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.constraint;

import java.lang.annotation.*;

/**
 * A string that must be one of the given values (an {@link
 * dev.averagewebdev.ccpolyglot.api.scripting.ScriptError.Kind#ARGUMENT_VALUE} error otherwise).
 * <p>
 * On a {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction} parameter (for an {@link java.util.Optional},
 * its value), or on a component of a record taken as an argument.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
public @interface OneOf {
    /** The allowed values. */
    String[] value();

    /** Compare without regard to case; the value is passed on as given. */
    boolean ignoreCase() default false;
}
