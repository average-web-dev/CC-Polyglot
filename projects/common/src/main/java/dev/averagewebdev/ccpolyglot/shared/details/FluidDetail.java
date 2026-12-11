// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.details;

import dev.averagewebdev.ccpolyglot.api.scripting.OpenFields;

import java.util.Set;

/**
 * Full information about a fluid.
 *
 * @param name   The fluid id, e.g. {@code "minecraft:water"}.
 * @param amount The amount of fluid, in millibuckets.
 * @param tags   Every tag id the fluid has.
 * @cc.open Other mods' detail providers add their own fields.
 * @cc-r.interface
 */
@OpenFields
public record FluidDetail(String name, long amount, Set<String> tags) {
}
