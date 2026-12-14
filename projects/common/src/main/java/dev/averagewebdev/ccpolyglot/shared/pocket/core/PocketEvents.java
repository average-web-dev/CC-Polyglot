// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.pocket.core;

import dev.averagewebdev.ccpolyglot.api.scripting.Event;

/**
 * Declarations of the events queued on pocket computers (see {@code PeripheralEvents}).
 */
public final class PocketEvents {
    private PocketEvents() {
    }

    /**
     * The player holding the pocket computer pressed one of the "Pocket Action" keys, and a process registered that
     * action ({@code pocket.registerAction}).
     *
     * @param action The action, from 1 to 4.
     * @param label  The label of the registration it went to.
     */
    @Event("pocket_action")
    public record PocketAction(int action, String label) {
    }
}
