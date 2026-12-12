// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.util;

<<<<<<< HEAD
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import net.minecraft.ResourceLocationException;
=======
import dev.averagewebdev.ccpolyglot.api.lua.LuaException;
import net.minecraft.IdentifierException;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;

/**
 * A few helpers for working with arguments.
 * <p>
 * This should really be moved into the public API. However, until I have settled on a suitable format, we'll keep it
 * where it is used.
 */
public final class ArgumentHelpers {
    private ArgumentHelpers() {
    }

<<<<<<< HEAD
    public static <T> T getRegistryEntry(String name, String typeName, Registry<T> registry) throws ScriptException {
        ResourceLocation id;
=======
    public static <T> T getRegistryEntry(String name, String typeName, Registry<T> registry) throws LuaException {
        Identifier id;
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        try {
            id = Identifier.parse(name);
        } catch (IdentifierException e) {
            id = null;
        }

        T value;
<<<<<<< HEAD
        if (id == null || (value = registry.get(id)) == null) {
            throw new ScriptException(String.format("Unknown %s '%s'", typeName, name));
=======
        if (id == null || (value = registry.getValue(id)) == null) {
            throw new LuaException(String.format("Unknown %s '%s'", typeName, name));
>>>>>>> f6c0248f6 (upstream mc-26.1 06abd03e9, mapped to CC: Polyglot names)
        }

        return value;
    }
}
