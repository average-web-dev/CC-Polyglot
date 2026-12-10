// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.core.methods;

import java.util.Map;

/**
 * A script object which also exposes read-only data properties next to its methods (e.g. the {@code id} of a request
 * handle). The values are converted like any other value returned to a script.
 * <p>
 * The TypeScript declaration of each property is given with a {@code @cc-r.property <name> <type>} tag on the class.
 */
public interface ObjectProperties {
    /**
     * Get the properties of this object, by name.
     *
     * @return The properties; evaluated once, when the object is converted for a script.
     */
    Map<String, Object> getScriptProperties();
}
