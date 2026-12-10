// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `redstone` (also `rs`) — the redstone sides of the computer (ROM module /rom/lang/js/lib/redstone around the native
// `internal/redstone`).

interface RedstoneModule extends RedstoneAPI {}
interface RedstoneModulePromises extends RedstoneAPIPromises {}

declare function require(id: "redstone"): RedstoneModule;
declare function require(id: "redstone/promises"): RedstoneModulePromises;
declare function require(id: "rs"): RedstoneModule;
declare function require(id: "rs/promises"): RedstoneModulePromises;
declare module "redstone" { const redstone: RedstoneModule; export = redstone; }
declare module "redstone/promises" { const redstonePromises: RedstoneModulePromises; export = redstonePromises; }
declare module "rs" { const rs: RedstoneModule; export = rs; }
declare module "rs/promises" { const rsPromises: RedstoneModulePromises; export = rsPromises; }
