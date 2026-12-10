// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import java.lang.annotation.*;

/**
 * A variant of a union parameter (a sealed interface whose permitted records are the variants) made from a bare value:
 * the record has exactly one component, and an argument of that component's type becomes the record. Other records
 * of the union are made from an object (a map), reading their components by name.
 * <pre>{@code
 * public sealed interface ReadOptions permits Encoding, ReadFileOptions {}
 * @Wraps public record Encoding(String name) implements ReadOptions {}         // "utf8"
 * @ScriptOptions public record ReadFileOptions(@Nullable String encoding) implements ReadOptions {} // { encoding }
 * }</pre>
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Wraps {
}
