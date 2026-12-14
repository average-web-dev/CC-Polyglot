---
title: Types and the compiler
description: How the TypeScript types are generated from the Java declarations, the types package, and how TypeScript is compiled.
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Types and the compiler

The native modules are declared in Java (`@ScriptFunction`); their TypeScript types and the reference parts of their
man pages are generated from those declarations. The ROM and every test program are TypeScript, compiled by one
pipeline.

## The type model (19.7)

The doclet (`projects/tsdoclet`, `dev.averagewebdev.ccpolyglot.doclet.ApiDoclet`) builds a
neutral type model from the declarations alone (`ModelBuilder` → `ApiModel`: `ModuleDef`s with `FunctionDef`s per
declared signature, `ParamDef`, `RecordDef` (options, events), `EnumDef`, `Type`) and renders it with the
TypeScript backend (`dev.averagewebdev.ccpolyglot.lang.js.types.TypeScriptBackend`) into `common/build/types/js`:
the `.d.ts` files and, per native module, `man/lib/<id>.md`, the reference part of its man page. The ROM build
(`compile-ts.mjs`, the ROM tsconfig's `ccPolyglot.manModules`: page → native module) inserts it into the
hand-written `man/lib/<module>.md` before `## See also`, so those pages hold prose, not function lists. The output
is checked in at `projects/common/src/test/types/js`: `:common:checkTsTypes` (part of `check` and `:common:test`)
fails on any difference; accept an intended one with `:common:updateTsTypes` and commit it (when two branches
change the API, whoever merges second regenerates it).

## The Lua backend (20.L)

The same doclet with `-language lua` (`:common:generateLuaTypes`, `dev.averagewebdev.ccpolyglot.lang.lua.types.LuaBackend`)
renders the model as LuaLS stubs (`---@meta`) into `common/build/types/lua`, checked in at
`projects/common/src/test/types/lua` (`:common:checkLuaTypes` / `:common:updateLuaTypes`, as for TS):
- a module loaded by id is `<id>.lua` (`---@meta internal/fs`, so LuaLS resolves `require`), its functions called
  with `.`; an object, a peripheral, a record and an enum is `<Name>.lua`, the methods of an object and of a
  peripheral called with `:` (Q27); records are `---@class` with `---@field`s, enums `---@alias`es;
- `devices.lua`: the class `PeripheralTypeMap`, the counterpart of the hand-written TS one, from the device ids (a
  peripheral's id, a set of generic methods' id; `turtle_equipment.inventory` & co., and further sets as
  `turtle_equipment.fluid_storage.exchange`, compose `TurtleEquipmentDevice`);
- `events.lua`: the alias `NativeEvent`, each event with its summary and arguments;
- Java overloads are definitions of their own (LuaLS takes them as overloads in a `---@meta` file), `@Skippable`
  combinations `---@overload`s, an `Outcome` result two results (the value, then the reason or `nil`).
- A name that is a Lua keyword fails `generateLuaTypes` (`pipe:end()` would not parse): a function gets a Lua name
  with `@ScriptFunction(names = @ScriptName(language = "lua", value = "close"))` (`PipeHandle.end` is `close` in
  Lua), a record component another name.

The `@cc-r.*` types are TypeScript: the backend translates them where they have a Lua meaning (primitives,
literals, lists, `Record`s, binary data, the model's names) and writes `any` otherwise; it never fails, the TS
backend already refuses what cannot be typed. The hand-written stubs of the Lua ROM modules are in
`projects/core/src/lua/types/`. Positions and indices (`@Index`) say "Counts from 1." in Lua's stubs.

## Overrides of the TypeScript backend

The `@cc-r.*` tags are **overrides of the TypeScript backend** (carried in the model as `Doc.overrides`, read only by
the backend), for what the Java declaration cannot say in TS; prefer a declaration (`Optional`, `@Nullable`,
`@OneOf`, a union, `@ScriptOptions`) where one says it. The backend **fails** `generateTsTypes` when a script
method's TS type would be `unknown` (an `Object`/`MethodResult`/`Map<?, ?>` return, an `IArguments` parameter, …)
without `@cc-r.return` / `@cc-r.params` / `@cc-r.overload`. Other tags:
- `@cc-r.options` (or, better, the annotation `@ScriptOptions`): a record used as an options bag (`@Nullable`
  components become optional, and `ScriptUtil.toRecord` accepts them missing);
- `@cc-r.extends`: extra TS supertypes (e.g. a handle exposing a `ReadHandle` via `ObjectSource`);
- `@cc-r.param <component> <type>` on records;
- `@cc-r.property <name> <type>`: a read-only data property of a script object that implements `ObjectProperties`
  (e.g. the `id` of the HTTP request handles; `JsBridge` defines it next to the methods).

`{@inheritDoc}` is resolved. Declared signatures (#82) are typed from the Java method: methods sharing a script
name are overloads, a union is the union of its variants (a `@Wraps` record its component's type, `@OneOf` a
literal union), varargs a rest parameter, `ScriptCallback<T>` `(value: T) => void`, a `@Skippable` parameter one
overload with and one without it, an optional parameter before a required one `T | undefined`
(`ApiDocletTest` in `projects/tsdoclet`).

The Java type decides the TS type, as it decides the runtime value: a record is an interface, a `Map<K, V>` a
`Map<K, V>` (as a parameter or in an options record also `Record<K, V>`, which Java accepts too), a `Set<T>` a
`Set<T>`, a `ScriptObject<K, V>` a `Record<K, V>` (an enum or `@OneOf` key narrows `K`). A `Detail<R>` is the
interface of `R`, an `@OpenFields` record: its `null` components are optional fields and it has an index signature
for the fields other mods' detail providers add. The item, block, entity and fluid details are such records
(`ItemDetails.ItemDetail` & co., marked `@cc-r.interface`); only `BlockInfo` is still hand-written in
`projects/core/src/ts/types/details.d.ts`.

Objects should be records. The backend **fails** a function that returns, or an output record that holds, an open
object (`ScriptObject`, an `@OpenFields` record) without `@cc.open <reason>`, or a map with text keys (usually an
object in disguise) without `@cc.map <reason>`; maps with number keys need no reason. It also fails a `@cc-r.return`
that is exactly the derived type: remove such an override.

## Javadoc tags

New `@cc.*` / `@cc-r.*` javadoc tags used by the TypeScript doclet must be added to the hidden-tag list in
`buildSrc/src/main/kotlin/cc-tweaked.java-convention.gradle.kts`, otherwise `:common-api:javadoc` fails in CI.

## Events

Events are `@Event` records (`CoreEvents`, `PeripheralEvents`) that make up the generated `EventMap` (plus an empty,
augmentable `CustomEventMap` for `system.emit`). **Queue events through their record**
(`computer.queueEvent(new CoreEvents.Timer(id))`; `queueEvent(Record)` exists on `IComputerAccess`,
`AttachedComputerSet`, `IAPIEnvironment`, `Computer`, `ServerComputer`), never with a raw name and argument list, so
the declaration and the queued arguments cannot drift. A varargs record (`record ComputerCommand(String... args)`)
spreads its last component and becomes a rest element in `EventMap`.

## Promise interfaces

Every script-object type (modules and the objects their methods return) also gets a `<Name>Promises` interface;
require-able modules additionally get `require("<module>/promises")` declarations.

## Types package (19.9)

`projects/types-package` builds the npm package `@cc-polyglot/types` (version = the mod
version) for programs written outside the game: `api/` = the generated `.d.ts` (`common/build/types/js`, without
`man/`), `rom/` = the hand-written `core/src/ts/types/*.d.ts`, an `index.d.ts` that references them all (every type
file is a global script, so no `exports` map), `tsconfig.json` (the ROM's compiler settings plus
`"types": ["@cc-polyglot/types"]`), `README.md`. `typesPackage` lays it out, `npmPack` packs
`build/distributions/cc-polyglot-types-<version>.tgz` (part of `assemble`), `checkTypesPackage` (part of `test` /
`check`) unpacks it into `src/test/example`'s `node_modules` and runs `src/test/check-example.mjs`: type-check
with `skipLibCheck: false` and `checkJs` (`@ts-expect-error` lines pin what must fail) plus hover documentation
through the language service. A new hand-written type file is in the package by itself; keep the type files free of
repo-only paths. `.github/workflows/publish-types.yml` publishes on a `v<mc>-<version>` tag when the `NPM_TOKEN`
secret is set (the user owns the npm organisation `cc-polyglot` and the token; agents never publish). User guide:
`projects/docs/src/guide/editor.md`. The type-checking library is `es2024` (ROM and package; what GraalJS implements): declare
only what it lacks (ES2026 `Uint8Array` base64 in `web.d.ts`), never shims that collide with a higher `lib`.

## The TypeScript compiler

The ROM, the TS test fixtures and user projects are compiled by `projects/core/src/build/compile-ts.mjs
--project <tsconfig>` (#47, #49):
- tsc **only type-checks** (the ROM tsconfig sets `noEmit`, `module: preserve`, `esModuleInterop`,
  `isolatedModules`, `useDefineForClassFields`), while Babel compiles each file on its own in a worker.
- `@babel/preset-typescript` strips the types (imports used only as types are elided, also without `type`:
  `elideTypeOnlyImports`); **`babel-preset-graaljs`** (`src/build/babel-preset-graaljs/`) does nothing else —
  native ES modules, modern syntax, no lowering, no runtime helpers; it refuses `module` / `exports` in an ES module.
  A file with TypeScript's `import = require` / `export =` becomes CommonJS (Babel's helpers inlined).
- Source maps map straight to the `.ts` files; output paths follow `outDir` / `rootDir` like tsc's;
  `noEmitOnError` is honoured. A tsconfig that still has the old key `ccRhino` fails the build.
- Outputs: the ROM `build/generated/romData` → jar `data/cc_polyglot/` (`rom/` = all of `/rom`), the engine
  fixtures `testJs` → test resources
  `ts-fixtures/`, the gametest programs `common/build/generated/testModJs`.
- `GraalJSFeatureTest` pins GraalJS's native features and runs the compiled `features/` fixtures (checking nothing
  was lowered); `GraalJSRomTest` loads every ROM module.
- Babel is a build-time npm devDependency only; the jar ships compiled JS.

## Module syntax (#49)

Sources use ES modules.
- Native modules (`declare module "fs" { export = … }`): `import fs from 'fs'` (canonical; `esModuleInterop`),
  `import * as fs from 'fs'` and `import { readFileSync } from 'fs'` all work.
- ROM libraries have **named exports only**, so plain-JS `require('util')` returns the module's namespace (no
  `default`; `StdioLibraryTest.exports` pins every ROM module's keys). A default import of a CommonJS module is its
  `module.exports` (Node semantics, matching the `export =` typings).
- A module whose value is one object exports it as `"module.exports"` (Node's `require(esm)` convention):
  `export { proc as 'module.exports' }` (`console`, `process`, `events`); `require` and the default import return
  it. ROM code imports them as `import proc from 'process'`. A module that hands itself out imports itself by name
  (`import self from 'system'`), never `module.exports`.
- Sub-objects are re-exports of an import (`import promises from 'timers/promises'; export { promises }`;
  `readline`, `dns`, `path.posix`, `util.types` & co.), loaded with the module. Avoid import cycles between ROM
  modules: as native ES modules a cycle is a temporal-dead-zone error (`readline` and `readline/promises` share
  `internal/readline`).
- **Rule (user):** ROM, OS, programs and test sources export with ES syntax only (`export function`,
  `export const`, `export { … }`; one-object modules `export { x as 'module.exports' }`), never
  `module.exports = …` / `exports.x = …` / `export =`. Where the tsconfig has
  `"ccPolyglot": { "esModuleSyntaxOnly": true }` (ROM, core tests, gametest programs; not inherited through
  `extends`), `compile-ts.mjs` enforces it. JS written as text (programs a test puts on disk to check CommonJS
  support) is exempt; user projects may still use the CommonJS forms.
- ROM tests import ROM internals with plain `require('/rom/lib/…')` (an `import` would pull the ROM source into the
  test program).
