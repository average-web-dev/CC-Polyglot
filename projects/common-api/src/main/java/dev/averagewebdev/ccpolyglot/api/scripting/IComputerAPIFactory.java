// SPDX-FileCopyrightText: 2017 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.api.scripting;

import dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI;
import org.jspecify.annotations.Nullable;

/**
 * Construct an {@link IComputerAPI} for a computer.
 *
 * @see IComputerAPI
 * @see CCPolyglotAPI#registerAPIFactory(IComputerAPIFactory)
 */
@FunctionalInterface
public interface IComputerAPIFactory {
    /**
     * Create a new API instance for a given computer.
     *
     * @param computer The computer this API is for.
     * @return The created API, or {@code null} if one should not be injected.
     */
    @Nullable
    IComputerAPI create(IComputerSystem computer);
}
