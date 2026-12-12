// SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.impl.detail;

import dev.averagewebdev.ccpolyglot.api.detail.Detail;
import dev.averagewebdev.ccpolyglot.api.detail.DetailProvider;
import dev.averagewebdev.ccpolyglot.api.detail.DetailRegistry;
import net.minecraft.core.HolderLookup;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;
import java.util.function.BiFunction;

/**
 * Concrete implementation of {@link DetailRegistry}: our own fields come from a record, other mods' providers add
 * theirs to the {@link Detail}.
 *
 * @param <T> The type of object that this registry provides details for.
 * @param <B> The record of the basic details.
 * @param <D> The record of the full details.
 */
public class DetailRegistryImpl<T, B extends Record, D extends Record> implements DetailRegistry<T> {
    private final Collection<DetailProvider<? super T>> providers = new ArrayList<>();
    private final BiFunction<HolderLookup.Provider, T, B> basic;
    private final BiFunction<HolderLookup.Provider, T, D> full;

    public DetailRegistryImpl(BiFunction<HolderLookup.Provider, T, B> basic, BiFunction<HolderLookup.Provider, T, D> full) {
        this.basic = basic;
        this.full = full;
    }

    @Override
    public synchronized void addProvider(DetailProvider<? super T> provider) {
        Objects.requireNonNull(provider, "provider cannot be null");
        if (!providers.contains(provider)) providers.add(provider);
    }

    @Override
    public Detail<B> getBasicDetails(HolderLookup.Provider registries, T object) {
        Objects.requireNonNull(object, "object cannot be null");
        return new Detail<>(basic.apply(registries, object));
    }

    @Override
    public Detail<D> getDetails(HolderLookup.Provider registries, T object) {
        Objects.requireNonNull(object, "object cannot be null");

        var details = new Detail<>(full.apply(registries, object));
        for (var provider : providers) provider.provideDetails(details, registries, object);
        return details;
    }
}
