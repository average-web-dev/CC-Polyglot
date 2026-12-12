// SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl;

import dev.averagewebdev.ccpolyglot.api.scripting.GenericSource;
import dev.averagewebdev.ccpolyglot.core.asm.GenericMethod;
import dev.averagewebdev.ccpolyglot.shared.config.ConfigSpec;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * The global registry for {@link GenericSource}s.
 *
 * @see dev.averagewebdev.ccpolyglot.core.ComputerContext.Builder#genericMethods(Collection)
 * @see dev.averagewebdev.ccpolyglot.api.CCPolyglotAPI#registerGenericSource(GenericSource)
 */
public final class GenericSources {
    private GenericSources() {
    }

    private static final Collection<Function<MinecraftServer, GenericSource>> sources = new ArrayList<>();

    static synchronized void register(Function<MinecraftServer, GenericSource> source) {
        Objects.requireNonNull(source, "provider cannot be null");
        sources.add(source);
    }

    public static Collection<GenericMethod> getAllMethods(MinecraftServer server) {
        var disabledMethods = Set.copyOf(ConfigSpec.disabledGenericMethods.get());
        return sources.stream()
            .map(x -> x.apply(server))
            .filter(x -> !disabledMethods.contains(x.id()))
            .flatMap(GenericMethod::getMethods)
            .filter(x -> !disabledMethods.contains(x.id()))
            .toList();
    }
}
