// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccrhino.impl;

import dev.averagewebdev.ccrhino.api.scripting.GenericSource;
import dev.averagewebdev.ccrhino.core.asm.GenericMethod;
import dev.averagewebdev.ccrhino.shared.config.ConfigSpec;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * The global registry for {@link GenericSource}s.
 *
 * @see dev.averagewebdev.ccrhino.core.ComputerContext.Builder#genericMethods(Collection)
 * @see dev.averagewebdev.ccrhino.api.CCRhinoAPI#registerGenericSource(GenericSource)
 */
public final class GenericSources {
    private GenericSources() {
    }

    private static final Collection<GenericSource> sources = new LinkedHashSet<>();

    static synchronized void register(GenericSource source) {
        Objects.requireNonNull(source, "provider cannot be null");
        sources.add(source);
    }

    public static Collection<GenericMethod> getAllMethods() {
        var disabledMethods = Set.copyOf(ConfigSpec.disabledGenericMethods.get());
        return sources.stream()
            .filter(x -> !disabledMethods.contains(x.id()))
            .flatMap(GenericMethod::getMethods)
            .filter(x -> !disabledMethods.contains(x.id()))
            .toList();
    }
}
