// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `pocket` — a pocket computer's upgrade and facing (ROM module /rom/lib/pocket around the native `internal/pocket`;
// only on pocket computers).

/**
 * The `pocket` module. Exists only on pocket computers: on any other device `import` / `require('pocket')`
 * throws an error with code `MODULE_NOT_FOUND`, so a program for any device loads it in a `try`.
 */
interface PocketModule extends PocketAPI {}
interface PocketModulePromises extends PocketAPIPromises {}

declare function require(id: "pocket"): PocketModule;
declare function require(id: "pocket/promises"): PocketModulePromises;
declare module "pocket" {
    /** Only on pocket computers; elsewhere loading it throws `MODULE_NOT_FOUND`. */
    const pocket: PocketModule;
    export = pocket;
}
declare module "pocket/promises" {
    /** Only on pocket computers; elsewhere loading it throws `MODULE_NOT_FOUND`. */
    const pocketPromises: PocketModulePromises;
    export = pocketPromises;
}
