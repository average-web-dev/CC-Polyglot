// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.shared.util;

import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import net.minecraft.IdentifierException;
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

    public static <T> T getRegistryEntry(String name, String typeName, Registry<T> registry) throws ScriptException {
        Identifier id;
        try {
            id = Identifier.parse(name);
        } catch (IdentifierException e) {
            id = null;
        }

        T value;
        if (id == null || (value = registry.getValue(id)) == null) {
            throw new ScriptException(String.format("Unknown %s '%s'", typeName, name));
        }

        return value;
    }
}
