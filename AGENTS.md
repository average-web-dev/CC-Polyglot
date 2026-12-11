<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# AGENTS.md — working notes for AI agents

**CC: Polyglot** is a fork of CC: Tweaked (Minecraft 1.21.x, Forge/NeoForge + Fabric) that replaces the Lua/Cobalt
runtime with JavaScript on **GraalJS** (the name says where it is going: several languages, Lua on Cobalt in Phase 20).
In-game computers and turtles are programmed in JS/TypeScript with a Node.js-flavoured API and a Linux-inspired ROM
(bios → os → bash). Compatibility with the old Lua API is **not** a goal of the core runtime.

**Names (#76, renamed from CC: Rhino in 19.0a):** mod id `cc_polyglot` (display name "CC: Polyglot", version `0.1.0`),
Java packages `dev.averagewebdev.ccpolyglot.*` (API: `dev.averagewebdev.ccpolyglot.api`, entry points `CCPolyglot` /
`CCPolyglotAPI`), Maven group `dev.averagewebdev.ccpolyglot`, jars `cc-polyglot-<mc>-<project>`. Every id is
`cc_polyglot:…`; the command is `/ccpolyglot`, the save folder `<world>/cc_polyglot/`, the configs
`cc_polyglot-server.toml` / `cc_polyglot-client.toml`. Nothing is shared with CC: Tweaked (mod id `computercraft`,
packages `dan200.computercraft`), so both run in one instance; there is no world migration from CC: Tweaked.
`process.platform` stays `'computercraft'`.

**Packages by layer (Phase 19):** language-neutral contracts in `core.machine` (the machine, the runtime contract, the
language registry), the shared engine host in `core.host` (19.2; Truffle only in `core.host.truffle`), the kernel in
`core.kernel`, native APIs in `core.apis`; a language's runtime, binding and type backend in
`dev.averagewebdev.ccpolyglot.lang.<id>` (`lang.js`, found through its `LanguageProvider`, never named; its module
loader in `lang.js.modules`). Only `lang.*` and `core.host.truffle` use GraalVM; `core.engine` is gone since 19.4 (the
engine choice, `MachineEngines`, waits in `core.computer` for 19.6). `ArchitectureTest` enforces the rules.

- Branch: `master` (the default branch) · GitHub: `average-web-dev/CC-Polyglot` (fork of `cc-tweaked/CC-Tweaked`)
- Always pass `--repo average-web-dev/CC-Polyglot` to `gh` — never open issues/PRs against upstream.

## Key documents (read before larger changes)

| File | Contents |
|---|---|
| [JS_MIGRATION.md](JS_MIGRATION.md) | Open work (Phases 19, 20) with checklists, a short record of Phases 1–18, decisions to review |
| [doc/history/JS_MIGRATION_HISTORY.md](doc/history/JS_MIGRATION_HISTORY.md) | The full checklists of Phases 1–18 (Rhino era and the move to GraalJS) |
| [JS_API_REDESIGN.md](JS_API_REDESIGN.md) | JS API surface per module (`fs`, `system`, `os`, `turtle`, …) |
| [JS_ROM_FEATURES.md](JS_ROM_FEATURES.md) | Feature spec for every ROM library and program |
| [projects/docs/src/dev/architecture.md](projects/docs/src/dev/architecture.md) | Project layout (core / common / forge / fabric), runtime layers, loaders |
| [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md) | Last reviewed upstream CC: Tweaked commit, what was ported / skipped, how to review the next range |
| `projects/docs/src/guide/performance.md`, `fast-programs.md` | Running GraalJS fast (servers); writing fast programs |

The checklists in `JS_MIGRATION.md` sometimes lag behind the code — verify against the source and tick items off
when you finish them.

## Build & test

JDK 25 is required (`JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64`), plus Node ≥ 20 for `tsc` and Babel (`npm ci`).

```sh
./gradlew :core:compileJava                      # core engine + APIs
./gradlew :core:test                             # all core tests
./gradlew :core:test --tests "dev.averagewebdev.ccpolyglot.lang.js.*"   # JS binding tests
./gradlew :core:processResources                 # transpiles src/ts → build/generated/romData (transpileTypeScript)
./gradlew :common:generateTsTypes                # .d.ts + module man references from @ScriptFunction javadoc → common/build/types/js
./gradlew :common:updateTsTypes                  # accept a change of the generated types (checked in, see below)
./gradlew :types-package:test                    # pack @cc-polyglot/types, type-check the example project against it
./gradlew :docs:buildDocs                        # the documentation website → projects/docs/build/site (live: npm run docs:dev)
./gradlew :docs:checkDocs                        # type-check the pages' ts/js blocks (`no-check` skips one)
./gradlew :common:compileJava                    # turtles, peripherals, shared MC code
./gradlew runGametest                           # in-game integration tests (Forge + Fabric, starts a server)
./gradlew :forge:runGametestWithCCTweaked        # the gametests with CC: Tweaked installed next to us (also :fabric:)
./gradlew :forge:runClient / :fabric:runClient   # in-game testing
```

Developing the bios / ROM in game: the `client` / `server` run configurations (Fabric and Forge) set
`-Dcc-polyglot.rom-dir=projects/core/build/generated/romData`, the build laid out as the mod's `data/cc_polyglot/`, so
`ComputerExecutor` loads `lang/js/bios.js` (`IMachine.Factory.biosDirectory()`) and mounts `/rom` from `rom/` (a
`FileMount`, read on every boot) instead of the mod's resources. Keep
`./gradlew :core:transpileTypeScript --continuous` running and `reboot` the computer after a change; only Java changes
need a restart. The gametest runs and the built jar use the resources.

CI (`.github/workflows/main-ci.yml`) runs `assemble`, `test`, `runGametest` and `runGametestWithCCTweaked` on Linux
and `:core:test` on Windows. Lua lint and the TeaVM web emulator are disabled (`TODO(polyglot)`, #17); the upstream
docs website (illuaminate, `:web:docWebsite`) is gone, the documentation becomes a VitePress site (#51).

- Gradle builds and especially `runGametest` are memory-hungry. Agents build through **`tools/gradle-agent.sh`**
  (from another worktree: the main checkout's copy by absolute path) instead of `./gradlew`:
  - It allows 2 builds at a time (`CC_POLYGLOT_GRADLE_SLOTS`) and waits for 6 GiB of free memory
    (`CC_POLYGLOT_GRADLE_MIN_FREE_MIB`); earlyoom on the dev machine kills java processes first, the user's client
    included.
  - `--exclusive` for `runGametest*`, `runClient` / `runServer` and `check` / `build`.
  - It always passes `--no-daemon`. **Never** run `./gradlew --stop`: it stops every Gradle daemon of the user,
    including a running `runClient` / `runServer` of theirs.
- New `@cc.*` / `@cc-r.*` javadoc tags used by the TypeScript doclet must be added to the hidden-tag list in
  `buildSrc/src/main/kotlin/cc-tweaked.java-convention.gradle.kts`, otherwise `:common-api:javadoc` fails in CI.
- **Types and docs (19.7):** the doclet (`projects/tsdoclet`, `dev.averagewebdev.ccpolyglot.doclet.ApiDoclet`) builds a
  neutral type model from the declarations alone (`ModelBuilder` → `ApiModel`: `ModuleDef`s with `FunctionDef`s per
  declared signature, `ParamDef`, `RecordDef` (options, events), `EnumDef`, `Type`) and renders it with the
  TypeScript backend (`dev.averagewebdev.ccpolyglot.lang.js.types.TypeScriptBackend`) into `common/build/types/js`:
  the `.d.ts` files and, per native module, `man/lib/<id>.md`, the reference part of its man page. The ROM build
  (`compile-ts.mjs`, the ROM tsconfig's `ccPolyglot.manModules`: page → native module) inserts it into the
  hand-written `man/lib/<module>.md` before `## See also`, so those pages hold prose, not function lists. The output
  is checked in at `projects/common/src/test/types/js`: `:common:checkTsTypes` (part of `check` and `:common:test`)
  fails on any difference; accept an intended one with `:common:updateTsTypes` and commit it (when two branches
  change the API, whoever merges second regenerates it).
- The `@cc-r.*` tags are **overrides of the TypeScript backend** (carried in the model as `Doc.overrides`, read only by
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
  (`ApiDocletTest` in `projects/tsdoclet`). Item/block/entity/fluid detail shapes are hand-written in
  `projects/core/src/ts/types/details.d.ts`.
- Events are `@Event` records (`CoreEvents`, `PeripheralEvents`) that make up the generated `EventMap` (plus an empty,
  augmentable `CustomEventMap` for `system.emit`). **Queue events through their record**
  (`computer.queueEvent(new CoreEvents.Timer(id))`; `queueEvent(Record)` exists on `IComputerAccess`,
  `AttachedComputerSet`, `IAPIEnvironment`, `Computer`, `ServerComputer`), never with a raw name and argument list, so
  the declaration and the queued arguments cannot drift. A varargs record (`record ComputerCommand(String... args)`)
  spreads its last component and becomes a rest element in `EventMap`.
- Every script-object type (modules and the objects their methods return) also gets a `<Name>Promises` interface;
  require-able modules additionally get `require("<module>/promises")` declarations.
- **Types package (19.9):** `projects/types-package` builds the npm package `@cc-polyglot/types` (version = the mod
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
- The ROM, the TS test fixtures and user projects are compiled by `projects/core/src/build/compile-ts.mjs
  --project <tsconfig>` (#47, #49):
  - tsc **only type-checks** (the ROM tsconfig sets `noEmit`, `module: preserve`, `esModuleInterop`,
    `isolatedModules`, `useDefineForClassFields`), while Babel compiles each file on its own in a worker.
  - `@babel/preset-typescript` strips the types (imports used only as types are elided, also without `type`:
    `elideTypeOnlyImports`); **`babel-preset-graaljs`** (`src/build/babel-preset-graaljs/`) does nothing else —
    native ES modules, modern syntax, no lowering, no runtime helpers; it refuses `module` / `exports` in an ES module.
    A file with TypeScript's `import = require` / `export =` becomes CommonJS (Babel's helpers inlined).
  - Source maps map straight to the `.ts` files; output paths follow `outDir` / `rootDir` like tsc's;
    `noEmitOnError` is honoured. A tsconfig that still has the old key `ccRhino` fails the build.
  - Outputs: the ROM `build/generated/romData` → jar `data/cc_polyglot/` (`rom/` = all of `/rom`,
    `lang/js/bios.js`), the engine fixtures `testJs` → test resources
    `ts-fixtures/`, the gametest programs `common/build/generated/testModJs`.
  - `GraalJSFeatureTest` pins GraalJS's native features and runs the compiled `features/` fixtures (checking nothing
    was lowered); `GraalJSRomTest` loads every ROM module.
  - Babel is a build-time npm devDependency only; the jar ships compiled JS.
- **Module syntax (#49):** sources use ES modules.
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
- Test programs are TypeScript too, type-checked (ROM strictness) against the ROM types and the generated `.d.ts`, and
  compiled by the same pipeline. Write new ones in TS, not JS:
  - `projects/core/src/test/ts/` → `:core:transpileTestTypeScript` → `build/generated/testJs`, on the test classpath as
    `ts-fixtures/…`. Feature fixtures and the ROM library tests in `stdio/` (`StdioLibraryTest` mounts
    `stdio/prelude.js` next to each program as `/test.js`; `stdio/bootstrap.d.ts` declares the test bios's `assert`).
  - `projects/common/src/testMod/ts/computer/` (`startup.ts`, `tests/<computer label>.ts`) →
    `:common:transpileTestModTypeScript` → `common/build/generated/testModJs/computer`, which the gametest runs copy
    onto the test computers (system property `cctest.computer-sources`; the `runGametest*`/`runTestClient` tasks
    depend on the transpile task). `types/test.d.ts` declares the gametest bios's `test` global.
  - JS snippets embedded in Java/Kotlin engine tests stay inline. A snippet that uses a top-level `await` needs
    `export {};` to be an ES module.
- **How the tests boot:**
  - `ComputerBootstrap.run` imports `/test.js` as a module of the root process; `ComputerBootstrap.runGraal` runs an
    ES module `/test.mjs` with the plain engine bios (resource `core/computer/test-bios.js`; no ROM globals); `TerminalHarness.boot` runs the real bios, OS
    and bash; `StdioLibraryTest` and `WebGlobalsHttpTest` read `ComputerBootstrap.fixtures()`, i.e. `ts-fixtures`.
  - Test programs use top-level `await` and the `/promises` forms. A blocking call blocks the whole process: no
    listener, timer or `'exit'` event runs meanwhile, so a parent must wait for its child's `'exit'` rather than poll
    `child.exitCode`.
  - The stdio tests run as the root process (pid 0). The root may not block on its own children's requests, so they
    use `service/promises` and the async `spawn` for `systemctl`.
  - Engine tests build a `HostMachine` running JS with `GraalJSMachineBuilder.build()` (and its `Recorder` probe
    API).
  - `ManagedComputers` gives the gametest computers GraalJS machines over the test bios (testMod resource `gametest/core/test-bios.js`); unlabelled ones get the real
    bios. `startup.ts` imports the test program, which may use top-level `await`.

## Where things live

| Area | Path |
|---|---|
| Kernel: per-computer process model — process table, sessions / groups, TTY foreground, signals, Ctrl+C / Ctrl+Z routing, CPU permit, watchdog; per-process `ProcessRuntime`; engine choice `cc-polyglot.engine` | `core/kernel/` (`Kernel`, `KernelProcess`, `Signal`, `ProcessRuntime`, `CpuPermit`, `Watchdog`), `core/computer/MachineEngines.java`; types `src/ts/types/kernel.d.ts`; tests `core/kernel/KernelTest`, `WatchdogTest`, `src/test/ts/stdio/kernel.ts` |
| Language-neutral contracts (19.1): the machine of a computer (`IMachine`, `MachineEnvironment`, `MachineResult`, `MachineException`, `MachineTimers`); the runtime contract (`LanguageRuntime.start(StartRequest)` → `ProcessRuntime`, `Stdio`, `ResourceLimits`; the exit code reported with `Kernel.exited`); languages as `ServiceLoader` providers (`LanguageProvider`, `LanguageProviders.installed()`) and the per-computer `LanguageRegistry` (`Kernel.languages()`; `resolve(path, firstLine)`: registration → shebang → extension → main language, D7). `LanguageProvider.create` may throw `MachineException`, `warmUp()` loads the engine at server start; `LanguageRuntime.newGuest(HostProcess)` (19.2) makes a process's guest. The kernel starts every process through them (19.5): `Kernel.spawn` creates it, `Kernel.start(pid, Exec)` resolves the program (`IMachine.firstLine`; a shebang naming no language → `ENOEXEC`, `ExecFormatException`), takes the runtime from `IMachine.runtime(provider)` and calls `LanguageRuntime.start`; the stream table (`Kernel.stream(pid, Stdio)`) holds the native handles behind `Stdio.Tty` / `Stdio.Pipe` while a process uses them. Core's tests install a second language, `lang.test` (`TestProvider`, `.test`; programs are Java lambdas in `TestPrograms`, a virtual thread per process off the shared host) | `core/machine/`; the JS provider `lang/js/` (`JsProvider`, id `js`, `.js .mjs .cjs`, names `js node`; registered in `src/main/resources/META-INF/services/…LanguageProvider`, which the Forge jar keeps; its runtime is `lang.js.JsRuntime`, loaded through `TruffleLoader` by name); tests `core/machine/LanguageRegistryTest`, gametest `graaljs_test.languages` (`GraalJS_Test`); the test language `src/test/java/…/lang/test/` (registered in `src/test/resources/META-INF/services`), cross-runtime test `core/computer/StdioCrossRuntimeTest` |
| Layer rules (19.1): `core.kernel`, `core.machine`, `core.host` (not `core.host.truffle`) and `core.apis` use no `org.graalvm`, no `core.engine`, no `lang.*`; `core.host.truffle` no `lang.*`; no `lang.<a>` a `lang.<b>`; only `lang.*` and `core.host.truffle` use `org.graalvm` (19.4). Checked on the bytecode of `:core` and `:common` (ASM; inlined constants are not seen); known violations in an allow-list that may only shrink (a stale entry fails too; empty since 19.4) | `projects/common/src/test/java/dev/averagewebdev/ccpolyglot/ArchitectureTest.java` |
| Shared engine host (19.2): a process per virtual thread and its loop, parking, the permit, signals, timers; the computer thread lends its slot (gate + quiescence); watchdog, heap guard. Language-neutral (no polyglot types): a process's language side is a `Guest`, made by the main language's `LanguageRuntime.newGuest` (the machine creates the runtime once from `Kernel.languages()`). Everything the bindings use is public, as they live in another class loader. Truffle platform (`core.host.truffle`): the shared `Engine` and the sandboxed context builder (`TruffleEngine`), loading GraalJS in its own class loader (`TruffleLoader`, option C: `core.host.truffle` and the runtime's package tree, `lang.js` without `JsProvider`, are defined by it) | `core/host/` (`HostMachine`, `HostProcess`, `Guest`, `HostWatchdog`, `HeapGuard`, `NativeError`: `Throwable` → `ScriptError`), `core/host/truffle/` (`TruffleEngine`, `TruffleLoader`); tests `core/host/HostMachineTest`, `HeapGuardTest` |
| GraalJS binding: a context per process from the shared `Engine`; the JS binding (`JsGuest`, the `Guest`; `JsBridge`, `JsValues`, `runtime.js`); per computer `JsRuntime` (the guests, the ES module caches); the `js.*` options and the warm-up (`JsContexts`); host bridge, values; the JS runtime (`require`, `process`, timers) | `lang/js/` (`JsRuntime`, `JsGuest`, `JsBridge`, `JsValues`, `JsContexts`; ES modules in `lang/js/modules/`: `ModuleFileSystem`, `ModulePath`, `ModuleFormat`, `ModuleSources`, `JsModules`; `RomCache`: what the loader learnt about the ROM's files, shared per ROM mount), resource `lang/js/runtime.js`; tests `lang/js/GraalJSProcessTest`, `GraalJSSandboxTest`, `lang/js/modules/ModuleFileSystemTest`, `lang/js/GraalJSModulesTest`, gametest `GraalJS_Test` (`runGametest`); process limit `CoreConfig.maxProcesses` |
| Event loop of a process (tasks, timers, immediates, microtasks, blocking host calls) | `core/host/HostProcess.java` (loop, park, tasks), `HostMachine.java` (routing events, quiescence), `lang/js/runtime.js` (JS side) |
| Node timers (`setTimeout` & co., #45): `internal/loop` (GraalJS `runtime.js` over `HostProcess` timers), ROM `timers` / `timers/promises` | `lang/js/runtime.js`, `core/host/HostProcess.java`, `core/machine/MachineTimers.java` (tick clock, `computer/Environment`), `src/ts/rom/lib/timers.ts`, `timers/promises.ts`; types `src/ts/types/timers.d.ts` |
| Job lifetime / keep-alive (#46): keep-alive handles (`internal/loop.handle`), a process ends when its loop runs out of ref'd work; jobs, `child_process` (`run`) | `lang/js/runtime.js`, `core/host/HostProcess.java`, `src/ts/rom/lib/internal/tty.ts` (`run`, `Job`), `rom/lib/child_process.ts`, `rom/bin/bash.ts`, `rom/os/index.ts` |
| Process model (#68): job streams (TTY / pipe / file), signals, process groups, sessions, foreground per TTY, Ctrl+Z (decided by the kernel; the jobs' JS state stays in the ROM) | `src/ts/rom/lib/internal/tty.ts` (`Job`, `kill`, `killGroup`, `runForeground`), `internal/stream.ts`, `process.ts`, `child_process.ts`, `rom/bin/bash.ts`; native pipes `PtyAPI.createPipe` (capacity `CoreConfig.pipeCapacity`; `write()` false + `'drain'` via `pipe_drain`), Ctrl+Z `LineDiscipline` → `tty_suspend` |
| Services (#68): units, manager, `service` module, `systemctl`, boot | `src/ts/rom/lib/internal/services.ts`, `rom/lib/service.ts` (+ `service/promises.ts`), `rom/os/bin/systemctl.ts`, `rom/os/index.ts`; types `src/ts/types/service.d.ts`; tests `src/test/ts/stdio/{jobs,services}.ts` |
| `require()` resolver + module cache (`require.uncached`, `require.resolve`), ES module loader | `lang/js/JsGuest.java`, `runtime.js`, `lang/js/modules/` (`ModuleFileSystem.java`, `JsModules.java`: ROM core modules, hardware gate) |
| Java ⇄ JS value conversion (19.4): every argument is converted eagerly, on the process's thread, into a `ScriptValue` (`ValueArguments`, the neutral `IArguments`; `get` is its `toJava()`), a `@Cloned` parameter as a structured clone (functions → `DataCloneError`); results go through `ScriptValue.from`; returned Java objects come back as `Handle`s, so they can be passed on (`send()`) | `lang/js/JsValues.java`, `core/methods/ValueArguments.java`, core-api `scripting/Cloned.java` (collected per method into `NamedMethod.cloned` by `Generator.clonedArguments`) |
| `internal/kernel` (19.4): a declared API over `HostMachine` (made by it, registered as `internal/kernel`; caller from `Kernel.caller()` → `HostMachine.caller()`), `spawn` / `start` / `waitpid` / `send` / `setOutput` …; hand-written types, no `@cc.module` | `core/apis/KernelAPI.java`, types `src/ts/types/kernel.d.ts` |
| Wrapping returned Java objects with script methods (handles, dynamic objects), Java method → JS function, the `/promises` flavours, `ScriptError` → JS error class, per-language names | `lang/js/JsBridge.java`, `core/host/NativeError.java` (`Throwable` → `ScriptError`) |
| Resource limits: the same `CoreConfig` limits as context options (`JsContexts.newContext`; buffers in bytes, also resizable / shared), call depth = the thread stack (`-Xss`), watchdog (`HostWatchdog`), heap guard, `max_processes`; tests `GraalJSResourceLimitTest`, `GraalJSProcessTest`, `host/HostMachineTest`. Packaging: `:core` only compiles against GraalJS, the mod jars carry it as resources for `TruffleLoader` on Forge and Fabric (`buildSrc/.../cc-tweaked.graaljs-bundle.gradle.kts`, `-PgraaljsIsolated=false` = jar-in-jar). Guides `projects/docs/src/guide/performance.md` (servers), `fast-programs.md` (programs) | `lang/js/JsContexts.java`, `core/host/HostWatchdog.java`, `HeapGuard.java`, `core/host/truffle/{TruffleEngine,TruffleLoader}.java`, benchmarks `lang/js/GraalJSStartBenchmark` and `computer/ProgramStartBenchmark` (a program typed into bash): `CC_POLYGLOT_BENCHMARK=1`, measure with `-PnoCoverage` (no coverage agent) and `--rerun` |
| Node-style stdio: `process`, `console`, `util`, `readline` (+`/promises`), `tty` streams, `term` (Term), job control | `projects/core/src/ts/rom/lib/` (`tty.ts`, `term.ts`, `internal/tty.ts`, `internal/keys.ts`, `internal/globals.ts`, `internal/emitter.ts`); types in `src/ts/types/{process,console,util,readline,tty,term}.d.ts` |
| ROM helpers: Node-style errors and argument validators (internal), escape sequences (`CSI`), `geometry` (`Point`, `Vector`), `color` (`Color`) | `rom/lib/internal/errors.ts`, `internal/validators.ts`, `internal/csi.ts`, `rom/lib/geometry.ts`, `rom/lib/color.ts`; types `src/ts/types/{geometry,color}.d.ts` |
| Native TTYs: pipes, line discipline, terminal emulator, input encoder, screen consoles; `internal/pty`, `screen` modules | `core/tty/` (`Pipe`, `LineDiscipline`, `Tty`, `TerminalEmulator`, `InputEncoder`, `Screen`), `core/apis/tty/`, monitor: `common/.../peripheral/monitor/ServerMonitor.java` |
| Event bus (`system.on/once/off/emit` over `internal/events`, native-name registry) | `lang/js/runtime.js` (`internal/events`, `emit`), `core/host/HostMachine.java` (routing, clones per process), core-api `scripting/Events.java`, `src/ts/rom/lib/system.ts`; types `src/ts/types/internal_events.d.ts` |
| Module layout (#62): `internal/<name>` natives, ROM wrappers, ROM core modules, hardware gate | `lang/js/JsGuest.java` (registration), `JsModules.java` (`ROM_CORE_MODULES`, `HARDWARE_MODULES`), `src/ts/rom/lib/{fs,redstone,rs,screen,async,turtle,pocket,commands}.ts` (+ `/promises`), `events.ts`, `os.ts`, `path.ts`; tests `src/test/ts/stdio/{modules,exports}.ts` |
| Core APIs (`internal/fs`, `internal/system`, `internal/http`, `internal/peripheral`, `internal/redstone`, `internal/screen`) | `projects/core/src/main/java/dev/averagewebdev/ccpolyglot/core/apis/` |
| Native codecs (#66): `internal/codec` — UTF-8 (WHATWG decoder, streaming), Latin-1 / windows-1252, base64 (`atob` forgiving + ES2026 `fromBase64` modes), hex, DFPWM `Encoder`/`Decoder` (state per stream, bit-compatible with the speaker); non-blocking, types hand-written | `core/apis/CodecAPI.java`, pure Java in `core/codec/` (`Utf8`, `Utf8Decoder`, `SingleByte`, `Base64`, `Hex`, `Dfpwm`), types `src/ts/types/codec.d.ts`; tests `core/codec/*Test`, `CodecAPITest` |
| Device programs (M6): `/rom/bin/turtle` (`go turn refuel tunnel excavate stripmine craft dance`; stripmine's logic in `rom/lib/internal/stripmine/`, tested against a simulated world in `src/test/ts/stdio/stripmine.ts`), `/rom/bin/command` (`commands exec`), `equip` / `unequip` (turtle + pocket), `eject` / `umount`; device directories on `PATH` only on that device (`rom/os/index.ts`); energy helpers `absorbUntil` & co. in `turtle` | `src/ts/rom/bin/{turtle,command}/`, `rom/bin/{equip,unequip}.ts`, `rom/os/bin/{eject,umount}.ts`, `rom/lib/internal/{program,turtle_work,equip}.ts`, `rom/lib/turtle.ts`; tests `src/test/ts/stdio/devices.ts` (wrong device), gametests `Turtle_Programs_Test` / `Devices_Test` / `Pocket_Programs_Test` + `testMod/ts/computer/tests/*programs_test*`, `devices_test.*` |
| Web-standard globals (M2, #67): encoding / base64 / hex, DOM events + abort, URL, structuredClone, fetch, WebSocket | `src/ts/rom/lib/internal/{encoding,dom,url,structured_clone,fetch,websocket}.ts`, installed lazily by `internal/globals.ts`; types `src/ts/types/web.d.ts`; tests `src/test/ts/stdio/{encoding,abort,url,structured-clone}.ts` (`StdioLibraryTest`) and `fetch.ts`, `websocket.ts`, `fetch-disabled.ts` against the Kotlin test server (`core/apis/http/HttpServer.kt`, `WebGlobalsHttpTest`) |
| Devices (#61): ids (`DeviceIds`), one registry for direct and wired devices, `/dev`, ROM `peripheral`, OS registry, the bell | `core/apis/PeripheralAPI.java`, `core/filesystem/DevMount.java`, `common/.../shared/computer/core/DeviceIds.java` (`ServerComputer.deviceId`, `WiredModemLocalPeripheral`, `WiredModemPeripheral`, `MonitorBlockEntity.keepDeviceIds`, `shared/util/IDAssigner.java`, `{forge,fabric}/.../shared/platform/DeviceIdAttachment.java`; tests `DeviceIdsTest`, `IDAssignerTest`, gametest `Device_Ids_Test`), `src/ts/rom/lib/peripheral.ts`, `internal/devices.ts`, `rom/os/index.ts`; types `src/ts/types/peripheral.d.ts` |
| Scripting API for addon mods (`@ScriptFunction`, `@ScriptName`, `MethodResult`, `Result`, `Outcome`, `ScriptError`, `TaskCompletion`); the value model (`ScriptValue`: `Absent`, `Bool`, `Int`, `Float`, `Text`, `Bytes`, `ListValue`, `MapValue`, `Callable`, `Handle`); declared signatures (#82: `ArgumentError`, `ScriptCallback`, `@Skippable`, `@Wraps`, `@ScriptOptions`, `constraint/`) | `projects/core-api/src/main/java/dev/averagewebdev/ccpolyglot/api/scripting/` (+ `value/`, `constraint/`); generator `core/asm/` (`Generator`, `Signature`, `UnionParam`), `core/util/Constraints.java`, Node wording `lang/js/JsArgumentErrors.java`, callbacks `JsCallback.java` (+ `HostProcess.post`); tests `api/scripting/value/ScriptValueTest`, `core/asm/SignatureTest`, `lang/js/GraalJSScriptErrorTest`, `GraalJSFsAPITest`, `GraalJSProcessTest` (callbacks), `projects/tsdoclet` `ApiDocletTest`, benchmarks `lang/js/ValueBenchmark`, `lang/js/FsCallBenchmark`, `lang/js/PipeWriteBenchmark` |
| Turtle API + command queue (entries per process, dropped when it ends) | `projects/common/.../shared/turtle/apis/TurtleAPI.java`, `turtle/core/TurtleBrain.java` (`QueueWatcher`), `TurtleCommandQueueEntry` |
| Facing and compass (#93): `turtle.getFacing()` / `pocket.getFacing()` (yaw / pitch) only with a compass or a wireless modem equipped (`ERR_NO_COMPASS` otherwise; both modem recipes contain a compass); the compass upgrade (turtle sides, pocket back; recovery compass pocket only) is the `compass` peripheral with `getTarget()` | `common/.../shared/peripheral/compass/CompassPeripheral.java`, `turtle/upgrades/TurtleCompass.java`, `pocket/peripherals/PocketCompass.java`, `pocket/apis/PocketAPI.java`, `pocket/core/PocketHolder.java` (`yaw` / `pitch`); gametests `Turtle_Test.Facing_needs_compass` / `Compass_target`, `Pocket_Computer_Test.Facing_on_lectern` |
| Item containers (#86): `ItemContainer` (upstream's, replaces `ContainerTransfer`) over vanilla `Container`s, NeoForge `IItemHandler` and Fabric `Storage` (storages without slots, a bundle, count their views as slots); the inventory logic is shared in `AbstractInventoryMethods` (the loaders only find the container). `excavate` / `stripmine` dig into equipped or carried shulker boxes (`internal/turtle_stash`: the side without the pickaxe, full boxes swapped for the next, else the pickaxe swapped out for a moment) | `common/.../shared/platform/{ItemContainer,PlatformHelper}.java`, `peripheral/generic/methods/AbstractInventoryMethods.java`, `{forge,fabric}/.../shared/platform/{Forge,Fabric}ItemContainer.java`, `PlatformHelperImpl`; ROM `rom/lib/internal/turtle_stash.ts`; tests `ItemContainerContract` (`ForgeItemContainerTest`, `FabricItemContainerTest`), `src/test/ts/stdio/stripmine.ts` (shulker boxes), gametest `Turtle_Programs_Test.Excavate_shulker` |
| Turtle equipment (#81): one upgrade `cc_polyglot:equipment` for every item that holds items, fluids or energy (`TurtleEquipment.isUpgradeItem` asks the loader's item capabilities; `isItemSuitable`: not tag `turtle_equipment_excluded`; from a stack `UpgradeManager.get` takes one item, components and all). The upgrade keeps the whole item (`UpgradeData` `item`, `UpgradeHandle`, upstream's A1 shape); old `cc_polyglot:<colour>_shulker_box` / `cc_polyglot:tank` upgrades are rewritten on load (`LegacyTurtleUpgrades`). The `turtle_equipment` peripheral (`EquipmentPeripheral`, an `IDynamicPeripheral`) has the generic `inventory` / `fluid_storage` / `energy_storage` methods of the equipped item (`Equipment{Inventory,Fluid,Energy}Methods` on an `EquippedItem` target, containers resolved per call, changes written back through `UpgradeHandle.setItem`) plus turtle extras: `pushItemsToTurtle` / `pullItemsFromTurtle`, `pushEnergyToTurtle` / `pullEnergyFromTurtle` (explicit only, no charging on its own), the tank's `pump*` / `pour*` / `fill` / `drain` / `refuel` (D9 codes `ERR_TURTLE_NO_SPACE` / `PROTECTED` / `OBSTRUCTED` / `NOT_FUEL`). Other devices reach the item through `PlatformHelper.get{Container,FluidContainer,EnergyStorage}(IPeripheral)`. The fluid tank (`cc_polyglot:tank`, 8000 mB, item component `tank_contents`, recipe copper + glass + bucket) is also a block (`TankBlock`, `TankBlockEntity`; contents kept through the component, loot `copy_components`, pick block): fluid capability on every side (`ForgeTankFluidHandler` / `FabricTankBlockStorage` over `TankContents.Holder`, shared with the item), buckets via `PlatformHelper.interactWithFluidBlock`, comparator 0 / 1 + 14 × fill, the fill drawn by `TankBlockEntityRenderer` (`ClientPlatformHelper.getFluidLook`); hand-written blockstate and block model. Shulker boxes and the tank keep their slab models (`TurtleEquipmentModeller`), other block items are a small copy of their model at the side, other items flat; the turtle is named after the item (`UpgradeBase.getAdjective(ItemStack)`; "Equipped" for an empty name or one over 24 characters). `refuel --tank` / `--battery` | `common/.../shared/turtle/equipment/`, `turtle/upgrades/TurtleEquipment.java`, `impl/{UpgradeManager,LegacyTurtleUpgrades,UpgradeHandleImpl}.java`, `turtle/items/{TankItem,TankContents}.java`, `shared/tank/`, client `render/TankBlockEntityRenderer.java`, client `turtle/TurtleEquipmentModeller.java`, `{forge,fabric}/.../shared/platform/PlatformHelperImpl.java`; test items `cctest:battery` and the stacking `cctest:energy_cell` (`forge` `BatteryEnergy`, `fabric` `TestMod`); ROM `rom/bin/turtle/refuel.ts`; gametests `Turtle_Test.Storage_push_pull` / `Tank_pump_pour` / `Battery_refuel` / `Equip_from_stack` (+ `turtle_test.*.ts`) / `Equipment_crafted_keeps_contents` / `Equipment_crafted_from_stack` / `Tank_place_and_dig` / `Tank_bucket_and_comparator` / `Tank_fluid_storage` |
| Mechanical hand (#81): tool upgrade `cc_polyglot:mechanical_hand` (item `mechanical_hand`, type `hand`) acting with the selected slot's item through the turtle's fake player, which holds the turtle's inventory meanwhile (drops are collected into it; `unloadInventory` puts leftovers back or drops them). `use(side?, { sneak?, ticks? })` / `dig(side?, { force? })` (`TurtleAPI.UseOptions` / `DigOptions` → `TurtleHand.Options`, passed by `TurtleToolCommand`; `force` only with a hand): entity (`interactWithEntity`), then the block in front or behind an empty space (`ServerPlayerGameMode.useItemOn`, so sneaking and both loaders' events are vanilla's; blocks of tag `cc_polyglot:turtle_hand_cannot_use` are clicked as if sneaking), then the air (`gameMode.useItem`; food / drink refused, aimed items refused by `needsAiming`: bow / crossbow / spear animations, `ProjectileWeaponItem`, `ProjectileItem`, item tag `turtle_hand_cannot_use`). An item left in use continues as a `HeldUse` (`ActiveCommand`): each tick loads the inventory, `LivingEntity.updatingUsingItem` (widened by AW / AT), releases at `ticks` (a brush stops when the block is no longer brushable), unloads with `unloadInventory(turtle, true)`, so the inventory looks unchanged between ticks. `dig` timed by `TimedDig`, only when `hasCorrectToolForDrops` unless `force`, `attack` with the item's attribute modifiers (`TurtleTool.attackEntity`); the item always wears | `common/.../shared/turtle/upgrades/TurtleHand.java`, `turtle/core/{TurtleToolCommand,TurtleBrain}.java`, `turtle/apis/TurtleAPI.java`, `cc_polyglot.accesswidener`, `forge/.../accesstransformer.cfg`; man `man/lib/turtle.md`; gametests `Turtle_Test.Hand_*` |
| Generic storages (#81): `inventory`, `fluid_storage`, `energy_storage` on blocks of any mod, on both loaders (Fabric: Transfer API + TR Energy, mB / FE 1 : 1); `pushEnergy` / `pullEnergy`, read side `getTanks` / `getCapacity` / `getFluidLimits` / `getEnergyLimits`; test block `cctest:storage_test` (tank + energy) in both test mods | `common/.../peripheral/generic/methods/Abstract{Inventory,Fluid,Energy}Methods.java`, `{forge,fabric}/.../peripheral/generic/methods/{Inventory,Fluid,Energy}Methods.java` (Fabric lookups in `CCPolyglot`), `shared/platform/FluidContainer.java`, `FabricFluidContainer`; test block `common/src/testMod/.../gametest/core/StorageTestBlock{,Entity}.java` + `forge` `StorageTestCapabilities` / `fabric` `StorageTestStorages`; gametest `Inventory_Test.Fluid_and_energy_storage` (+ `inventory_test.fluid_and_energy_storage.ts`) |
| Item components in the details (#81): the patch of a stack as `components` (id → value through the component's codec with `RegistryOps` over `JavaOps`), `componentsOmitted` for encoding failures and what is over the limits (depth 16, 1024 values per component, 4096 per item); item component tag `cc_polyglot:hidden_item_components` (`CCPolyglotTags.ItemComponents.HIDDEN`, written by `TagProvider.itemComponentTags` as a plain `TagFile`) never shown; server option `item_components`; the `nbt` hash stays | `common/.../shared/details/ItemComponentDetails.java` (registered next to `ItemDetails` in `ModRegistry`), types `src/ts/types/details.d.ts`, `projects/docs/src/reference/item-details.md`; tests `shared/details/ItemComponentDetailsTest`, gametest `Inventory_Test.Item_components` |
| Turtle tools (#81): every vanilla tool tier (wooden … netherite; `diamond_*` keep their `minecraft:` ids) and shears as tool upgrades with `allowEnchantments`; the fake player holds the real stack, so enchantments work as in a hand (Sweeping Edge, curses do nothing); a tool digs only what it can harvest (`hasCorrectToolForDrops`), shears shear `Shearable` mobs on attack (`PlatformHelper.interactWithEntity`). Durability: `turtle.tool_durability` `never` / `when_enchanted` (default) / `always`; Mending repairs from the XP orbs of the action (`DropConsumer.captureExperience`, the rest is spawned again). Fluids through `FluidContainer` (mB; NeoForge `IFluidHandler`, Fabric `Storage<FluidVariant>` at 81 droplets per mB). Other mods' tools: the upgrade `cc_polyglot:tool` (type `generic_tool`, `GenericTurtleTool`) for any item with the `minecraft:tool` component or in `c:tools`, not tag `turtle_tool_excluded` (default: ranged weapons, fishing rods, shields; such an item with a capability is equipment); keeps the whole item (`UpgradeHandle`), before equipment (`TurtleEquipment.isItemSuitable` refuses tools), named after the item. Energy tools are charged from the turtle (`TurtleTool.charge`: before dig / attack / use and on each `TimedDig` tick via its `eachTick`, up to `turtle.tool_charge` FE, paid with `TurtleUtil.withdrawEnergy`). `turtle.isMiningTool(side | slot)` (overloads; `TurtleTool.isMiningTool`: `minecraft:pickaxes`, `c:tools/mining_tool`, or the tool component harvests stone) is what `internal/turtle_stash` looks for; test item `cctest:energy_drill` (`EnergyDrillItem`, 100 FE per block) | `common/.../shared/turtle/upgrades/{TurtleTool,GenericTurtleTool}.java`, `shared/util/DropConsumer.java`, `shared/platform/FluidContainer.java`, `{forge,fabric}/.../shared/platform/{Forge,Fabric}FluidContainer.java`, `ForgeTankFluidHandler` / `FabricTankStorage`, datagen `TurtleUpgradeProvider` (tag `cc_polyglot:turtle_shears_harvestable`); gametests `Turtle_Test.Dig_*` / `Attack_*` / `Shears_*` / `Equip_enchanted` / `Generic_tool_upgrade` / `Energy_tool_*` / `Mining_tool_slot` (+ `turtle_test.mining_tool_slot.ts`) |
| Multi-tick turtle commands (#81): a command's `execute` may hand the rest of its work to `TurtleBrain.continueOver(ActiveCommand)` (returns a placeholder result); the brain then ticks it (`tick()` → `null` = not done) before anything else, the queue waiting (strict FIFO), and completes its task with the result. Aborted (`abort()`, no `task_complete`) when its process ends or the kernel closes (`QueueWatcher` → `abortRequest`), the turtle unloads (`TurtleBlockEntity.unload` → `abortActive`) or `tick()` throws (failed). Nothing is persisted. `TimedDig`: a player's progress per tick × 4/3 (`TurtlePlayer.destroyProgress`: Efficiency, on ground, no Haste / water) × `turtle.dig_speed` % (0 = at once), at least one tick; the dig's swings are cosmetic (`TurtleBrain.playCosmeticAnimation`: the queue does not wait for them); cracks via `destroyBlockProgress` (negative breaker ids), "The turtle moved" / "The block changed" / "The item changed" | `common/.../shared/turtle/core/{ActiveCommand,TimedDig,TurtleBrain,TurtlePlayer}.java`, `turtle/upgrades/TurtleTool.java` (`dig` → `breakBlock`), `turtle/blocks/TurtleBlockEntity.java`, `config/{Config,ConfigSpec}.java`; gametests `Turtle_Test.Dig_takes_time` / `Dig_speed_zero` / `Kill_aborts_dig` (+ `turtle_test.kill_aborts_dig.ts`) |
| Turtle energy (FE / Tech Reborn Energy) | `forge|fabric/.../shared/turtle/TurtleEnergyStorage.java`, `TurtleBrain.pushEnergy` |
| Documentation website (#51): VitePress, hand-written pages in `src/` (`guide/`, `reference/`, `dev/`), config and theme in `.vitepress/`; `:docs:buildDocs` (part of `assemble`, `check`, `test`; fails on dead links), `npm run docs:dev`. API reference: language-neutral pages by hand in `src/api/` (a `## name {#id}` section per member; seeded by `npm run docs:seed-api`, marked `<!-- seed -->` until rewritten), language blocks from `build/api/<lang>.json` (`scripts/extract-ts.mjs` over `@cc-polyglot/types`) and the fragments `lang/<lang>/`, language switch in the nav bar; program reference from `/rom/commands.json`, the builtins and the man pages (`scripts/extract-programs.mjs`). Checks: `checkApiDocs` (every member has a section, nothing else), `checkDocs` (code blocks type-check) | `projects/docs/` (`.vitepress/{api,programs}.mts`, `scripts/`), dev page `src/dev/documentation.md` |
| Types package (19.9): npm `@cc-polyglot/types` from the generated and the hand-written types, tsconfig base, example-project test, publish workflow | `projects/types-package/` (`build.gradle.kts`, `src/package/`, `src/test/example/`, `src/test/check-example.mjs`), `.github/workflows/publish-types.yml`, guide `projects/docs/src/guide/editor.md` |
| Type model and backends (19.7): Javadoc → neutral model → `.d.ts` + module man references; checked-in copy | `projects/tsdoclet/` (`doclet/`: `ApiDoclet`, `ModelBuilder`, `ApiModel` & co.; `lang/js/types/TypeScriptBackend`), test `ApiDocletTest`; output `common/build/types/js`, golden `common/src/test/types/js` (`:common:checkTsTypes` / `updateTsTypes`); man pages combined in `core/src/build/compile-ts.mjs` (`manModules`) |
| TS → JS compiler (tsc type-check + Babel emit), `babel-preset-graaljs` (types stripped only) | `projects/core/src/build/compile-ts.mjs`, `src/build/babel-preset-graaljs/`; feature matrix: `lang/js/GraalJSFeatureTest.java` + `src/test/ts/features/`; every ROM module loads: `core/computer/GraalJSRomTest.java` |
| Pixel graphics (#90): `canvas` (`Canvas` over a display's pixel framebuffer, 6 × 9 pixels per cell; drawing into its own `Uint8Array` of palette indices, `render()` sends the changed rectangle; text in the font from `getFont()`; no fallback: `ENODEV` without a display); the `clock` game | `src/ts/rom/lib/canvas.ts`, `rom/lib/internal/canvas/color.ts`, `rom/games/clock.ts`; types `src/ts/types/canvas.d.ts`; man `man/lib/canvas.md`; tests `src/test/ts/stdio/canvas.ts` (`StdioLibraryTest.canvas`), `computer/StdioFramebufferTest` (clock) |
| Direct display mode (#91): a pixel framebuffer per screen console and per monitor (`Terminal.CELL_WIDTH` × `CELL_HEIGHT` = 6 × 9 pixels per cell, one palette index per pixel, own palette; shown instead of the TTY, which renders on off screen). A `Terminal` has an optional pixel layer (`getPixels` / `setPixels`, `getPixelVersion`) that `DisplayCopy` copies onto the display; `TerminalState` sends it nibble-packed and deflated (`PixelCodec`, a whole frame at most once per tick; sizes in `PixelSyncBenchmark`); the client draws it as a texture (`TerminalPixels`: GUI, pocket, lectern, monitors). `TtyHandle.openFramebuffer` checks the caller (foreground group, `EPERM` / `EBUSY` / `ENODEV`), `FramebufferHandle` (`setPixels` with stride, `getPixels`, `fill`, `clear`, palette, `getFont` from `TerminalFont`) releases on the holder's end / kernel close and hides while it is stopped (`Kernel.ProcessWatcher`); the visible console / monitor buffer is copied onto the display once per tick (#57 A) | `core/tty/Framebuffer.java`, `DisplayCopy.java`, `Screen.java` (`Console.openFramebuffer`, `tick`), `core/terminal/{Terminal,TerminalFont}.java`, `core/apis/tty/{TtyHandle,FramebufferHandle}.java`, `core/kernel/Kernel.java` (watchers), `common/.../computer/terminal/{TerminalState,PixelCodec}.java`, `common/.../peripheral/monitor/ServerMonitor.java` (`tick`), client `render/text/TerminalPixels.java`; tests `core/tty/ScreenTest`, `computer/StdioFramebufferTest`, `ScreenDrawBenchmark`, common `TerminalStateTest`, `PixelSyncBenchmark`, gametest `Monitor_Test.Framebuffer_shows_pixels` |
| Mouse in pixels (#91 follow-up): every mouse position is a pixel of the display's 6 × 9-per-cell grid from the client on (`ComputerInput` / `MouseEventServerMessage`, 0-based; `TerminalWidget`: one GUI unit = one pixel, the lectern's ray hit, the standalone emulator; monitors from the block hit in `MonitorBlockEntity.monitorTouched`). `InputEncoder.mouse` reports cells (X10 / SGR, a drag within a cell is dropped) or pixels once the program asked for xterm's SGR-Pixels (`CSI ? 1016 h`, `TerminalEmulator.MouseEncoding`; the encoding set last wins), with or without a framebuffer; `Tty.mousePixels()` / `TtyHandle.isMousePixels()` tell the ROM, whose decoder then gives `x` / `y` in pixels with `pixels: true` (`decodeInput(data, { mousePixels })`, `stdin.isMousePixels()`). `CSI.mouse(true, { pixels: true })`; `canvas.on('mouse')` switches it (and raw mode) on for its first listener and off for its last / `close()`. `monitor_touch` carries `pixelX` / `pixelY` after the cell. Hover (any-event tracking, `CSI ? 1003 h`): `Terminal.getMouseMotion()` (synced in `TerminalState`'s mouse flags) tells the client, which then sends at most one `MOVE` per client tick and only to another pixel (`TerminalWidget.update`, the lectern's crosshair in `PocketComputerLecternScreen.tickInput`; no button held); `ComputerInput.mouseMove` (`UserComputerInput` drops a move to the same pixel, turns it into a drag while a button is held) → `InputEncoder.Mouse.MOVE` (code 35, only in 1003, a move within the same cell / pixel dropped). Monitors have no hover (1003 there = 1002). ROM: `CSI.mouse(true, { move: true })`, stdin `'mouse'` with `action: 'move'`, `button` undefined; `canvas.on('mousemove')` switches 1003 on for its first listener ('mouse' never gets moves) | `core/tty/{InputEncoder,TerminalEmulator,Screen,Tty}.java`, `core/input/{ComputerInput,UserComputerInput}.java`, client `gui/widgets/TerminalWidget.java`, `gui/PocketComputerLecternScreen.java`, `common/.../peripheral/monitor/{MonitorBlockEntity,ServerMonitor}.java`, `PeripheralEvents.MonitorTouch`, ROM `rom/lib/internal/{keys,csi,stream}.ts`, `tty.ts`, `term.ts`, `canvas.ts`; tests `InputEncoderTest`, `TerminalEmulatorTest`, `ScreenTest`, `StdioFramebufferTest` (harness `pixelDown` / `pixelDrag` / `pixelUp` / `pixelScroll` / `pixelMove`, `mouseMotion()`), `UserComputerInputTest`, common `TerminalStateTest`, `src/test/ts/stdio/tty.ts`, gametest `Monitor_Test.Touch_reports_pixels` |
| `image` (pixels, lines, boxes, .nfp / .nft on a Term), `Term.tabulate` / `page`, `system.gameDate` (#63), the `js` REPL (#3, #42) | `src/ts/rom/lib/image.ts`, `rom/lib/term.ts`, `rom/lib/system.ts`, `rom/os/bin/js.ts` (evaluator `rom/lib/internal/repl.ts`; tests `stdio/repl.ts`, `StdioReplTest`); types `src/ts/types/{image,term,system}.d.ts` |
| vi editor (#10): program, and the editor core without a terminal (buffer + undo, motions, Normal / Visual modes, registers + macros, marks, search, ex commands, Insert-mode completion, view); the syntax highlighter shared with `edit` (a language per file type, line by line with a carried state, cached per line) | `src/ts/rom/bin/vi.ts` (`vim.ts`), `bin/edit.ts`, `src/ts/rom/lib/internal/vi/` (`buffer.ts`, `editor.ts`, `normal.ts`, `motions.ts`, `registers.ts`, `search.ts`, `ex.ts`, `complete.ts`, `view.ts`, `tabs.ts`), `lib/internal/syntax/` (`index.ts`: `Highlighter`, `detectLanguage`, `SYNTAX_COLORS`; `javascript.ts`, `json.ts`, `shell.ts`, `markdown.ts`); man `man/{vi,vim,edit}.md`; tests `src/test/ts/stdio/vi.ts`, `syntax.ts` |
| Program state (#95): `storage` (+ `/promises`) — values replaced atomically (`.<file>.tmp` + rename, fallback on load), journals (append-only lines, cut back once 25 % over `limit`), lock files (pid + start time, free once the process ended); relative names under `/var/lib`. Both flavours share generator-based operations (`runSync` / `runAsync`). Used by `config`, `internal/history` (`~/.bash_history`, `~/.js_history`), `stripmine`'s store | `src/ts/rom/lib/storage.ts`, `storage/promises.ts`, `rom/lib/internal/storage.ts`; types `src/ts/types/storage.d.ts`; man `rom/man/lib/storage.md`; tests `src/test/ts/stdio/storage.ts` (`StdioLibraryTest.storage`: the files a restart between write and rename leaves, two processes) |
| Config (#69): `config.define(name, schema)` → typed, validated values with defaults in `/etc/<name>.json`, `config_change` event on the bus; the `config` program | `src/ts/rom/lib/config.ts`, `rom/os/bin/config.ts`; types `src/ts/types/config.d.ts`; keys of the ROM are defined in `rom/lib/internal/shell/settings.ts` (`bash.*`, `motd.*`), `rom/bin/edit.ts`; tests `src/test/ts/stdio/config.ts` |
| Shell (M7, #72 / #59): command language (lexer/parser, aliases, expansion, globs), pipelines / redirects / lists, job table and job control, builtins, Tab completion | `src/ts/rom/bin/bash.ts`, `rom/lib/internal/shell/` (`syntax.ts`, `expand.ts`, `shell.ts`, `builtins.ts`, `metadata.ts`, `settings.ts`, `motd.ts`), `internal/tty.ts` (`waitForeground(group)`, `continueForeground` / `continueBackground`, `Job.background`), `internal/stream.ts` (`PipeWriteStream.onBrokenPipe` → SIGPIPE); tests `StdioShellLanguageTest`, `StdioShellTest` |
| Program metadata (#79): `util.defineCommand` / `parseArgs`, completion kinds, the build-time manifest `/rom/commands.json` | `rom/lib/internal/util/{command,parse_args}.ts`, `rom/lib/internal/completion.ts`, `src/build/compile-ts.mjs` (`ccPolyglot.commandManifest`, `ccPolyglot.assets`), `rom/lib/internal/shell/metadata.ts`; types `src/ts/types/util.d.ts`; tests `src/test/ts/stdio/command.ts` |
| Help: `man` (pager `internal/pager.ts`; pages from the directories on `MANPATH` = `/rom/man`), man pages (`src/ts/rom/man/<program>.md`, `man/lib/<module>.md`), `motd` (`rom/motd.txt`), `import` | `src/ts/rom/os/bin/{man,motd,import}.ts`, `src/ts/rom/man/`; REUSE annotation in `REUSE.toml` |
| Linux basics (M8, #73): `touch less more head tail wc grep sort uniq tee df du find which sleep date env`; input helpers (`eachLine`, `readText`, `fileError`, `humanSize`, `numericArgs`), pager (`page`, `more`) | `src/ts/rom/os/bin/`, `rom/lib/internal/{program,pager}.ts`; tests `src/test/ts/stdio/coreutils.ts` (`StdioLibraryTest.coreutils`), `StdioCoreutilsTest` (TerminalHarness), gametest `devices_test.eject_umount` (`df` with a disk) |
| ROM (TypeScript, transpiled to `/rom`: `lib`, `bin[/<device>]`, `os`, `games`, `man` and the language-free files `motd.txt`, `services/`, `commands.json`; bios to `lang/js/bios.js`) | `projects/core/src/ts/` (`lang/js/bios.ts`, `rom/{os,bin,games,lib}`, `rom/os/bin`, `types/`) |
| Legacy Lua ROM (removed in #76; reference only) | Git tag `lua-rom-last` (`projects/core/src/main/resources/data/computercraft/lua/`) |
| Core test harness (runs `/test.js` on a real computer) | `projects/core/src/test/java/dev/averagewebdev/ccpolyglot/core/computer/ComputerBootstrap.java` |
| Interactive harness (real bios/ROM, type keys, read the screen) | `core/computer/TerminalHarness.java` (used by `StdioShellTest`, `StdioTerminalTest`); ROM library tests: `StdioLibraryTest` + `src/test/ts/stdio/*.ts` |
| Engine unit tests (`GraalJSMachineBuilder` + `Recorder` probe API) | `projects/core/src/test/java/dev/averagewebdev/ccpolyglot/lang/js/` |
| Games (#75): `/rom/games/{hello,worm,falling,paint,clock}.ts` on `PATH` (`[/rom/bin/<device>:]/rom/os/bin:/rom/bin:/rom/games`); rules/canvas/shared helpers in `rom/lib/internal/games/`; tests `src/test/ts/stdio/games.ts` (rules, `StdioLibraryTest.games`) and `StdioGamesTest` (TerminalHarness; harness mouse coordinates are 1-based cells, `pixel*` methods take 0-based pixels) |
| Networking (M5, #70): `dgram` over modems (one modem channel, ports/addresses in the datagram, repeater support), `dns` (+ `/etc/hostname`, `/etc/hosts`, hostname queries on port 53), `rednet`, `gps`; the OS answers echo + hostname queries; programs `hostname`, `ping`, `gps`, `wget`, `curl`, `chat`; daemons in `/rom/os/sbin` with units in `/rom/services` (`gps-host`, `rednet-repeat`) | `src/ts/rom/lib/{dgram,dns,rednet,gps}.ts` (+ `dns/`, `rednet/`, `gps/` `promises.ts`), `rom/lib/internal/{net,hostname,lookup,rednet,gps,netd,chat}.ts`, `rom/os/bin/{hostname,ping,gps,wget,curl,chat}.ts`, `rom/os/sbin/`, `rom/services/*.json`; types `src/ts/types/{dgram,dns,rednet,gps}.d.ts`; tests `src/test/ts/stdio/{net,download}.ts` (`StdioLibraryTest.net`, `WebGlobalsHttpTest`), gametests `Net_Test` + `testMod/ts/computer/tests/net_test.*` (computer ids 2–12) |
| Audio (M9, #74): `Audio` (HTML media element, global, lazy), `audio` / `audio/promises` (notes, sounds, `speakers`), `audio/dfpwm` (streaming `Encoder` / `Decoder` over `internal/codec`), programs `speaker` / `dj` | `src/ts/rom/lib/internal/audio.ts` (player: feeding with back-pressure from `speaker_audio_empty`, sessions, keep-alive + owner-dead stop), `internal/audio_track.ts` (DFPWM / WAV tracks, magic-byte rejection), `rom/lib/audio.ts`, `audio/promises.ts`, `audio/dfpwm.ts`, `rom/os/bin/{speaker,dj}.ts`; types `src/ts/types/audio.d.ts`; tests `src/test/ts/stdio/audio.ts` (`StdioLibraryTest.audio`, fakes `FakeSpeaker` / `FakeDrive`), `StdioAudioTest` (TerminalHarness: Ctrl+C, detach), gametests `Audio_Test` + `testMod/ts/computer/tests/audio_test.*` |
| Gametest mod (TS test programs in `ts/computer/`, structures, Kotlin tests) | `projects/common/src/testMod/` |

## Runtime model (short)

Details per module are in `JS_API_REDESIGN.md`; this is what you need to know before changing the runtime.

- **Globals, like Node:** the engine injects only `require`; the bios adds `process`, `console`, the timer functions
  (`setTimeout`/`clearTimeout`/`setInterval`/`clearInterval`/`setImmediate`/`clearImmediate`) and `queueMicrotask`
  (`/rom/lib/internal/globals`, also `require('process')` / `require('console')` / `require('timers')`, same
  objects). The web-standard globals (`TextEncoder`, `TextDecoder`, `atob`, `btoa`, `URL`, `URLSearchParams`,
  `DOMException`, `Event`, `CustomEvent`, `EventTarget`, `AbortController`, `AbortSignal`, `structuredClone`, `fetch`,
  `Request`, `Response`, `Headers`, `WebSocket`, `MessageEvent`, `CloseEvent`, `Audio`, `MediaError`, the ES2026
  `Uint8Array` base64 / hex methods) and `console` are installed **lazily** by the same file: an accessor that
  `require`s `/rom/lib/internal/<module>` on first read and then turns into a plain value. A new one goes into
  `lazyGlobals(…)` there, `GraalJSSandboxTest.BIOS_GLOBALS` (which pins the list) and `types/web.d.ts`. They follow
  the web standards, not Node (no `Buffer`; `fetch` has no streams / `Blob` / `FormData`). There is no
  `print`/`write` (use `console.log` / `process.stdout.write`) and no global `sleep` (`require('system').sleep(ticks)`).
- **Processes:** every process (a program run, the shell, a service; pid 0 is the root = bios + OS) is a GraalJS
  context of its own from one shared `Engine`, on its own virtual thread, without host access (`TruffleEngine`). Its
  loop runs tasks (events, timers, I/O completions, signals) and drains microtasks. **Processes share no objects:**
  what crosses processes is an immutable `ScriptValue` (19.5): a queued native event is converted once and shared by
  every listening process (one that cannot be converted is logged and dropped), `system.emit` to listeners of
  another process, kernel messages and modem payloads likewise (made through `JsValues`; uncloneable values throw
  `DataCloneError` at the sender); each process makes its own JS objects from it. Listeners of the emitting process
  get references.
- **Kernel** (`core/kernel`): a Java `Kernel` per computer owns the process table (`KernelProcess`: pid, ppid, pgid,
  sid, argv, cwd, tty, state, service, background, caught signals), the rules for sessions / groups, each TTY's
  session and foreground group, `Signal` (numbers, messages, default actions), `kill` / `killGroup` and Ctrl+C /
  Ctrl+Z (`routeInput`, once the OS called `handleSignals()`). It decides; the language runtime delivers through a
  `ProcessRuntime` per process (`terminate`, `stop`, `resume`, `signal`, `interrupt`, `close`). `CpuPermit` (one
  holder per computer, fair) and the watchdog (soft `interrupt`, hard `close` of only the holder; the root's work
  before the OS's `endBoot()` gets 60 s instead of 7 s) run per process. A runtime reports how a process ended with `Kernel.exited(pid, code, signal)` (recorded on
  `KernelProcess.exitCode()`). The kernel knows no language (`ArchitectureTest`). ROM library code reaches the kernel through
  the native `internal/kernel` (`spawn`, `start`, `exit`, `info`, `list`, `kill`, `killGroup`, `foreground`, …; types
  `kernel.d.ts`).
- **Engine choice:** GraalJS is the only engine (`MachineEngines`). A computer's stored choice (`computers.json`,
  `ComputerEnvironment.engine()`; `/ccpolyglot engine`, the `engine` program, `system.setEngine`) or the server's
  `default_engine` (overridden by `-Dcc-polyglot.engine`) may still say `rhino`: that logs a warning and boots GraalJS;
  `setEngine('rhino')` throws.
- **Rights** are checked in Java for the **calling process** (`Kernel.caller()`; `IAPIEnvironment.callingProcess()`
  for core APIs), failing with `EPERM`: `internal/kernel`'s setters, `start` / `exit` / `catchSignal` only for the
  caller and its descendants (`Kernel.mayControl`), `setForeground` only from the TTY's session and for a group of it
  (`mayControlTty`), `handleSignals` root only (so the service manager is started by init, or without the OS by a
  test's root code: `internal/services.startManager()`), `internal/peripheral.setDeviceFile` / `removeDeviceFile`
  root only. `FileSystem.mount` / `mountWritable` refuse any location inside `/rom`.
- **Module layout (#62):** every native (Java) module is `internal/<name>` (`@cc.module internal/<name>` +
  `getNames()`: `internal/fs`, `internal/redstone`, `internal/screen`, `internal/http`, `internal/turtle`,
  `internal/pocket`, `internal/commands`, `internal/system`, `internal/peripheral`, `internal/pty`; the engine's
  `internal/async`, `internal/loop`, `internal/events`, `internal/process` from `runtime.js`; `internal/kernel` is
  `KernelAPI`), each with an `internal/<name>/promises` flavour. Programs use the **ROM module**
  `/rom/lib/<name>.ts` (+ `<name>/promises.ts`) that passes the native functions on and owns the public type
  (`types/<name>.d.ts`). `turtle` / `pocket` / `commands` only exist with their hardware (`JsModules.HARDWARE_MODULES`:
  `MODULE_NOT_FOUND` when `internal/<name>` is missing). `http` has no public wrapper (programs use `fetch`). Node
  names mean Node's modules: `events` is Node's `EventEmitter` module (the module *is* the class), `os` is Node's
  `os`, `path` is Node's POSIX `path`. Every module may require the native `internal/*` modules (they come before
  files on `require.paths`); the ROM wrappers stay the public modules. Native module objects have a null prototype.
  The ROM's JS helpers in `/rom/lib/internal` are plain modules (by path, or by bare name when `/rom/lib` is on
  `require.paths`). Running and describing programs pass absolute paths they resolved themselves (`findProgram`,
  `resolveProgram`, `commandAt`), never a bare id.
- **ES modules:** native ES modules (`import` / `export`, top-level `await`, `import()`), loaded through a read-only
  polyglot file system over the computer's mounts (`ModuleFileSystem`, `ModulePath`: `/`-separated computer paths,
  `?query` = a fresh instance; no host files, sockets or other URI schemes). Bare specifiers resolve like `require`
  (ROM core modules, `node:`, natives as made-up modules `/@native/<id>.js`, `require.paths`). `.mjs` is ESM, `.cjs`
  CommonJS, a `.js` file is ESM when it has `import` / `export` declarations (`ModuleFormat`). `import` of a CommonJS
  file goes through a made-up module whose default export is `module.exports` (or its `default` with `__esModule`)
  and whose named exports are lexed from the source; `require` of an ES module evaluates it synchronously and returns
  its namespace (or its `"module.exports"` export), throws its evaluation error each time (as Node) and
  `ERR_REQUIRE_ASYNC_MODULE` for a graph with top-level await. A ROM module imported *by name* is read through a
  builtin face (`/@builtin/rom/lib/fs.js`) whose default export is the namespace or `"module.exports"`; an import by
  path has no default. ROM core modules (`process`, `console`, `util`, `readline`, `tty`, `term`, `geometry`,
  `color`, …) resolve before `require.paths` and with a `node:` prefix (`JsModules.ROM_CORE_MODULES`).
- **Jobs** (`internal/tty`, `child_process`): every job is a kernel process. `internal/tty` creates it
  (`kernel.spawn`) and starts it with `kernel.start(pid, { program, env, stdin, stdout, stderr })` (each stream a TTY
  handle, a pipe handle, `{ file, mode, maxSize? }` or `'ignore'`; other streams are bridged through a pipe the
  parent copies from). The kernel picks the program's runtime (registry, D7); the JS runtime runs the launcher
  `/rom/os/process.js` when the ROM has it (else the program itself), whose `internal/tty.runChild` builds the
  child's `Job` from `kernel.stdio()` and imports the program (`kernel.startInfo().program`) with `import()` (fresh
  every run); `main` gets `argv.slice(2)` (a job's argv is `['bash', path, ...args]`). A program no language runs
  fails with `ENOEXEC` (bash: "cannot execute: exec format error", status 126). So `process` (stdin/stdout/stderr, argv, cwd, env, exitCode, pid) always
  means the calling program, and a child's `chdir` does not move its shell. The parent sees its children through the
  machine's statuses (`cc:child` event, `reap`, blocking `waitChild(pipes?)`). Processes talk through kernel messages
  (`send(pid, value)`, `receive`, `tryReceive`, `cc:message`). A job's children in its own session get SIGTERM when it
  ends and SIGKILL 2 s later if still running (`Kernel.killOverdue`); other orphans are left alone. A broken pipe
  sends its writer SIGPIPE.
- **`child_process`:** `spawn` / `spawnSync` / `exec` / `execSync` (`stdio`: `'pipe'` = native pipes, `'inherit'`,
  `'ignore'`, an array per stream, or a TTY; `detached`, `env`, `input`) and `run(program, args, { tty?, cwd? })`
  (waits with the caller's streams, returns the exit code). A job's streams are a TTY's, a native pipe's or a file's
  (`internal/stream`; `isTTY` false for pipes and files), plus an optional controlling TTY.
- **Signals and the process table:** `system.processes()` / `process(pid)` (`ProcessInfo`: pid, ppid, pgid, sid,
  argv, cwd, tty, startTime, state `'running' | 'stopped'`, service) and `system.Signal` (`SIGHUP` 1, `SIGINT` 2,
  `SIGQUIT` 3, `SIGKILL` 9, `SIGUSR1` 10, `SIGUSR2` 12, `SIGTERM` 15, `SIGCONT` 18, `SIGSTOP` 19, `SIGTSTP` 20) for
  `process.kill(pid | -pgid, signal)` / `child.kill(signal)`. Signals have Node's default actions (end with
  128 + number, no `'exit'` listeners after SIGKILL; stop: the process is parked; continue) unless the program
  listens (`process.on('SIGTERM', …)`; not SIGKILL / SIGSTOP). Every TTY has a foreground process group: only it gets
  the TTY's input, Ctrl+C in cooked mode sends it SIGINT, Ctrl+Z SIGTSTP (in raw mode Ctrl+C is the key `\x03`).
  Interactive bash runs each command as a job in a new group in the foreground; non-interactive bash uses
  `spawnSync`. There is deliberately **no** public `pullEvent` / `queueEvent`.
- **Services (#68):** jobs of the service manager, which runs in the root process and answers
  `{ service: { id, op, name } }` messages (async logic); own session, no TTY, stdout/stderr appended to
  `/var/log/<name>.log`; units in `/rom/services` / `/etc/services`; `service` module, `systemctl`. The OS
  (`rom/os/index.ts`) runs a shell on every shown console that no program uses (`console_show` / `tty_released`;
  `chvt`).
- **Event bus:** `system.on/once/off(event, listener)` (return the module), `system.emit`, `system.listenerCount`
  over `internal/events`; `'processStart'` / `'processEnd'` are friendlier names of `process_start` / `process_end`.
  Native events (`@Event` records → `EventMap`) are queued with `queueEvent(record)` from any thread and reach
  listeners on a later tick. `system.emit(name, ...args)` delivers *script-defined* events synchronously to the
  caller's listeners (Node semantics, returns "had listeners"); native names are rejected (`ERR_RESERVED_EVENT`),
  custom ones are typed by augmenting `CustomEventMap`. `@Event` holders outside core must be registered with
  `Events.register` (e.g. `PeripheralEvents` in `ModRegistry.register`), or scripts could emit them.
- **Blocking calls look synchronous.** A Java method returns a `MethodResult` with a destination (`TIMER` / `IO` /
  `YIELD`); the calling process parks on its own thread (`HostProcess.park`) until the machine routes the event
  that completes it. A blocked process runs nothing else meanwhile; other processes keep running. Main-thread work:
  `@ScriptFunction(mainThread = true)` or `TaskCallback`; externally-completed work (the turtle command queue) uses
  `TaskCompletion.await(taskId)` and the standard `task_complete` event. A failed blocking call (`task_complete` with
  `ok = false`) throws a normal, catchable `Error`; its `ScriptError`'s code and fields (e.g. fs `code`, `path`) are
  copied onto it (`NativeError`).
- **Async (#35):** blocking stays the default. Every native module `x` also exists as `require('x/promises')` with the
  same functions returning real `Promise`s (`JsBridge`); objects returned through it get promise methods too. `async` / `await`, async
  generators and `for await` are native; `require('async')` keeps `run(function* () {…})` (yield = await).
  Unhandled rejections fail the process, as in Node ≥ 15 (bash prints it like any program error).
- **Job lifetime (#46):** a process ends when its loop has no *ref'd* work left — pending blocking or `/promises`
  operations, queued immediates/microtasks, ref'd timers, ref'd keep-alive handles (`internal/loop.handle(onOwnerDead?)`
  / `handleRef` / `handleClose`; tty holds one per `process.stdin` listener while stdin flows). `onOwnerDead` runs
  once in the dying process when it ends before the handle was closed (not after SIGKILL): `fetch` / `WebSocket` use
  it to abort the request of a program that was ended. Plain pending promises and `system.on` listeners don't count.
  If `main()` returned a thenable, its rejection is the program's error (exit code 1). `process.exit()` ends the
  program at once. Daemons that outlive their program are not supported; use services.
- **Timers (#45):** `setTimeout` & co. are ROM TypeScript (`timers`, `timers/promises`) over `internal/loop`. Delays
  are rounded up to whole ticks (≥ 1 tick, so `setTimeout(cb, 0)` waits for the next tick); timers due in the same
  tick run in due-time/creation order (`MachineTimers`). Callbacks run in the creating process; they return a
  Node-like `Timeout` (`ref`/`unref`/`hasRef`/`refresh`/`close`, `Number(t)` = id).
- **Return values:** one value per call. `void` / `MethodResult.of()` is `undefined`, a `null` return (`@Nullable`,
  typed `T | null`) is `null`, an `Optional` return (`T | undefined`) is its value or `undefined`. Actions in the
  world return `Outcome<T>` (D9, 19.3c): `Outcome.done(v)` / `Outcome.nothing(v, reason)` both render as the value,
  typed `T` ("nothing to do" is `false`, `0` or `null`, never an error); a failure in the world is thrown as
  `ScriptError.state(code, message)` (`ERR_TURTLE_*`, `TurtleErrorCodes`). Turtle commands say which with
  `TurtleCommandResult.success(…)` / `nothing(value, reason)` / `failure(code, message)`; the brain completes the
  task with the outcome, or with the `ScriptError` that `TaskCompletion` throws. Structured data should be Java **records** (converted by reflection in
  `JsValues`, field names = component names).
- **Values and errors (19.3a):** arguments reach Java as plain values: a JS object is an unmodifiable `Map<String,
  Object>`, an array an unmodifiable 0-based `List<Object>` (holes `null`; `IArguments.getList` / `optList`, a `List`
  parameter), binary data a read-only `ByteBuffer`. A `ScriptValue` parameter (`IArguments.getValue`, typed
  `unknown`) gets the immutable value model, used where a value is kept or crosses processes (modem payloads,
  `system.emit`, kernel messages, `kernel.start` data). `ScriptValue.from(Object)` converts Java (records, maps,
  collections, arrays, `Optional`, other objects as `Handle`s) within `ScriptValue.Limits` (depth, count; `LIMIT`)
  and refuses cycles. `ScriptValues.getType` names neutral types (`nothing`, `number`, `list`, `map`, `bytes`, …).
  Errors are a `ScriptError` (kind, code, message, fields) carried by `ScriptException`; the JS binding picks the
  class: `ARGUMENT_TYPE` / `ARGUMENT_VALUE` → `TypeError`, `ARGUMENT_RANGE` / `LIMIT` → `RangeError`, code
  `ERR_DATA_CLONE` → `DataCloneError` (code 25), else `Error`, with `code` and the fields as properties.
  `ScriptValues.badArgument` / `badItem` / `badField` are `ARGUMENT_TYPE`. Method names are canonical (the Java name or
  `@ScriptFunction(value)`); `@ScriptFunction(names = @ScriptName(language = "js", value = {…}))` replaces them in
  one language (`NamedMethod.namesIn`, the tsdoclet uses the `js` names).
- **Declared signatures (19.3b/c, #82):** a `@ScriptFunction`'s Java parameters are its signature, so it does not
  take `IArguments` (only `PeripheralAPI.call`, which forwards a device method's arguments, and the dynamic dispatch
  interfaces do); the generator (`core/asm`: `Generator`, `Signature`, `UnionParam`) checks the arguments and
  raises `ArgumentError`s (kind `ARGUMENT_TYPE` / `_VALUE` / `_RANGE` with the fields `argument`, `name`, `path`,
  `expected`, `actual`, `reason`, `min` / `max` / `integer`; parameter names come from `-parameters`, else `#n`).
  - Several Java methods with one script name are overloads, tried most specific first; two that take the same
    arguments, or overlap without one being narrower, are refused when the class is generated (logged, the name is
    left out).
  - `Optional<T>` is optional (absent, `undefined` and `null` are empty); `@Skippable Optional<T>` may also be left
    out in the middle: the next argument then fills the next parameter when its type fits that and not this one.
  - A union is a sealed interface of records: a `@Wraps` record is made from a bare value of its one component's
    type, any other record (an options record, `@ScriptOptions`) from an object; the argument's type picks the
    variant (`string | options`). Record components may be unions too (`core.util.ScriptUnion`).
  - Varargs are the rest of the arguments; `ScriptCallback<T>` takes a JS function that native code calls once,
    later, from any thread (`call(value)` / `close()`; the process stays alive until then).
  - Constraints on parameters and record components: `@Range(min, max)` (a finite number; bare `@Range` replaces `checkFinite`), `@IntegerValued`, `@OneOf(values,
    ignoreCase)`, `@NonEmpty`, `@MaxLength` (`api.scripting.constraint`, checked by `core.util.Constraints`).
  - The JS binding words argument errors as Node's (`JsArgumentErrors`: `ERR_INVALID_ARG_TYPE`,
    `ERR_INVALID_ARG_VALUE`, `ERR_OUT_OF_RANGE`, "Received …" from the JS value); an error without a parameter name
    (hand-parsed `IArguments`) keeps its text, with the function's name added (`bad argument #1 to 'fn' (…)`). A
    device method's errors through `peripheral.call` are `ArgumentError.forwarded` (`function`, `offset`): they name
    the method and describe its own arguments; a promise operation's errors are worded from its call.
- **Binary data (#66):** `Uint8Array`, no Node `Buffer`. `byte[]` and `ByteBuffer` become a fresh `Uint8Array`; any
  `ArrayBuffer`, typed array or `DataView` from JS becomes a read-only `ByteBuffer` copy (also inside objects, e.g.
  modem payloads). `IArguments.getBytes` / `optBytes` / `getBytesCoerced` (and `ByteBuffer` parameters) also accept
  a string (Latin-1). Text stays `String`: decode/encode explicitly where bytes are text.
- **`fs`** follows Node.js semantics and signatures (options objects, `withFileTypes`, `recursive`, Node error codes;
  `readFile` without an encoding returns a `Uint8Array`); CC-specific calls (`getDrive`, `getFreeSpace`, …) are
  extensions. `FSAPI` defines every operation once, blocking, under Node's name without `Sync` (`internal/fs.readFile`,
  `internal/fs/promises.readFile`); the ROM's `fs` exports it as `readFileSync` and builds the callback `readFile` on
  the promise form (types: `FsSyncForms` / `FsCallbackForms` in `types/fs.d.ts`).
- **Stdio (#34)** is ROM TypeScript in `/rom/lib`: `process`, `console`, `util`, `readline` (+`/promises`), `tty`,
  `term`. `process` follows Node's API strictly; everything beyond it (cursor, colour indices, palette, blit,
  `readKey` / `readInput`) is on `Term`. `tty` has Node's `ReadStream` / `WriteStream` over native TTYs plus the
  `TTY` class. While a `ReadStream` flows, the TTY pushes what can be read as `pipe_data` events; input typed while
  stdin is paused stays in the TTY. Keys: browser-like `'keydown'` / `'keyup'` (`TtyKeyInput`; compare `code`
  against the `Key` constants); no Node `'keypress'`. In raw mode on a device TTY the stream asks for the kitty
  protocol, while `'data'` / `readSync` still get legacy bytes. `readline.Interface#question` without a callback
  blocks; `readline/promises` returns a promise.
- **TTYs (#50)** are native (`core/tty`): a pair of pipes plus a line discipline (cooked: echo, editing, Ctrl+U/D/C;
  raw: passed through), created virtually (`internal/pty`) or owned by a device (a computer's `Screen` with virtual
  consoles, Alt+1…9; monitors through `monitor.getTty()`). A `TerminalEmulator` renders the output (VT-style, ANSI
  colours 0–15 = the 16 CC colours, OSC 4 palette per console, the blit sequence, the alternate screen, scrollback),
  an `InputEncoder` encodes keys, pastes and the mouse (legacy VT bytes, or the kitty protocol in raw mode; mouse in
  cells or, with mode 1016, in pixels). Keys, characters, pastes and the mouse reach the screen through
  `EventComputerInput` and are **not** queued as events. A TTY that changes size queues `tty_resize(tty)` →
  `'resize'`. There is no native `term`: the ROM's `Term` draws by writing ANSI, and `tty.CSI` (`internal/csi`)
  holds the escape sequences (no raw `'\x1b[…'` in ROM code). The table above lists the classes.
- **Devices (#61, #89):** every peripheral has an id like computers and disks (`monitor_3`) plus a UUID, the same on
  every computer and stored with the device (`DeviceIds`). `PeripheralAPI` keeps **one registry** for devices on the
  sides and devices a peripheral attaches (`IComputerAccess.attachDevice`; wired modems attach their network's). The
  ROM's `peripheral` takes an id, a `/dev` path, a UUID or a side; the OS names devices in `/dev` per type
  (`/dev/monitor0`, `/dev/by-uuid/<uuid>`) and emits `device_attach` / `device_detach`.
- **Networking (M5, #70):** `dgram` sockets send datagrams `{ dgram: 1, src, dst, sport, dport, id, ttl, data }` as
  modem messages on one channel (`internal/net` `CHANNEL`) through the computer's side modems; the address is the
  computer id, `(src, id)` dedupes copies, `ttl` bounds repeaters. Every OS answers echo (port 7) and hostname
  queries (port 53) through `internal/netd`; without the OS a test calls `require('/rom/lib/internal/netd').start()`.
  Datagrams to the own computer use the event `net_loopback`. Gametests with several computers use ids 2–12.
- **Turtle command queue** (`TurtleBrain`): one FIFO queue per turtle for all processes (at most 16 commands). Each
  entry carries the pid that queued it; a `Kernel.ProcessWatcher` drops the entries of a process that ended before
  they started, and all entries when the kernel closes. A command that started finishes.
- **Sandbox:** every process is a GraalJS context without host access (`TruffleEngine`: `SandboxPolicy.TRUSTED` plus
  own hardening; `JsContexts` adds the `js.*` options); the allowed globals are pinned by `GraalJSSandboxTest`. Rights are checked in Java for the calling
  process, not by hiding modules. Built-ins are not frozen (#84): a program that changes them changes only its own
  context's (`GraalJSProcessTest.a_process_has_its_own_built_ins`).

## Conventions

- **Writing ROM/test TS:** modern syntax runs natively (#47; nothing is lowered): `class` (fields,
  `#private`, static blocks, `extends Error`/`Map`), `const`/`let`, spread, rest/default parameters, destructuring,
  `new.target`, `async`/`await`, async generators, `for await`, `import()`. ES module syntax (`import fs from 'fs'`,
  named exports; see "Module syntax" above). Type-only imports may use `import type`. Leaving a `for-of` early closes
  the iterator (a generator's `finally` runs). Decorators and `using` are not pinned by `GraalJSFeatureTest`: avoid
  them. Hand-written JS that bypasses the pipeline (Java text blocks, engine-test snippets) runs as it is.
- **How programs run** (ROM programs and the pattern to recommend to users; #58):
  - A program exports `main(args, cwd)` (`export function main…`; same as `process.argv.slice(2)` /
    `process.cwd()`), or just has top-level code (Node style); bash calls it. `main` may be `async` (return a
    promise). The exit code is `process.exitCode`, not `main`'s return value.
  - Bash and `child_process` find a bare program name on **`PATH`** (an env variable, `[/rom/bin/<device>:]/rom/os/bin:/rom/bin:/rom/games`;
    `internal/path`), modules resolve on **`require.paths`** (`/rom/lib`, like Node's `NODE_PATH`). The two are
    separate, so a program may share a module's name (the `redstone` program uses the native `redstone` module).
  - **Event driven by default**, as in Node: `main` sets up state and listeners (stdin `'keydown'` / `'paste'` /
    `'mouse'` / `'data'`, stdout `'resize'`, timers, `system.on`, promises) and **returns**. The flowing stdin, ref'd
    timers and pending operations keep the job alive (#46); without them it ends.
  - **Ending**: `process.exit(code?)`, from anywhere (a listener, a timer), or by letting the pending
    work run out. No hand-written cleanup: the job's end drops every listener and timer of the program,
    restores raw mode and the keyboard protocol, switches mouse reports and bracketed paste off and leaves the
    alternate screen, before an error is reported. Other cleanup (save state, a final message) goes into
    `process.on('exit', (code) => …)`, which runs synchronously in the program's context, also after a failure or
    Ctrl+C.
  - **Full-screen programs** (`vi`, `edit`): `stdout.write(CSI.alternateScreen(true) + CSI.bracketedPaste(true)
    [+ CSI.mouse(true)])`, `stdin.setRawMode(true)`, draw with a `Term`, react to stdin `'keydown'` / `'paste'` /
    `'mouse'` and stdout `'resize'`, quit with `process.exit()`: the shell's screen, cursor and colours come back as
    they were. Line-oriented programs use `readline` / `process.stdin`. Bash pauses its own interface while a program
    runs.
  - **One-shot tools** (`cat`, `ls`, `cp`, …) are straight-line code with the sync APIs; events gain nothing there.
    Blocking loops (`while (…) term.readInput()`, polling with `sleep`) only where the work is truly sequential (a
    one-shot prompt, a script).
  - **The command line** (#79, every ROM program): describe it once and parse with it —
    ```ts
    import { defineCommand } from 'util';

    export const command = defineCommand({
        name: 'tunnel',
        description: 'Dig a tunnel …',                    // the help's and man page's text
        options: { torches: { short: 't', description: 'Place torches' },
                   depth: { type: 'integer', min: 1, placeholder: 'n' } },
        positionals: [{ name: 'length', required: true, type: 'integer', min: 1 }],
        examples: ['tunnel 20', 'tunnel -t 64'],
    });

    export function main(argv: string[]): void {
        let args = command.parse(argv);                   // --help → exit 0; wrong usage → `prog: msg`, exit 2
        let length = args.positionals.length;             // typed from the definition: number
        if (args.get('torches')) { … }
    }
    ```
    Keep the definition a **literal** (strings, numbers, arrays, objects, `as const` constants, spreads, nested
    `defineCommand` for `subcommands`): the build evaluates it into `/rom/commands.json`, so Tab completion and `man`
    never load the program. A function (`complete: (partial, ctx) => […]`, `validate`) is fine but marks the entry
    `dynamic`, and the shell then loads the module for completion — its top level must only define things. Prefer the
    built-in completions (`complete: 'file' | 'directory' | 'program' | 'device'`; strings default to files),
    `choices`, `min` / `max`. Usage errors the parser cannot see: `return command.fail('message')` (exit 2); other
    failures: `fail(prog, message)` from `internal/program` (exit 1). A program that runs another program or script
    takes its arguments with a last `{ variadic: true, passthrough: true }` positional (options after the name are not
    its own: `monitor right ls -l`, `bash script.sh -v`); a word like `-1` is a positional. Another name for a short
    option: `shortAliases(argv, { R: 'r' })` (`internal/program`). A program that only waits for an event holds
    `keepAlive()` (`internal/program`; never `internal/loop` from a program). Programs that parse their words themselves
    (echo) still export `command` as metadata. Longer text goes to `src/ts/rom/man/<name>.md` (Markdown, appended to the
    generated part of `man <name>`); a module's page is `man/lib/<module>.md`.
- Node-style classes (`Console`, `readline.Interface`, the internal `EventEmitter`, `Timeout`/`Immediate`) are real
  `class`es; `Console` and the readline `Interface`s are exported through `/rom/lib/internal/callable`, so that, as in
  Node, they also work without `new`.
- Argument checks in ROM code use `internal/validators` (`validateString`, `validateInteger(v, name, min, max)`,
  `validateOneOf`, …) and the Node-style errors of `internal/errors` (`ERR_INVALID_ARG_TYPE`, `ERR_OUT_OF_RANGE`, …,
  with Node's messages and `code`); both are internal, not public modules. Named constant groups are frozen
  `UPPER_SNAKE` objects (`Key`, `KeyboardFlag`, `InputType`); event names stay string literals.
- New source files carry the MPL-2.0 SPDX header (`average-web-dev`, current year).
- Java style follows the surrounding upstream code (jspecify `@Nullable`, `var`, records).
- After changing `@ScriptFunction` signatures, regenerate types (`:common:generateTsTypes`) and fix ROM TS errors.

## Git workflow

- Conventional commits: `feat(scope): …`, `fix(…)`, `refactor(…)`, `docs(…)`; scopes in use: `js-engine`,
  `event-loop`, `turtle`, `rom`, `bash`, `api`, `types`, `tsdoclet`, `build`.
- Stage files explicitly (no `git add .`). **Propose the commit message and wait for the user's approval before
  committing.** Every AI-generated commit carries a `Co-Authored-By: Claude … <noreply@anthropic.com>` trailer.
- Do not push or open PRs unless asked.
- Commits are signed through the 1Password SSH agent. If signing fails ("1Password: agent returned an error"), do
  **not** disable signing — stage the work, keep the commit message ready and ask the user to unlock 1Password.

## Known open problems

Tracked as GitHub issues on `average-web-dev/CC-Polyglot` (labels `security`, `bug`, `todo`, `enhancement`).
Check `gh issue list --repo average-web-dev/CC-Polyglot` before starting work so you don't duplicate effort.
