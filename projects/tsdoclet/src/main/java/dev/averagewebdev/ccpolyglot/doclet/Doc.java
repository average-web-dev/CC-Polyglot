// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import java.util.List;
import java.util.Map;

/**
 * The documentation of an element of the model.
 *
 * @param summary   The first sentence, as one line of text ({@code null} if there is none).
 * @param text      The whole description (without block tags), paragraphs separated by a blank line.
 * @param overrides The backend overrides: the first-line value of every {@code @cc-r.*} block tag by tag name (e.g.
 *                  {@code cc-r.return}). They belong to the TypeScript backend, which reads them; the model itself is
 *                  built from the Java declarations alone. For a method, each tag comes from the most derived
 *                  declaration that has it.
 */
public record Doc(String summary, String text, Map<String, List<String>> overrides) {
    public static final Doc EMPTY = new Doc(null, "", Map.of());

    /** Every value of one override tag, in order. */
    public List<String> overrides(String tag) {
        return overrides.getOrDefault(tag, List.of());
    }

    /** The first value of an override tag, or {@code null}. */
    public String override(String tag) {
        var values = overrides(tag);
        return values.isEmpty() ? null : values.get(0);
    }
}
