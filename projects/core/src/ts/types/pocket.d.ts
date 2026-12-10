// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `pocket` — a pocket computer's upgrade and facing (ROM module /rom/lang/js/lib/pocket around the native `internal/pocket`;
// only on pocket computers).

interface PocketModule extends PocketAPI {}
interface PocketModulePromises extends PocketAPIPromises {}

declare function require(id: "pocket"): PocketModule;
declare function require(id: "pocket/promises"): PocketModulePromises;
declare module "pocket" { const pocket: PocketModule; export = pocket; }
declare module "pocket/promises" { const pocketPromises: PocketModulePromises; export = pocketPromises; }
