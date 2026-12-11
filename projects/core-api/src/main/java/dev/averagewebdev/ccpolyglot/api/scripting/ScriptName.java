// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The names of a {@link ScriptFunction} in one language, instead of its canonical name and aliases
 * ({@link ScriptFunction#names()}). Only for a language whose convention the canonical (camelCase) name does not fit.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({})
public @interface ScriptName {
    /**
     * The language's id, as its provider registers it ({@code "js"}, {@code "lua"}).
     *
     * @return The language id.
     */
    String language();

    /**
     * The function's names in that language: the first is its name, the others aliases.
     *
     * @return The names.
     */
    String[] value();
}
