// SPDX-FileCopyrightText: 2018 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import dev.averagewebdev.ccpolyglot.api.scripting.IComputerAPIFactory;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;

/**
 * The global factory for {@link IComputerAPIFactory}s.
 *
 * @see dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI#registerAPIFactory(IComputerAPIFactory)
 */
public final class ApiFactories {
    private ApiFactories() {
    }

    private static final Collection<IComputerAPIFactory> factories = new LinkedHashSet<>();

    static synchronized void register(IComputerAPIFactory factory) {
        Objects.requireNonNull(factory, "provider cannot be null");
        factories.add(factory);
    }

    public static Collection<IComputerAPIFactory> getAll() {
        return Collections.unmodifiableCollection(factories);
    }
}
