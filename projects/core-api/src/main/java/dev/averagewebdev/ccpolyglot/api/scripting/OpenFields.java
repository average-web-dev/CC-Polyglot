// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import java.lang.annotation.*;

/**
 * A record whose object may have more fields than its components: the fields other mods add to details. The
 * TypeScript declarations give its interface an index signature ({@code [field: string]: unknown}), and a component
 * that is {@code null} is left out of the object rather than set to {@code null}.
 * <p>
 * The values are built as a {@code Detail} (in the common API) from the record and the added fields. Give the reason
 * with {@code @cc.open} in the record's Javadoc.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface OpenFields {
}
