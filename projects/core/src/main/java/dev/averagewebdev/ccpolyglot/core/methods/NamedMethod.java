// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.methods;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptFunction;
import dev.averagewebdev.ccpolyglot.api.scripting.MethodResult;
import dev.averagewebdev.ccpolyglot.api.peripheral.GenericPeripheral;
import dev.averagewebdev.ccpolyglot.api.peripheral.PeripheralType;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A method generated from a {@link ScriptFunction}.
 *
 * @param name        The name of this method.
 * @param method      The underlying method implementation.
 * @param nonYielding If this method is guaranteed to never yield, and will always return a
 *                    {@linkplain MethodResult#of(Object...) basic result}.
 * @param genericType The peripheral type of this method. This is only set if this is a method on a
 *                    {@link GenericPeripheral}.
 * @param languages   The method's names in particular languages ({@link ScriptFunction#names()}), by language id,
 *                    which replace {@link #name()} and the other aliases there.
 * @param cloned      The positions of the arguments a binding converts as a structured clone
 *                    ({@link dev.averagewebdev.ccpolyglot.api.scripting.Cloned}), counted from 0.
 * @param bytes       The positions of the arguments that are bytes ({@link java.nio.ByteBuffer}) in every overload,
 *                    counted from 0: a binding whose strings are bytes (Lua) passes them as binary data there.
 * @param <T>         The type of method, either a {@link ApiMethod} or {@link PeripheralMethod}.
 */
public record NamedMethod<T>(
    String name, T method, boolean nonYielding, @Nullable PeripheralType genericType, Map<String, List<String>> languages,
    Set<Integer> cloned, Set<Integer> bytes
) {
    public NamedMethod {
        languages = Map.copyOf(languages);
        cloned = Set.copyOf(cloned);
        bytes = Set.copyOf(bytes);
    }

    public NamedMethod(
        String name, T method, boolean nonYielding, @Nullable PeripheralType genericType, Map<String, List<String>> languages,
        Set<Integer> cloned
    ) {
        this(name, method, nonYielding, genericType, languages, cloned, Set.of());
    }

    public NamedMethod(String name, T method, boolean nonYielding, @Nullable PeripheralType genericType, Map<String, List<String>> languages) {
        this(name, method, nonYielding, genericType, languages, Set.of());
    }

    public NamedMethod(String name, T method, boolean nonYielding, @Nullable PeripheralType genericType) {
        this(name, method, nonYielding, genericType, Map.of());
    }

    /**
     * The names of this method in {@code language}, or {@code null} if it uses the canonical name and aliases there.
     *
     * @param language The language id.
     * @return The names, or {@code null}.
     */
    public @Nullable List<String> namesIn(String language) {
        return languages.get(language);
    }
}
