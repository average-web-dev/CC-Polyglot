// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import javax.lang.model.element.Element;
import java.util.List;

/**
 * A type with script functions that is an entry point ({@code @cc.module <id>}): a native module, an object its
 * functions return, a peripheral or a set of generic peripheral methods. Its functions include the inherited ones.
 *
 * @param id        The {@code @cc.module} id: a module's require id ({@code internal/fs}), a peripheral's type.
 * @param name      The Java type's simple name, which names the type in the generated declarations.
 * @param kind      What the type is.
 * @param doc       Its documentation.
 * @param functions Its script functions, the most derived declaration first.
 * @param origin    The Java type, for diagnostics.
 */
public record ModuleDef(String id, String name, Kind kind, Doc doc, List<FunctionDef> functions, Element origin) {
    public enum Kind {
        /** A module a program loads by its id ({@code internal/fs}). */
        MODULE,
        /** An object returned by a function (a handle, …), or a module that is not loaded by id. */
        OBJECT,
        /** A peripheral ({@code IPeripheral}): its id is the peripheral type. */
        PERIPHERAL,
        /** Generic peripheral methods ({@code GenericPeripheral}), attached to other peripherals. */
        PERIPHERAL_METHODS,
    }

    /** Whether this is a script object (a module or an object), which bindings may also offer in an async form. */
    public boolean isObject() {
        return kind == Kind.MODULE || kind == Kind.OBJECT;
    }
}
