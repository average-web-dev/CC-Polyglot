// SPDX-FileCopyrightText: 2019 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.computer;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPI;
import org.jspecify.annotations.Nullable;

/**
 * A wrapper for {@link IComputerAPI}s which provides an optional shutdown hook to clean up resources.
 *
 * @param api       The original API.
 * @param lifecycle The optional lifecycle hooks for this API.
 */
record ApiWrapper(IComputerAPI api, @Nullable ApiLifecycle lifecycle) {
    public void startup() {
        if (lifecycle != null) lifecycle.startup();
        api.startup();
    }

    public void update() {
        api.update();
    }

    public void shutdown() {
        api.shutdown();
        if (lifecycle != null) lifecycle.shutdown();
    }
}
