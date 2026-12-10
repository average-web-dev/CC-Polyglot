// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.machine;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.ServiceLoader;

/** The languages installed with the mod, found once with {@link ServiceLoader}. */
public final class LanguageProviders {
    private static @Nullable List<LanguageProvider> installed;

    private LanguageProviders() {
    }

    /**
     * The installed languages, sorted by id. They are loaded with {@link LanguageProvider}'s own class loader (so that
     * they are found on every mod loader) and checked as {@link LanguageRegistry} checks them.
     *
     * @return The installed languages.
     * @throws IllegalStateException If two languages share an id, an extension or a name, or one is malformed.
     */
    public static synchronized List<LanguageProvider> installed() {
        var providers = installed;
        if (providers == null) {
            providers = ServiceLoader.load(LanguageProvider.class, LanguageProvider.class.getClassLoader()).stream()
                .map(ServiceLoader.Provider::get)
                .sorted(Comparator.comparing(LanguageProvider::id))
                .toList();
            LanguageRegistry.check(providers);
            installed = providers;
        }
        return providers;
    }
}
