// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.asm;

import dev.averagewebdev.ccpolyglot.api.scripting.ArgumentError;
import dev.averagewebdev.ccpolyglot.api.scripting.IArguments;
import dev.averagewebdev.ccpolyglot.api.scripting.ScriptException;
import dev.averagewebdev.ccpolyglot.api.scripting.value.ScriptValue;
import dev.averagewebdev.ccpolyglot.core.util.ScriptUnion;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;

/** A union parameter ({@link ScriptUnion}), read from the arguments. */
final class UnionParam {
    private final ScriptUnion union;

    private UnionParam(ScriptUnion union) {
        this.union = union;
    }

    /**
     * Describe the union {@code type}.
     *
     * @throws IllegalArgumentException If it is not a sealed interface of records, or two variants take the same types.
     */
    static UnionParam of(Class<?> type) {
        return new UnionParam(ScriptUnion.of(type));
    }

    /** The types the union takes. */
    Set<ScriptValue.Type> shape() {
        return union.shape();
    }

    /** The neutral types a {@link dev.averagewebdev.ccpolyglot.api.scripting.Wraps} component (or a rest element) is read from. */
    static Set<ScriptValue.Type> shapeOf(Class<?> type) {
        return ScriptUnion.shapeOf(type);
    }

    /** Read the union argument at {@code index}. */
    Object get(IArguments args, int index, Signature.Param param) throws ScriptException {
        var value = load(args, index, param);
        if (value == null) throw ArgumentError.type(param.at(args), union.shape(), ScriptValue.Type.NOTHING);
        return value;
    }

    /** Read an optional union argument: absent is empty. */
    Optional<?> opt(IArguments args, int index, Signature.Param param) throws ScriptException {
        return Optional.ofNullable(load(args, index, param));
    }

    private @Nullable Object load(IArguments args, int index, Signature.Param param) throws ScriptException {
        var actual = args.typeOf(index);
        if (actual == ScriptValue.Type.NOTHING) return null;
        return union.convert(args.get(index), actual, param.at(args));
    }
}
