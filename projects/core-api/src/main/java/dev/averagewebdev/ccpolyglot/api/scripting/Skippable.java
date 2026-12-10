// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import java.lang.annotation.*;
import java.util.Optional;

/**
 * An optional parameter that may be left out in the middle of the arguments, as in Node's
 * {@code write(data[, encoding], callback)}: when the argument at its position does not fit its type but fits the
 * next parameter, this parameter is absent and the arguments move on to the next one. The parameter must be an
 * {@link Optional}. A plain {@link Optional} parameter without this annotation is positional.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface Skippable {
}
