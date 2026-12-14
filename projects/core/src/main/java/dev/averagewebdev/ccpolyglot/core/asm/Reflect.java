// SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import dev.averagewebdev.ccpolyglot.api.scripting.Coerced;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.*;
import java.util.Optional;

final class Reflect {
    static final java.lang.reflect.Type OPTIONAL_IN = Optional.class.getTypeParameters()[0];
    static final java.lang.reflect.Type LIST_IN = java.util.List.class.getTypeParameters()[0];
    static final java.lang.reflect.Type COERCED_IN = Coerced.class.getTypeParameters()[0];

    private Reflect() {
    }

    @Nullable
    static Class<?> getRawType(Member method, Type root, boolean allowParameter) {
        var underlying = root;
        while (true) {
            if (underlying instanceof Class<?> klass) return klass;

            if (underlying instanceof ParameterizedType type) {
                if (!allowParameter) {
                    for (var arg : type.getActualTypeArguments()) {
                        if (arg instanceof WildcardType) continue;
                        if (arg instanceof TypeVariable<?> var && var.getName().startsWith("capture#")) {
                            continue;
                        }

                        GenerationProblems.report(method, "generic type " + root.getTypeName() + " with the non-wildcard argument "
                            + arg.getTypeName() + " (take ScriptValue or a wildcard)");
                        return null;
                    }
                }

                // Continue to extract from this child
                underlying = type.getRawType();
                continue;
            }

            GenerationProblems.report(method, "unknown generic type " + root.getTypeName());
            return null;
        }
    }
}
