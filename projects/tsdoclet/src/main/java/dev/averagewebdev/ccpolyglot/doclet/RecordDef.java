// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import java.util.List;
import javax.lang.model.element.Element;

/**
 * A record: a plain object of named values, passed to or returned from script functions, or an event's arguments.
 *
 * @param name       The simple name.
 * @param doc        Its documentation.
 * @param options    An options object ({@code @ScriptOptions}): its nullable components may be left out.
 * @param components Its components, in order.
 * @param event      The name of the event it describes ({@code @Event}), or {@code null}.
 * @param varargs    Its canonical constructor is varargs: as an event, the last component is spread into the
 *                   arguments.
 * @param origin     The Java record, for diagnostics.
 */
public record RecordDef(
    String name, Doc doc, boolean options, List<Component> components, String event, boolean varargs, Element origin,
    boolean open
) {
    /**
     * A component of a record.
     *
     * @param name     The name.
     * @param type     Its type.
     * @param nullable Whether it may be {@code null} ({@code @Nullable}).
     * @param doc      What the record's {@code @param} tag says of it, as one line ({@code null} if nothing).
     * @param origin   The Java component, for diagnostics.
     */
    public record Component(String name, Type type, boolean nullable, String doc, Element origin) {
    }
}
