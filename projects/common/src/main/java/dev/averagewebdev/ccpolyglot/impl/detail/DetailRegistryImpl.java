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
import java.util.function.Function;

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
    private final Function<T, B> basic;
    private final Function<T, D> full;

    public DetailRegistryImpl(Function<T, B> basic, Function<T, D> full) {
        this.basic = basic;
        this.full = full;
    }

    @Override
    public synchronized void addProvider(DetailProvider<? super T> provider) {
        Objects.requireNonNull(provider, "provider cannot be null");
        if (!providers.contains(provider)) providers.add(provider);
    }

    @Override
<<<<<<< HEAD
    public Detail<B> getBasicDetails(T object) {
        Objects.requireNonNull(object, "object cannot be null");
        return new Detail<>(basic.apply(object));
    }

    @Override
    public Detail<D> getDetails(T object) {
        Objects.requireNonNull(object, "object cannot be null");

        var details = new Detail<>(full.apply(object));
        for (var provider : providers) provider.provideDetails(details, object);
        return details;
=======
    public Map<String, Object> getBasicDetails(HolderLookup.Provider registries, T object) {
        Objects.requireNonNull(object, "object cannot be null");

        Map<String, Object> map = new HashMap<>(4);
        basic.provideDetails(map, registries, object);
        return map;
    }

    @Override
    public Map<String, Object> getDetails(HolderLookup.Provider registries, T object) {
        Objects.requireNonNull(object, "object cannot be null");

        Map<String, Object> map = new HashMap<>();
        for (var provider : providers) provider.provideDetails(map, registries, object);
        return map;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
    }
}
