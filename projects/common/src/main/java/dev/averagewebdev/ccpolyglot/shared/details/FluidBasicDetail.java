// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.scripting.OpenFields;

/**
 * Basic information about a fluid, as fluid storage {@code tanks()} returns it.
 *
 * @param name   The fluid id, e.g. {@code "minecraft:water"}.
 * @param amount The amount of fluid, in millibuckets.
 * @cc.open Other mods' detail providers may add fields (here only through the full details).
 * @cc-r.interface
 */
@OpenFields
public record FluidBasicDetail(String name, long amount) {
}
