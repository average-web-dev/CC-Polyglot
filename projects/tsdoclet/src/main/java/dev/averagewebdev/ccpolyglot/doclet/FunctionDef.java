// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.doclet;

import javax.lang.model.element.Element;
import java.util.List;
import java.util.Map;

/**
 * One declared signature of a script function: a {@code @ScriptFunction} method. Methods of a module that share a
 * name are overloads of one function (#82), each a {@code FunctionDef} of its own.
 *
 * @param names         The canonical names (the Java name, or {@code @ScriptFunction(value)}).
 * @param languageNames Names that replace the canonical ones in one language ({@code @ScriptName}), by language id.
 * @param doc           Its documentation, inherited from the methods it overrides where it has none.
 * @param params        The script-visible parameters (injected context parameters are left out).
 * @param returns       The result: {@link Type#NOTHING} for none, an {@link Type.Optional} for a result that may be
 *                      absent.
 * @param nullable      Whether the result may be {@code null} ({@code @Nullable}).
 * @param outcome       Whether the result is an {@code Outcome} (D9): its value, or "nothing to do" with a reason.
 * @param origin        The Java method, for diagnostics.
 */
public record FunctionDef(
    List<String> names, Map<String, List<String>> languageNames, Doc doc, List<ParamDef> params, Type returns,
    boolean nullable, boolean outcome, Element origin
) {
    /** The names in a language: its {@code @ScriptName} override, else the canonical names. */
    public List<String> names(String language) {
        return languageNames.getOrDefault(language, names);
    }
}
