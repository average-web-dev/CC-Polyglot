// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `turtle` — a turtle's movement, tools, inventory and energy (ROM module /rom/lib/turtle around the native
// `internal/turtle`; only on turtles).

interface TurtleModule extends TurtleAPI {}
interface TurtleModulePromises extends TurtleAPIPromises {}

declare function require(id: "turtle"): TurtleModule;
declare function require(id: "turtle/promises"): TurtleModulePromises;
declare module "turtle" { const turtle: TurtleModule; export = turtle; }
declare module "turtle/promises" { const turtlePromises: TurtleModulePromises; export = turtlePromises; }
