// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.kernel;

import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;

/**
 * A message between processes ({@link Kernel#send}): who sent it, and what. The value is immutable, so the receiver
 * shares it with the sender.
 */
public record Message(int from, ScriptValue data) {
}
