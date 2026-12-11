// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

package dev.averagewebdev.ccpolyglot.lang.js.modules;

import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What kind of module a file is, and the ES module sources that stand for what is no ES module file (Phase 18.3, part
 * of the JS binding): the native modules and CommonJS files, which {@code import} reaches through them.
 * <p>
 * {@code .mjs} is an ES module, {@code .cjs} CommonJS. A {@code .js} file is CommonJS unless it has ES module syntax
 * ({@code import} / {@code export} declarations), as Node's syntax detection decides: {@link #mayBeEsm} finds the
 * candidates, and the binding confirms by parsing (a CommonJS function body cannot hold them).
 */
public final class ModuleFormat {
    public enum Kind { ESM, COMMONJS }

    /** The property of {@code globalThis} (a registered symbol) through which the made-up modules reach the loader. */
    static final String LOADER_SYMBOL = "cc-polyglot.modules";

    /** A line that starts an {@code import} or {@code export} declaration (not {@code import(…)} or {@code import.meta}). */
    private static final Pattern ESM_SYNTAX = Pattern.compile(
        "^[ \\t]*(?:import[ \\t]*(?:[\\w$*{'\"]|\\s)|export[ \\t]*(?:[\\w$*{]|\\s))", Pattern.MULTILINE);

    /** {@code exports.name =} / {@code module.exports.name =} (also chained: {@code exports.a = exports.b = …}). */
    private static final Pattern EXPORT_ASSIGNMENT = Pattern.compile(
        "(?<![\\w$.])(?:module\\s*\\.\\s*)?exports\\s*\\.\\s*([A-Za-z_$][\\w$]*)\\s*=(?!=)");
    /** {@code exports['name'] =}. */
    private static final Pattern EXPORT_INDEX = Pattern.compile(
        "(?<![\\w$.])(?:module\\s*\\.\\s*)?exports\\s*\\[\\s*(['\"])([^'\"\\\\]+)\\1\\s*]\\s*=(?!=)");
    /** {@code Object.defineProperty(exports, 'name', …)} (Babel's re-exports). */
    private static final Pattern EXPORT_DEFINE = Pattern.compile(
        "Object\\s*\\.\\s*defineProperty\\s*\\(\\s*(?:module\\s*\\.\\s*)?exports\\s*,\\s*(['\"])([^'\"\\\\]+)\\1");
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_$][\\w$]*");
    /** {@code … as "module.exports"} in an ES module's export list (Node's convention for require(esm)). */
    private static final Pattern MODULE_EXPORTS_EXPORT = Pattern.compile("\\bas\\s+(['\"])module\\.exports\\1");

    private ModuleFormat() {
    }

    /** The kind its extension gives a file, or {@code null} if its source decides ({@code .js} and others). */
    public static @Nullable Kind byExtension(String path) {
        if (path.endsWith(".mjs")) return Kind.ESM;
        if (path.endsWith(".cjs")) return Kind.COMMONJS;
        return null;
    }

    /** Whether a source may be an ES module: a line starts an {@code import} or {@code export} declaration. */
    public static boolean mayBeEsm(String text) {
        return ESM_SYNTAX.matcher(text).find();
    }

    /**
     * The names a CommonJS module exports, as far as its source says (like Node's cjs-module-lexer): assignments to
     * {@code exports.x} and {@code module.exports.x}, and {@code Object.defineProperty(exports, 'x', …)}. Not
     * {@code default} and {@code __esModule}, which the face of the module decides itself.
     */
    public static Set<String> exportNames(String text) {
        var names = new LinkedHashSet<String>();
        var assignment = EXPORT_ASSIGNMENT.matcher(text);
        while (assignment.find()) names.add(assignment.group(1));
        var index = EXPORT_INDEX.matcher(text);
        while (index.find()) names.add(index.group(2));
        var define = EXPORT_DEFINE.matcher(text);
        while (define.find()) names.add(define.group(2));
        names.remove("default");
        names.remove("__esModule");
        return names;
    }

    /**
     * The ES module standing for the CommonJS module at {@code path}: importing it runs the module through the
     * CommonJS loader (cached, like {@code require}). Its default export is {@code module.exports}, or its
     * {@code default} for a module compiled from an ES module (Babel's {@code __esModule}, #49); the named exports are
     * the {@linkplain #exportNames names its source exports}, read once it ran.
     */
    public static String commonJsFace(String path, Collection<String> names) {
        var out = new StringBuilder();
        out.append("const m = globalThis[Symbol.for(").append(quote(LOADER_SYMBOL)).append(")].commonjs(")
            .append(quote(path)).append(");\n");
        out.append("const o = m !== null && (typeof m === 'object' || typeof m === 'function');\n");
        out.append("export default o && m.__esModule === true ? m.default : m;\n");
        exportMembers(out, names, true);
        return out.toString();
    }

    /**
     * Whether an ES module's source exports {@code "module.exports"}: the value of the module (Node's convention, which
     * {@code require} honours), such as the ROM's {@code console}.
     */
    public static boolean exportsModuleValue(String text) {
        return MODULE_EXPORTS_EXPORT.matcher(text).find();
    }

    /**
     * The ES module standing for the ROM ES module at {@code path} when imported by name (Phase 18.4): it has the
     * module's exports, and its default export is the module's {@code "module.exports"} export ({@code moduleValue}) or
     * else the module's namespace, as Node's built-in modules' default export is their {@code module.exports}.
     */
    public static String builtinFace(String path, boolean moduleValue) {
        var target = quote(path);
        var out = new StringBuilder();
        out.append("export * from ").append(target).append(";\n");
        if (moduleValue) {
            out.append("export { \"module.exports\" as default } from ").append(target).append(";\n");
        } else {
            out.append("import * as ns from ").append(target).append(";\n");
            out.append("export default ns;\n");
        }
        return out.toString();
    }

    /** The ES module standing for a native module: its default export is the module object, its members are named exports. */
    public static String nativeFace(String id, Collection<String> names) {
        var out = new StringBuilder();
        out.append("const m = globalThis[Symbol.for(").append(quote(LOADER_SYMBOL)).append(")].native(")
            .append(quote(id)).append(");\n");
        out.append("export default m;\n");
        exportMembers(out, names, false);
        return out.toString();
    }

    private static void exportMembers(StringBuilder out, Collection<String> names, boolean guard) {
        if (names.isEmpty()) return;
        var i = 0;
        var exports = new StringBuilder("export { ");
        for (var name : names) {
            if (name.equals("default")) continue;
            var local = "_" + i++;
            out.append("const ").append(local).append(" = ").append(guard ? "o ? m[" : "m[").append(quote(name))
                .append(guard ? "] : undefined;\n" : "];\n");
            if (i > 1) exports.append(", ");
            exports.append(local).append(" as ").append(IDENTIFIER.matcher(name).matches() ? name : quote(name));
        }
        if (i == 0) return;
        out.append(exports).append(" };\n");
    }

    /** A JS string literal. */
    public static String quote(String value) {
        var out = new StringBuilder();
        jsonString(out, value);
        return out.toString();
    }

    /** Append {@code value} as a JSON string. */
    public static void jsonString(StringBuilder out, String value) {
        out.append('"');
        for (var i = 0; i < value.length(); i++) {
            var c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }
}
