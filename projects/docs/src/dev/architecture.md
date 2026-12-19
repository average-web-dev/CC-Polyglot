---
title: Architecture
description: How the code is laid out, the layers of the runtime, and how the loaders plug in.
---

<!--
SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Architecture
CC: Polyglot supports two mod loaders and runs its computers without Minecraft too (in tests and tools), so its code is
split into several projects. This page gives an overview of how they fit together.

## Projects
The four main projects are `core`, `common`, `fabric` and `forge`. Each has a public API next to it (`core-api`,
`common-api`, …), which other mods build against.

- `core`: the computer itself, without Minecraft. The machine and the language runtimes (JavaScript on GraalJS), the
  kernel with its processes, the file system, TTYs and the native APIs. The ROM lives here too: TypeScript in
  `projects/core/src/ts`, compiled to JavaScript at build time. The old Lua ROM of CC: Tweaked is kept at the Git tag
  `lua-rom-last`. Because `core` does not depend on Minecraft, its tests boot real computers without a game.
- `common`: all Minecraft code that does not depend on the loader: computers, turtles, peripherals and everything else
  in the world. Client code has its own source set, `client`, so that server code can never use client-only classes.
- `forge` (NeoForge) and `fabric`: the code for one loader.

Smaller projects:

- `tsdoclet`: the Javadoc doclet that turns the Java declarations into the TypeScript types (see
  [Types and the compiler](types.md)).
- `types-package`: the npm package `@cc-polyglot/types`.
- `docs`: this website.
- `lints`: an [ErrorProne](https://errorprone.info/) plugin with compile-time checks, for example that no client
  code is used in the `main` source set.
- `standalone`: a window that runs a computer without Minecraft, for debugging.
- `web`: the old web emulator (TeaVM), not built: it cannot run GraalJS. An in-browser emulator for the
  documentation is planned in [#110](https://github.com/average-web-dev/CC-Polyglot/issues/110).
- `buildSrc` (in the repository root): build logic shared between the projects, such as the Java defaults in
  `cc-tweaked.java-convention.gradle.kts`.

## Layers of the runtime
Inside `core`, the packages are layered so that a language can be added without touching the rest:

- `core.machine`: the language-neutral contracts: the machine of a computer, the runtime contract a language
  implements, and the registry of installed languages.
- `core.host`: the engine host the languages share: a process per virtual thread with its event loop, timers,
  signals, the watchdog and the heap guard. Only `core.host.truffle` knows GraalVM's Truffle (the shared engine, the
  sandboxed contexts, the class loader for GraalJS).
- `core.kernel`: the process model of a computer: the process table, sessions and process groups, the foreground of
  each TTY, signals, the CPU permit. It decides; the language runtime carries it out.
- `core.apis`: the native modules (`internal/fs`, `internal/http`, …).
- `core.computer`: a computer and what runs it, among them the firmware (`Firmware`): it picks what the computer
  boots (the `os` of the computer or the server's `default_os`), shows the boot menu when there are boot entries,
  and starts the root process with the chosen program's language.
- `lang.<id>`: one language: its runtime, its binding of values and modules, and its type backend. Today those are
  `lang.js` (GraalJS) and `lang.lua` (Cobalt), each found through its `LanguageProvider`.

Only `lang.*` and `core.host.truffle` use GraalVM, and only `lang.lua` uses Cobalt.

The library a language is built on is loaded in a class loader of its own (`core.host.IsolatedLoader`), so that it
neither meets another mod's copy nor, on NeoForge, a GraalVM JDK's own modules. The mod jars carry the libraries'
jars as resources under `META-INF/cc-polyglot/<id>/` (`graaljs`, `cobalt`; the Gradle plugin
`cc-tweaked.isolated-libraries`), dev runs name them with `-Dcc-polyglot.<id>.classpath`, and without either (the
tests) the mod's own class path is used. The loader also defines the language's runtime package (`lang.<id>` without
its provider), and for GraalJS `core.host.truffle`, from the mod's class files, so they link against that copy; such
classes may only use public API of the rest of the mod. `ArchitectureTest` checks these rules on the compiled classes.
[The runtime model](runtime.md) describes how programs run on top of them.

## Loaders
When shared code has to call loader-specific code (to send a network message or fire a loader event, for example),
it goes through the `PlatformHelper` interface
(`projects/common/src/main/java/dev/averagewebdev/ccpolyglot/shared/platform/PlatformHelper.java`). Each loader
project implements it, and Java's
[`ServiceLoader`](https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/ServiceLoader.html) loads the
implementation, a design based on [jaredlll08's multi-loader
template](https://github.com/jaredlll08/MultiLoader-Template/). The public API reaches its implementation the same
way: `CCPolyglotAPI` calls `AbstractCCPolyglotAPI` in `common`, implemented by a `CCPolyglotAPIImpl` in each loader.

`PlatformHelper` is only for calls from shared code into a loader. Events go the other way: the loader projects
subscribe to their loader's events and pass them on to `CommonHooks` (shared code) and `ClientHooks` (client code).

::: info Compiling the loader projects
The NeoForge and Fabric projects (and their APIs) depend on the common ones. To process mixins correctly, though, the
common code is compiled together with the loader's code: in an IDE the loader projects depend on `common` as usual,
while Gradle compiles the common sources along with each loader. This is all set up automatically, but it explains why
the Gradle scripts look a little unusual.
:::

## Upgrades and attributes
A turtle's numbers (its energy capacity and rates, burn rate, energy per move, the ticks of a move, a turn and other
actions) are **attributes** (`shared.upgrade`, #97). Each `CarrierAttribute` is registered in code
(`ModRegistry.CarrierAttributes`, the static registry `cc_polyglot:carrier_attribute`) with a base per kind of
carrier and tier, read from the server config on each call so a reload applies at once, and a range.
`CarrierAttributeValues` applies the `UpgradeModifier`s of a carrier's upgrades in Minecraft's order (add, multiply
the base, multiply the total), rounds integers down and clamps; it caches nothing.

A carrier's tier (`CarrierTier`, #97 P3: basic, advanced, netherite) sits beside its family, which stays advanced for
netherite, so code that asks for colour or rights keeps working. A turtle's block, block entity and item carry it, a
pocket computer's item does. The tier sets the upgrade slots (1 / 4 / 8), the base values of the attributes and a
turtle's inventory (3 × 3 / 4 × 4 / 5 × 5; the menu always has `MAX_INVENTORY_SIZE` slots, those past a smaller
inventory inactive). Netherite carriers are smithed from advanced ones with vanilla's `smithing_transform`, which keeps
every component.

What an item does as an upgrade is data: `UpgradeDefinition`s in the datapack registry `cc_polyglot:upgrade`, looked up
per stack and kind of carrier (`UpgradeDefinition.find`, the first by id). Code an upgrade runs is an `UpgradeHook`
from the static registry `cc_polyglot:upgrade_hook`, called on an `UpgradeCarrier`. A carrier's upgrade slots are an
`UpgradeSlots` (the turtle's `TurtleUpgradeSlots` in the brain, saved as `Upgrades` and kept in the item as
`turtle_upgrades`; the pocket computer's `PocketUpgradeSlots`, `pocket_upgrades`); it caches the modifiers of its items,
tells the hooks, refuses a change that would leave a module (or a turtle's held item) without its place, and hands out
the values (`TurtleAccessInternal.getAttributes`), which `TurtleEnergy`, the
burner, the move command and the animations read. A turtle item computes the same from its component
(`TurtleItem.getAttributes`). Its module slots are `TurtleModules` (as many as the attribute `module_slots`; saved as
`Modules`, the item component `turtle_modules`): each module is a `TurtleModuleUpgrade` or equipment, and its device
is attached on no side. Players reach both kinds of slot on the screen's modules page (`TurtleMenu`, `PartSlot`, `UpgradeSlotsContainer`),
other computers through the `turtle` device (`TurtlePeripheral`), and crafting puts modules in (`TurtleUpgradeRecipe`,
`TurtleItem.withModule`). The format and the attributes are described for pack authors in
[upgrades and attributes](../reference/upgrades.md). These classes become public API later (#97 P7).

## Drawing turtles and pocket computers

What a turtle's parts look like is client data: a [turtle look](../reference/turtle-looks.md) per item
(`TurtleLooks`, read from `assets/cc_polyglot/turtle_looks/` on each resource reload, its models registered as extra
models), with a `hand` model per side, a `back` model and a `body` model. The placed turtle is drawn by
`TurtleBlockEntityRenderer`, the turtle item by `TurtleModelParts` (the same parts, baked into one model):

- **Hands** (`HandModels`): the look's hand model, else a small copy of a block item's model, else the item through the
  item renderer (an item with its own renderer in the item frame's pose).
- **Module icons** (`ModuleIcons`): a button per module slot on the top (a 2 × 2 to 4 × 4 grid, as many as the
  attribute `module_slots`), the module's inventory icon lying on it.
- **Back** (`TurtleModules.backSlot`): the first module that holds items is worn on the back, its look's back model or
  the item as in an item frame. The server chooses it and sends it with the block (`BackModule`, `ModuleSlots`).
- **Body**: the first module whose look has a `body` replaces the turtle's body, overlay and elf; the client chooses it.

Icons and the back item are drawn within 32 blocks only (`DETAIL_DISTANCE`); the baked parts always. A pocket
computer shows its modules' icons in the bottom bar, left of the light, held and on a lectern (`PocketModuleIcons`).
The upgrade modellers of the API (`TurtleUpgradeModeller`) are no longer drawn; they stay until the mod API (#97 P7)
offers the looks instead.
