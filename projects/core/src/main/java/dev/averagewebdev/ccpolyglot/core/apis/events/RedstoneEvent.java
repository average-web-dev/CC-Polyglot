// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.apis.events;

import dev.averagewebdev.ccpolyglot.api.scripting.Event;

/** Fired when the redstone state on one of the computer's sides changes. */
@Event("redstone")
public record RedstoneEvent(String side, int strength) {
}
