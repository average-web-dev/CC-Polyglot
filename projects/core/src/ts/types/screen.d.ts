// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `screen` — the computer's screen and its virtual consoles (ROM module /rom/lang/js/lib/screen around the native
// `internal/screen`).

interface ScreenModule extends ScreenAPI {}
interface ScreenModulePromises extends ScreenAPIPromises {}

declare function require(id: "screen"): ScreenModule;
declare function require(id: "screen/promises"): ScreenModulePromises;
declare module "screen" { const screen: ScreenModule; export = screen; }
declare module "screen/promises" { const screenPromises: ScreenModulePromises; export = screenPromises; }
