// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting.constraint;

import java.lang.annotation.*;

/**
 * A string or list that must not be empty (an {@link
 * dev.averagewebdev.ccpolyglot.api.scripting.ScriptError.Kind#ARGUMENT_VALUE} error otherwise).
 * <p>
 * On a {@link dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction} parameter (for an {@link java.util.Optional},
 * its value), or on a component of a record taken as an argument.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
public @interface NonEmpty {
}
