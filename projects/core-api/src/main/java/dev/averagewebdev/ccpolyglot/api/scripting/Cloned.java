// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;

import java.lang.annotation.*;

/**
 * A {@link ScriptValue} parameter that receives a structured clone of its argument, for a value that is kept or handed
 * to another process (a kernel message, a child's start data). Unlike a plain {@code ScriptValue} parameter, a
 * function, symbol or other value that cannot be cloned anywhere in it fails the call (a {@code DataCloneError} in
 * JavaScript) instead of being dropped, and a property holding {@code null} is kept. Objects with script methods (a
 * TTY, a pipe) are {@link dev.averagewebdev.ccpolyglot.api.scripting.value.Handle}s in both.
 * <p>
 * Only meaningful on a parameter of type {@link ScriptValue} (not on varargs).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.PARAMETER)
public @interface Cloned {
}
