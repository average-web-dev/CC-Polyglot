// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import java.util.List;

/**
 * A type of the neutral value model, as a script sees it: what a parameter accepts, a function returns or a record
 * component holds. Language backends render it in their own syntax.
 */
public sealed interface Type {
    /** A value of one of the scalar kinds, or no value at all. */
    record Primitive(Kind kind) implements Type {
    }

    enum Kind {
        BOOLEAN,
        NUMBER,
        TEXT,
        /** Binary data. As a parameter it also accepts text (Latin-1). */
        BYTES,
        /** No value: a function that returns nothing. */
        NOTHING,
    }

    /** Any value of the model ({@code Object}, {@code ScriptValue}): deliberately untyped, e.g. a modem payload. */
    record Any() implements Type {
    }

    /** A Java type with no script meaning ({@code MethodResult}, a raw {@code IArguments}, …): needs an override. */
    record Opaque(String javaName) implements Type {
    }

    record ListOf(Type element) implements Type {
    }

    record MapOf(Type key, Type value) implements Type {
    }

    /** A set of distinct values ({@code Set}). */
    record SetOf(Type element) implements Type {
    }

    /**
     * An object with open fields ({@code ScriptObject}): keys of the key type (text, an enum's names, {@code @OneOf}
     * values), values of the value type.
     */
    record ObjectOf(Type key, Type value) implements Type {
    }

    /**
     * A named type: a record or enum of the model ({@link ApiModel#records()}, {@link ApiModel#enums()}), or a script
     * object ({@link ModuleDef}).
     *
     * @param name          The simple name, which the declarations use.
     * @param qualifiedName The Java type's qualified name, the key in the model.
     */
    record Named(String name, String qualifiedName) implements Type {
    }

    /**
     * An index or position ({@code @Index}): a number counted from the language's base (0 in JavaScript, 1 in Lua),
     * which the bindings shift.
     */
    record Indexed(Type value) implements Type {
    }

    /** A text that is one of fixed values ({@code @OneOf}). */
    record Literals(List<String> values) implements Type {
    }

    /**
     * A sealed interface of records, the union of its variants: a {@code @Wraps} record is its component's type, any
     * other record a {@link Named} object.
     */
    record Union(String name, List<Type> variants) implements Type {
    }

    /** A function of the script that native code calls once, later, with one value. */
    record Callback(Type argument) implements Type {
    }

    /**
     * An optional value ({@code Optional<T>}): an optional parameter, or a result that may be absent. Nested in
     * another type it is just its value.
     */
    record Optional(Type value) implements Type {
    }

    Type TEXT = new Primitive(Kind.TEXT);
    Type NUMBER = new Primitive(Kind.NUMBER);
    Type BOOLEAN = new Primitive(Kind.BOOLEAN);
    Type BYTES = new Primitive(Kind.BYTES);
    Type NOTHING = new Primitive(Kind.NOTHING);
    Type ANY = new Any();
}
