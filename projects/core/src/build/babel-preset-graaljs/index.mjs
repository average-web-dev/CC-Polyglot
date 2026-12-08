// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// babel-preset-graaljs: the GraalJS build (Phase 18.4). GraalJS runs modern JavaScript natively (async / await,
// classes with fields, #private and static blocks, block scoping, spread, destructuring, new.target, async generators)
// and loads ES modules natively (Phase 18.3), so after @babel/preset-typescript has stripped the types nothing is
// lowered and no runtime helper is used: an ES module stays an ES module. The JavaScript feature matrix the ROM relies
// on is pinned by GraalJSFeatureTest (projects/core/src/test/java/dev/averagewebdev/ccrhino/core/engine/graal/).
//
// What the preset does:
// - It refuses CommonJS's free variables in an ES module (`module`, `exports`, `__filename`, `__dirname`): GraalJS's
//   ES modules have none of them, so code written for Babel's ESM → CommonJS step (Rhino's build) would fail at run
//   time. A module whose value is one object exports it as `"module.exports"` (Node's convention for require(esm)):
//   `export { proc as "module.exports" }`.
// - It refuses runtime helpers (nothing it does needs one).
// - With `commonJs`, for a file using TypeScript's CommonJS forms (`import x = require("m")`, `export = x`, which user
//   projects may still use), it compiles the whole file to CommonJS instead, which GraalJS loads through the module's
//   CommonJS face; Babel's helpers are inlined there, as no `babel-helpers` module is assumed.

import commonjs from "@babel/plugin-transform-modules-commonjs";

/** CommonJS's free variables, which ES modules do not have. */
const COMMONJS_GLOBALS = new Set(["module", "exports", "__filename", "__dirname"]);

/** @param {import("@babel/core")} babel */
function esModulesOnly() {
    return {
        name: "graaljs-es-modules-only",
        visitor: {
            // On exit, when @babel/preset-typescript has removed the types (`module.exports as X` is a type assertion).
            Program: { exit(path) {
                if (path.node.sourceType !== "module") return;
                path.traverse({
                    ReferencedIdentifier(reference) {
                        const name = reference.node.name;
                        if (!COMMONJS_GLOBALS.has(name) || reference.scope.hasBinding(name, true)) return;
                        throw reference.buildCodeFrameError(
                            `\`${name}\` is CommonJS: an ES module on GraalJS has no \`${name}\`. Use ES module syntax ` +
                            "(named exports; a module whose value is one object: `export { value as \"module.exports\" }`).");
                    },
                });
            } },
        },
    };
}

/** @param {import("@babel/core")} babel */
function noHelpers() {
    return {
        name: "graaljs-no-helpers",
        pre(file) {
            file.set("helperGenerator", (name) => {
                throw new Error(`The GraalJS build needs no Babel helper, but "${name}" was asked for.`);
            });
        },
    };
}

/**
 * @param {import("@babel/core").ConfigAPI} api
 * @param {{ commonJs?: boolean }} [options] `commonJs`: compile the file to CommonJS (it uses `import = require` /
 *     `export =`).
 */
export default function babelPresetGraaljs(api, options = {}) {
    if (options.commonJs) return { plugins: [commonjs] };
    return { plugins: [esModulesOnly, noHelpers] };
}
