// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import javax.lang.model.element.Element;

/**
 * A parameter of a declared signature.
 *
 * @param javaName  The Java parameter name (what {@code @cc-r.param} / {@code @cc-r.hide} overrides name).
 * @param name      The name a script sees ({@code fooArg} → {@code foo}).
 * @param type      What it accepts: for an optional parameter the value's type, for a rest parameter an element's.
 * @param optional  May be left out at the end or passed as absent ({@code Optional<T>}).
 * @param skippable May also be left out in the middle ({@code @Skippable}).
 * @param rest      The rest of the arguments (Java varargs, or a raw {@code IArguments}).
 * @param origin    The Java parameter, for diagnostics.
 */
public record ParamDef(
    String javaName, String name, Type type, boolean optional, boolean skippable, boolean rest, Element origin
) {
}
