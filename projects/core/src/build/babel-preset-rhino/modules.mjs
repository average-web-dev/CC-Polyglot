// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// ES modules → CommonJS for the engine's `require`.
//
// The interop rules, chosen so that a compiled module looks to `require` (plain JS, or code compiled elsewhere) exactly
// like a hand-written CommonJS module, and so that the TypeScript types (`esModuleInterop`, native and ROM modules
// declared as `export =`) hold at runtime:
//
// - Named exports become properties of `exports` (`export function f` → `exports.f`), so `require("util")` is the
//   object of its named exports, with nothing else on it.
// - `exports.__esModule` (which tells importers to take `exports.default` as the default export) is only set when the
//   module has a default export. Babel would set it for every module with exports; then a default import of a module
//   without a default export (`import util from "util"`, which the `export =` declarations allow) would be undefined
//   instead of the module object, as it is for Node's CommonJS modules and for the native modules.
// - `import x from "m"` is `require("m")` itself unless `m` has `__esModule` (interopRequireDefault);
//   `import { f } from "m"` reads `require("m").f` when used, so imports are live bindings and circular imports work
//   as far as the module has run; `import * as m from "m"` of a CommonJS module is an object inheriting from
//   `require("m")`, with `default` set to it (the engine's interopRequireWildcard, see ./helpers.mjs, does not copy
//   the module's members as Babel's does).
// - TypeScript's own `import x = require("m")` / `export = x` (still accepted for user projects) become
//   `const x = require("m")` / `module.exports = x` (@babel/preset-typescript).
//
// Two forms the ROM uses so that one source means the same as a native ES module on GraalJS (Phase 18.4, which has no
// `module` / `exports`):
// - `export { value as "module.exports" }` (Node's convention for require(esm)): the module's value is `value` itself,
//   `module.exports = value` (`require("console") === console`).
// - An import whose bindings the module only re-exports (`import promises from "timers/promises"; export { promises }`)
//   is lazy: it is required when the export is first read (the getter Babel defines for a re-export), as the ROM's
//   hand-written getters on `exports` did. A namespace imported only to be re-exported (`import * as types from …;
//   export { types }`) is the module object itself (`require("…")`, no interop namespace). On GraalJS the module is
//   imported at once.

import commonjs from "@babel/plugin-transform-modules-commonjs";

/**
 * Flag a module with a default export as an ES module (`exports.__esModule`), which the CommonJS transform does not do
 * in strict mode. Other modules stay unflagged, see above.
 *
 * @param {import("@babel/core")} babel
 */
function esModuleFlag({ types: t, template }) {
    const isDefault = (node) => t.isIdentifier(node, { name: "default" }) || t.isStringLiteral(node, { value: "default" });
    return {
        name: "rhino-es-module-flag",
        visitor: {
            // On exit, when @babel/preset-typescript has removed type-only exports (`export default interface …`), but
            // before the CommonJS transform (a later plugin) rewrites the module.
            Program: { exit(path) {
                if (path.node.sourceType !== "module") return;
                const hasDefault = path.node.body.some((statement) => t.isExportDefaultDeclaration(statement)
                    || (t.isExportNamedDeclaration(statement) && statement.exportKind !== "type"
                        && statement.specifiers.some((s) => s.exportKind !== "type" && isDefault(s.exported))));
                if (!hasDefault) return;
                path.unshiftContainer("body",
                    template.statement.ast`Object.defineProperty(exports, "__esModule", { value: true });`);
            } },
        },
    };
}

/** The export name that stands for the module's value (Node's `"module.exports"` export of require(esm)). */
const MODULE_EXPORTS = "module.exports";

/**
 * `export { value as "module.exports" }` → `module.exports = value;` where the export stood (the end of the module:
 * it replaces the exports object, as the ROM's `module.exports = …` did).
 *
 * @param {import("@babel/core")} babel
 */
function moduleExportsExport({ types: t, template }) {
    return {
        name: "rhino-module-exports-export",
        visitor: {
            ExportNamedDeclaration(path) {
                const specifiers = path.node.specifiers;
                const index = specifiers.findIndex((s) => t.isExportSpecifier(s)
                    && t.isStringLiteral(s.exported, { value: MODULE_EXPORTS }));
                if (index < 0) return;
                if (path.node.source) throw path.buildCodeFrameError(`Re-export "${MODULE_EXPORTS}" from a local binding.`);
                const local = specifiers[index].local;
                const assignment = template.statement.ast`module.exports = ${t.cloneNode(local)};`;
                if (specifiers.length === 1) {
                    path.replaceWith(assignment);
                } else {
                    specifiers.splice(index, 1);
                    path.insertAfter(assignment);
                }
            },
        },
    };
}

/** The sources of the current file's imports that are only re-exported, and those of them imported as namespaces. */
let lazySources = new Set();
let namespaceSources = new Set();

/**
 * Find the imports whose bindings are only re-exported (`export { x }`), for the CommonJS transform's `lazy` option.
 *
 * @param {import("@babel/core")} babel
 */
function lazyReexports() {
    return {
        name: "rhino-lazy-reexports",
        pre() {
            lazySources = new Set();
            namespaceSources = new Set();
        },
        visitor: {
            // On exit, when @babel/preset-typescript has elided type-only imports, but before the CommonJS transform
            // (a later plugin) reads `lazy`.
            Program: { exit(path) {
                for (const statement of path.get("body")) {
                    if (!statement.isImportDeclaration() || statement.node.specifiers.length === 0) continue;
                    const reexportedOnly = statement.node.specifiers.every((specifier) => {
                        const binding = path.scope.getBinding(specifier.local.name);
                        return binding !== undefined && binding.referencePaths.length > 0
                            && binding.referencePaths.every((reference) => reference.parentPath.isExportSpecifier()
                                && !reference.parentPath.parentPath.node.source);
                    });
                    if (!reexportedOnly) continue;
                    lazySources.add(statement.node.source.value);
                    if (statement.node.specifiers.every((specifier) => specifier.type === "ImportNamespaceSpecifier")) {
                        namespaceSources.add(statement.node.source.value);
                    }
                }
            } },
        },
    };
}

/** The plugins of the module transform, in order. */
export default [
    moduleExportsExport,
    esModuleFlag,
    lazyReexports,
    // strict: no `__esModule` flag (see esModuleFlag).
    [commonjs, {
        strict: true,
        lazy: (source) => lazySources.has(source),
        importInterop: (source) => namespaceSources.has(source) ? "none" : "babel",
    }],
];
