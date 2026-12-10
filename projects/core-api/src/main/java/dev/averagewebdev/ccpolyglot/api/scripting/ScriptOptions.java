// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import org.jspecify.annotations.Nullable;

import java.lang.annotation.*;

/**
 * A record used as an options object: every {@link Nullable @Nullable} component may be left out (as for any record
 * parameter), and the generated types mark those components optional.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface ScriptOptions {
}
