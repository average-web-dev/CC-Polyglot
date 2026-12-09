<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# AGENTS.md — working notes for AI agents

**CC: Rhino** is a fork of CC: Tweaked (Minecraft 1.21.x, Forge/NeoForge + Fabric) that replaces the Lua/Cobalt
runtime with Mozilla **Rhino** (JavaScript). In-game computers and turtles are programmed in JS/TypeScript with a
Node.js-flavoured API and a Linux-inspired ROM (bios → os → bash). Compatibility with the old Lua API is **not** a
goal of the core runtime.

**Names (#76):** mod id `cc_rhino` (display name "CC: Rhino", version `0.1.0`), Java packages
`dev.averagewebdev.ccrhino.*` (API: `dev.averagewebdev.ccrhino.api`, entry points `CCRhino` / `CCRhinoAPI`), Maven group
`dev.averagewebdev.ccrhino`, jars `cc-rhino-<mc>-<project>`. Every id is `cc_rhino:…`; the command is `/ccrhino`,
the save folder `<world>/cc_rhino/`, the configs `cc_rhino-server.toml` / `cc_rhino-client.toml`. Nothing is shared
with CC: Tweaked (mod id `computercraft`, packages `dan200.computercraft`), so both run in one instance; there is no
world migration from CC: Tweaked. `process.platform` stays `'computercraft'`.

- Branch: `master` (renamed from `mc-1.21.x-Rhino`; the default branch) · GitHub: `average-web-dev/CC-Rhino` (fork of `cc-tweaked/CC-Tweaked`)
- Always pass `--repo average-web-dev/CC-Rhino` to `gh` — never open issues/PRs against upstream.

## Key documents (read before larger changes)

| File | Contents |
|---|---|
| [JS_MIGRATION.md](JS_MIGRATION.md) | Phase-by-phase migration plan + checklists, event-loop model, modern syntax on Rhino (#47) |
| [JS_API_REDESIGN.md](JS_API_REDESIGN.md) | Target JS API surface per module (`fs`, `system`, `os`, `turtle`, …) |
| [JS_ROM_FEATURES.md](JS_ROM_FEATURES.md) | Feature spec for every ROM library/program to port |
| [projects/ARCHITECTURE.md](projects/ARCHITECTURE.md) | Upstream module layout (core / common / forge / fabric) |
| [UPSTREAM_SYNC.md](UPSTREAM_SYNC.md) | Last reviewed upstream CC: Tweaked commit, what was ported / skipped, how to review the next range |

The checklists in `JS_MIGRATION.md` sometimes lag behind the code — verify against the source and tick items off
when you finish them.

## Build & test

JDK 25 is required (`JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64`), plus Node ≥ 20 for `tsc` and Babel (`npm ci`).

```sh
./gradlew :core:compileJava                      # core engine + APIs
./gradlew :core:test                             # all core tests
./gradlew :core:test --tests "dev.averagewebdev.ccrhino.core.engine.*"   # JS engine tests
./gradlew :core:processResources                 # transpiles src/ts → build/generated/js + js-graal (transpileTypeScript)
./gradlew :common:generateTsTypes                # .d.ts from @ScriptFunction javadoc → common/build/tsTypes
./gradlew :common:compileJava                    # turtles, peripherals, shared MC code
./gradlew runGametest                           # in-game integration tests (Forge + Fabric, starts a server)
./gradlew :forge:runGametestWithCCTweaked        # the gametests with CC: Tweaked installed next to us (also :fabric:)
./gradlew :forge:runClient / :fabric:runClient   # in-game testing
```

Developing the bios / ROM in game: the `client` / `server` run configurations (Fabric and Forge) set
`-Dcc-rhino.rom-dir=projects/core/build/generated`, the directory holding a build per engine (`js` for Rhino, `js-graal`
for GraalJS, Phase 18.4), so `ComputerExecutor` loads `<build>/bios.js` and mounts `/rom` from `<build>/rom` (a
`FileMount`, read on every boot) instead of the mod's resources (`data/cc_rhino/js[-graal]/`). Keep
`./gradlew :core:transpileTypeScript --continuous` running and `reboot` the computer after a change; only Java changes
need a restart. The gametest runs and the built jar use the resources as before.

CI (`.github/workflows/main-ci.yml`) runs `assemble`, `test`, `runGametest` and `runGametestWithCCTweaked` on Linux
and `:core:test` on Windows. The docs website, Lua lint and the TeaVM web emulator are disabled (`TODO(rhino)`, #17);
`:web:docWebsite` is not part of `assemble`.

- Rhino is built from the Git branch `average-web-dev/rhino@rhino_1_9_backports` (1.9.x plus backported fixes),
  not the Maven artifact: `rhinoGit`/`rhinoBranch` in `gradle.properties` (Gradle source dependency, cloned into
  `.gradle/vcs-1`; fetch new commits with `--refresh-dependencies`). `-PrhinoDir=<path>` uses a local checkout instead.
  The engine's workarounds (`babel-preset-rhino`, `JSRhinoFeatureTest`) are tuned to that branch.
- Gradle builds and especially `runGametest` are memory-hungry. Agents build through **`tools/gradle-agent.sh`**
  (from another worktree: the main checkout's copy by absolute path) instead of `./gradlew`:
  - It allows 2 builds at a time (`CC_RHINO_GRADLE_SLOTS`) and waits for 6 GiB of free memory
    (`CC_RHINO_GRADLE_MIN_FREE_MIB`); earlyoom on the dev machine kills java processes first, the user's client
    included.
  - `--exclusive` for `runGametest*`, `runClient` / `runServer` and `check` / `build`.
  - It always passes `--no-daemon`. **Never** run `./gradlew --stop`: it stops every Gradle daemon of the user,
    including a running `runClient` / `runServer` of theirs.
- New `@cc.*` / `@cc-r.*` javadoc tags used by the TypeScript doclet must be added to the hidden-tag list in
  `buildSrc/src/main/kotlin/cc-tweaked.java-convention.gradle.kts`, otherwise `:common-api:javadoc` fails in CI.
- The tsdoclet **fails** `generateTsTypes` when a script method's TS type would be `unknown` (an `Object`/
  `MethodResult`/`Map<?, ?>` return, an `IArguments` parameter, …) without `@cc-r.return` / `@cc-r.params` /
  `@cc-r.overload`. Other tags: `@cc-r.options` (record used as an options bag → `@Nullable` components become
  optional, and `ScriptUtil.toRecord` accepts them missing), `@cc-r.extends` (extra TS supertypes, e.g. a handle
  exposing a `ReadHandle` via `ObjectSource`), `@cc-r.param <component> <type>` on records. `@cc-r.property <name> <type>` declares a read-only data property of a script object that
  implements `ObjectProperties` (e.g. the `id` of the HTTP request handles; `JSObjects.wrap` defines it next to the methods). `{@inheritDoc}` is
  resolved. Item/block/entity/fluid detail shapes are hand-written in `projects/core/src/ts/types/details.d.ts`;
  events are `@Event` records (`CoreEvents`, `PeripheralEvents`) that make up the generated `EventMap` (plus an empty,
  augmentable `CustomEventMap` for `system.emit`). **Queue events through their record** (`computer.queueEvent(new CoreEvents.Timer(id))`; `queueEvent(Record)` exists on
  `IComputerAccess`, `AttachedComputerSet`, `IAPIEnvironment`, `Computer`, `ServerComputer`), never with a raw name and
  argument list, so the declaration and the queued arguments cannot drift. A varargs record
  (`record ComputerCommand(String... args)`) spreads its last component and becomes a rest element in `EventMap`.
- Every script-object type (modules and the objects their methods return) also gets a `<Name>Promises` interface;
  require-able modules additionally get `require("<module>/promises")` declarations.
- The ROM, the TS test fixtures and user projects are compiled by `projects/core/src/build/compile-ts.mjs
  --project <tsconfig>` (#47, #49): tsc **only type-checks** (the ROM tsconfig sets `noEmit`, `module: preserve`,
  `esModuleInterop`, `isolatedModules`, `useDefineForClassFields`), then Babel compiles each file on its own:
  `@babel/preset-typescript` strips the types (imports used only as types are elided, also without `type`:
  `elideTypeOnlyImports`), then **`babel-preset-rhino`**
  (`src/build/babel-preset-rhino/`) applies exactly the transforms Rhino needs (`async` functions, async
  generators and `for await` → native generators driven by `asyncToGenerator`/`wrapAsyncGenerator` — never
  regenerator; class fields/`#private`/static blocks, classes, block scoping in
  loops, spread in calls/`new`, destructuring, `new.target`, ES modules → CommonJS
  (`modules.mjs`); `for-of` stays native (Rhino closes the iterator when a loop is left early). Babel's runtime
  helpers are not inlined: files
  get `var _babelHelpers = require("babel-helpers")`, a native engine module (`JSBabelHelpers`) generated at build time
  from `@babel/helpers` by `:core:generateBabelHelpers` (`babel-preset-rhino/helpers.mjs`: the shipped helper list +
  Rhino fixes); a helper outside that list fails the build. Non-module files (the bios) use `require("babel-helpers").x`
  inline, so they declare no globals. Source maps (`sourceMap`/`inlineSourceMap`) map straight to the `.ts` files.
  Output paths follow `outDir`/`rootDir` like tsc's; `noEmitOnError` is honoured. `tslib` stays a native module for
  TS compiled elsewhere.
- **Two builds (Phase 18.4)** until Rhino leaves (18.7): a tsconfig with `"ccRhino": { "graaljsOutDir": … }` is also
  compiled for GraalJS (a second Babel worker) by **`babel-preset-graaljs`**: types stripped and nothing else — native
  ES modules, modern syntax, no helpers, no `babel-helpers` require; it refuses `module` / `exports` in an ES module.
  The ROM (`build/generated/js` → jar `data/cc_rhino/js/`, `js-graal` → `data/cc_rhino/js-graal/`), the engine fixtures
  (`testJs` / `testJs-graal` → `ts-fixtures/` / `ts-fixtures-graal/`) and the gametest programs (`testModJs` /
  `testModJs-graal`, the latter for `runGametest`) have both; the command manifest and copied assets go to each.
  The engine picks its build (`IMachine.Factory.romDirectory()`). User projects are built for GraalJS (`"ccRhino": { "engine": … }`,
  default `graaljs` since 18.7b; `graaljsOutDir` makes `outDir` Rhino's); TypeScript's `import = require` / `export =` files become CommonJS for GraalJS too.
  On GraalJS only `babel-helpers` stays registered, for CommonJS compiled for Rhino (no `tslib`, `async` helper or
  `Symbol.asyncIterator` polyfill). `GraalJSFeatureTest` pins GraalJS's native features and runs the compiled
  `features/` fixtures; `GraalJSRomTest` loads every ROM module on both engines and compares their shapes;
  `ComputerBootstrap.runGraal` runs a test ES module (`/test.mjs`) on a GraalJS computer over GraalJS's ROM.
- **Module syntax (#49):** sources use ES modules. Native modules (`declare module "fs" { export = … }`):
  `import fs from 'fs'` (canonical; `esModuleInterop` + `interopRequireDefault`), `import * as fs from 'fs'`, and
  `import { readFileSync } from 'fs'` all work. ROM libraries have **named exports only**, so plain-JS `require('util')`
  returns the same object as before (no `default`, no `__esModule`; `StdioLibraryTest.exports` pins every ROM
  module's keys). Interop rules (`babel-preset-rhino/modules.mjs`, `helpers.mjs`): CommonJS `strict` mode — the
  `__esModule` flag is only set for a module with a default export, so a default import of any other module is its
  `module.exports` (Node semantics, matching the `export =` typings); a namespace import of a CommonJS module is an
  object inheriting from it with `default` = the module (the engine's `interopRequireWildcard`, no copying). Named
  imports are live bindings (`(0, _m.f)(…)`). A module whose value is one object exports it as `"module.exports"`
  (Node's `require(esm)` convention, Phase 18.4): `export { proc as 'module.exports' }` (`console`, `process`, `events`);
  Rhino's build turns that into `module.exports = proc`, GraalJS's `require` and default import return it. ROM code
  imports them as `import proc from 'process'`, typed by the ambient declarations. A module that hands itself out
  imports itself by name (`import self from 'system'`), never `module.exports`. Members that were lazy getters are
  re-exports of an import (`import promises from 'timers/promises'; export { promises }`; `readline`, `dns`, `path.posix`,
  `util.types` & co.): Rhino's build keeps them lazy (`modules.mjs` compiles an import whose bindings are only
  re-exported with Babel's `lazy`), GraalJS loads them with the module. Avoid import cycles between ROM modules: as
  native ES modules a cycle is a temporal-dead-zone error (`readline` and `readline/promises` share
  `internal/readline`).
  **Rule (user, 2026-12-08):** ROM, OS, programs and test sources export with ES syntax only (`export function`,
  `export const`, `export { … }`; one-object modules `export { x as 'module.exports' }`), never
  `module.exports = …` / `exports.x = …` / `export =`. Babel compiles that to CommonJS for Rhino.
  - Where the tsconfig has `"ccRhino": { "esModuleSyntaxOnly": true }` (ROM, core tests, gametest programs; not
    inherited through `extends`), `compile-ts.mjs` rejects TypeScript's `import x = require()` / `export =` and any
    assignment to the global `module.exports` / `exports`.
  - JS written as text (programs a test puts on disk to check CommonJS support) is exempt.
  - User projects may still use the CommonJS forms (Babel compiles them to `require` / `module.exports`). ROM tests import ROM internals
  with plain `require('/rom/lib/…')` (an `import` would pull the ROM source into the test program).
  Babel is a build-time npm devDependency only; the jar ships compiled JS. `JSRhinoFeatureTest` pins Rhino's feature
  matrix (native vs. transformed, snippets per feature) and runs the compiled fixtures in `src/test/ts/features/`.
- Test programs are TypeScript too, type-checked (ROM strictness) against the ROM types and the generated `.d.ts`, and
  compiled by the same pipeline. Write new ones in TS, not JS:
  - `projects/core/src/test/ts/` → `:core:transpileTestTypeScript` → `build/generated/testJs`, on the test classpath as
    `ts-fixtures/…`. Engine fixtures (`async.ts`, …) and the ROM library tests in `stdio/` (`StdioLibraryTest` mounts
    `stdio/prelude.js` next to each program as `/test.js`; `stdio/bootstrap.d.ts` declares the test bios's `assert`).
  - `projects/common/src/testMod/ts/computer/` (`startup.ts`, `tests/<computer label>.ts`) →
    `:common:transpileTestModTypeScript` → `common/build/generated/testModJs/computer`, which the gametest runs copy
    onto the test computers (system property `cctest.computer-sources`; the `runGametest*`/`runTestClient` tasks
    depend on the transpile task). `types/test.d.ts` declares the gametest bios's `test` global.
  - JS snippets embedded in Java/Kotlin engine tests stay inline.
- **The tests run on GraalJS (Phase 18.7a).**
  - Every test that boots a computer runs on GraalJS by default:
    - `ComputerBootstrap.run`, which imports `/test.js` as a module of the root process;
    - `TerminalHarness.boot`, which runs the real bios, OS and bash;
    - `StdioLibraryTest` and `WebGlobalsHttpTest`, which read `ComputerBootstrap.fixtures()`, i.e. `ts-fixtures-graal`.
  - `-PtestEngine=rhino` (system property `cc-rhino.test-engine`) runs them on Rhino, for a local check until 18.7c.
    `ComputerBootstrap.runRhino` and `runGraal` pin an engine.
  - Test programs use top-level `await` and the `/promises` forms. On GraalJS a blocking call blocks the whole
    process: no listener, timer or `'exit'` event runs meanwhile, so a parent must wait for its child's `'exit'`
    rather than poll `child.exitCode`. `async.unwrap`, `parallel` and the sync `rednet` / `gps` wrappers are gone
    (18.7b); `audio`'s sync forms call the speakers directly.
  - `babel-preset-rhino` turns a top-level `await` into `require("async").unwrap(…)` (`top-level-await.mjs`), which
    the ROM's `async` no longer has (18.7b): Rhino's build of such a program fails until 18.7d removes it. A JS snippet that uses `await` needs `export {};` to be an ES module.
  - The stdio tests run as the root process (pid 0). The root may not block on its own children's requests, so they
    use `service/promises` and the async `spawn` for `systemctl`.
  - Engine tests are parameterised over both engines (`@ParameterizedClass`, `JSMachineBuilder.build(engine)`).
    Tests of Rhino internals stay Rhino-only and go in 18.7c; `JS_MIGRATION.md` 18.7a lists them.
  - `runGametest` runs every gametest with every computer on GraalJS (`runGametestGraal` was folded into it in
    18.7b). `ManagedComputers` gives the test computers GraalJS machines over the test bios; unlabelled ones get the
    real bios. `startup.ts` imports the test program, which may use top-level `await`.

## Where things live

| Area | Path |
|---|---|
| JS machine (Rhino context, safepoint, sandbox) | `projects/core/src/main/java/dev/averagewebdev/ccrhino/core/engine/JSMachine.java` |
| Kernel (Phase 18.1): per-computer process model — process table, sessions / groups, TTY foreground, signals, Ctrl+C / Ctrl+Z routing, CPU permit, watchdog; per-process `ProcessRuntime`; engine choice `cc-rhino.engine` | `core/kernel/` (`Kernel`, `KernelProcess`, `Signal`, `ProcessRuntime`, `CpuPermit`, `Watchdog`), Rhino side `core/engine/JSKernelModule.java` (`internal/kernel`), `RhinoProcess.java`, `MachineEngines.java`; types `src/ts/types/kernel.d.ts`; tests `core/kernel/KernelTest`, `WatchdogTest`, `engine/JSKernelModuleTest`, `src/test/ts/stdio/kernel.ts` |
| GraalJS runtime (Phase 18.2; the only engine since 18.7b): a context per process on a virtual thread from one shared `Engine`; a language-neutral host (`GraalJSMachine`, `GraalProcess`, `GuestRuntime`, `NativeError`, watchdog, heap guard: no polyglot types) and the JS binding (`GraalJSBinding`, `GraalBridge`, `GraalValues`, `runtime.js`), see Phase 19; the computer thread lends its slot (gate + quiescence); host bridge, values, sandbox options, per-process loop, `internal/kernel` (`spawn` / `waitpid` / `setOutput`), watchdog, heap guard; the JS runtime (`require`, `process`, timers) and the in-game GraalJS bios; packaging (`GraalJSLoader`, option C) | `core/engine/graal/` (`GraalJSMachine`, `GraalProcess`, `GuestRuntime`, `NativeError`, `GraalJSBinding`, `GraalBridge`, `GraalValues`, `GraalEngine`, `GraalKernelModule`, `GraalWatchdog`, `HeapGuard`; ES modules (18.3): `ModuleFileSystem`, `ModulePath`, `ModuleFormat`, `ModuleSources`; `RomCache` (18.6b): what the loader learnt about the ROM's files, shared per ROM mount), resources `core/engine/graal/{runtime,bios}.js`, `core/engine/GraalJSLoader.java`; tests `engine/GraalJSProcessTest`, `GraalJSSandboxTest`, `graal/HeapGuardTest`, `graal/GraalJSMachineTest`, `graal/ModuleFileSystemTest`, `graal/GraalJSModulesTest`, engine tests parameterised over both engines (`JSMachineBuilder.build(engine)`), gametest `GraalJS_Test` (`runGametest`); process limit `CoreConfig.maxProcesses` |
| Event loop (timers / IO / microtasks / yields / setImmediate) | `core/engine/EventLoop.java` |
| Node timers (`setTimeout` & co., #45): native queue + `internal/loop` module, ROM `timers` / `timers/promises` | `core/engine/JSTimers.java`, `JSLoopModule.java`, `MachineTimers.java` (tick clock, `computer/Environment`), `src/ts/rom/lib/timers.ts`, `timers/promises.ts`; types `src/ts/types/timers.d.ts` |
| Job lifetime / keep-alive (#46): `EventLoop.isIdle`, `waitIdle`, keep-alive handles; jobs, thread context, `child_process` (`run`) | `core/engine/EventLoop.java`, `JSLoopModule.java`, `JSThread.java` (context, terminal), `src/ts/rom/lib/internal/tty.ts` (`run`, `Job`), `rom/lib/child_process.ts`, `rom/bin/bash.ts`, `rom/os/index.ts` |
| Rhino's green threads (`internal/parallel`, no ROM module since 18.7b; goes in 18.7c), thread ownership/cancellation, stopping/continuing a thread tree (`JSThread.stopped`, `EventLoop.suspend`/`resumeThread`, held work) | `core/engine/JSParallel.java`, `JSThread.java`, `JSTaskGroup.java`, `EventLoop.java` |
| Process model (#68): job streams (TTY / pipe / file), signals, process groups, sessions, foreground per TTY, Ctrl+Z (decided by the kernel since 18.1; the jobs' JS state stays in the ROM) | `src/ts/rom/lib/internal/tty.ts` (`Job`, `kill`, `killGroup`, `runForeground`), `internal/stream.ts`, `process.ts`, `child_process.ts`, `rom/bin/bash.ts`; native pipes `PtyAPI.createPipe` (capacity `CoreConfig.pipeCapacity`; `write()` false + `'drain'` via `pipe_drain`), Ctrl+Z `LineDiscipline` → `tty_suspend` |
| Services (#68): units, manager, `service` module, `systemctl`, boot | `src/ts/rom/lib/internal/services.ts`, `rom/lib/service.ts` (+ `service/promises.ts`), `rom/os/bin/systemctl.ts`, `rom/os/index.ts`; types `src/ts/types/service.d.ts`; tests `src/test/ts/stdio/{jobs,services}.ts` |
| `require()` resolver + module cache (`require.uncached`, `require.resolve`) | `core/engine/JSRequire.java` (+ `REQUIRE_SETUP_JS` in `JSMachine`) |
| Java ⇄ JS value conversion (records, cycle-safe tables, `ArrayTable`, binary data ⇄ `Uint8Array`) | `core/engine/JSValues.java`, `JSArguments.java` |
| Wrapping returned Java objects with script methods (handles, dynamic objects) | `core/engine/JSObjects.java` |
| Java method → JS function, continuation capture, errors thrown at the call site | `core/engine/JSMethodBridge.java`, `JSAPIBuilder.java`, `JSCallShim.java`, `JSErrors.java` |
| Deferring JS callbacks from native code onto the event loop (e.g. fs callbacks) | `core/engine/JSScheduler.java` |
| Promises: `/promises` modules, promise jobs, `async`/`tslib` modules, async-code detection | `core/engine/JSPromises.java`, `Waiter.java`, `JSAPIBuilder.java` (+ `EventLoop`) |
| Safepoint aborts, resource limits (Rhino `Context` limits for strings, `ArrayBuffer`s, `apply` arguments, stack depth, set in `CCContextFactory.makeContext`; native array loops reach the safepoint) | `core/engine/JSAbort.java`, `JSMachine.java`, `core/CoreConfig.java` (+ `ConfigSpec`) |
| Resource limits on GraalJS (18.6): the same `CoreConfig` limits as context options (`GraalEngine.newContext`; buffers in bytes, also resizable / shared), call depth = the thread stack (`-Xss`; `js_max_stack_depth` is Rhino's), watchdog (`GraalWatchdog`), heap guard, `max_processes`; tests `JSResourceLimitTest` (both engines), `GraalJSProcessTest`, `graal/GraalJSMachineTest`. Packaging: `:core` only compiles against GraalJS, the mod jars carry it as resources for `GraalJSLoader` on Forge and Fabric (`buildSrc/.../cc-tweaked.graaljs-bundle.gradle.kts`, `-PgraaljsIsolated=false` = jar-in-jar). Guides `doc/guides/performance.md` (servers), `fast_programs.md` (programs) | `core/engine/graal/GraalEngine.java`, `GraalWatchdog.java`, `HeapGuard.java`, `core/engine/GraalJSLoader.java`, benchmarks `graal/GraalJSStartBenchmark` and `computer/ProgramStartBenchmark` (a program typed into bash, both engines): `CC_RHINO_BENCHMARK=1`, measure with `-PnoCoverage` (no coverage agent) and `--rerun` |
| Node-style stdio: `process`, `console`, `util`, `readline` (+`/promises`), `tty` streams, `term` (Term), job control | `projects/core/src/ts/rom/lib/` (`tty.ts`, `term.ts`, `internal/tty.ts`, `internal/keys.ts`, `internal/globals.ts`, `internal/emitter.ts`); types in `src/ts/types/{process,console,util,readline,tty,term}.d.ts` |
| ROM helpers: Node-style errors and argument validators (internal), escape sequences (`CSI`), `geometry` (`Point`, `Vector`), `color` (`Color`) | `rom/lib/internal/errors.ts`, `internal/validators.ts`, `internal/csi.ts`, `rom/lib/geometry.ts`, `rom/lib/color.ts`; types `src/ts/types/{geometry,color}.d.ts` |
| Native TTYs: pipes, line discipline, terminal emulator, input encoder, screen consoles; `internal/pty`, `screen` modules | `core/tty/` (`Pipe`, `LineDiscipline`, `Tty`, `TerminalEmulator`, `InputEncoder`, `Screen`), `core/apis/tty/`, monitor: `common/.../peripheral/monitor/ServerMonitor.java` |
| Event bus (`system.on/once/off/emit` over `internal/events`, `fireNow`, native-name registry) | `core/engine/JSEventEmitter.java` (incl. the JS `emit`), `core/apis/EventsAPI.java`, `EventLoop.emitPlan`/`dispatchNow`, core-api `scripting/Events.java`, `src/ts/rom/lib/system.ts` |
| Module layout (#62): `internal/<name>` natives, ROM wrappers, ROM core modules, hardware gate | `core/engine/JSMachine.java` (registration), `JSRequire.java` (`ROM_CORE_MODULES`, `HARDWARE_MODULES`), `src/ts/rom/lib/{fs,redstone,rs,screen,async,turtle,pocket,commands}.ts` (+ `/promises`), `events.ts`, `os.ts`, `path.ts`; tests `src/test/ts/stdio/{modules,exports}.ts` |
| Core APIs (`internal/fs`, `internal/system`, `internal/http`, `internal/peripheral`, `internal/redstone`, `internal/screen`) | `projects/core/src/main/java/dev/averagewebdev/ccrhino/core/apis/` |
| Native codecs (#66): `internal/codec` — UTF-8 (WHATWG decoder, streaming), Latin-1 / windows-1252, base64 (`atob` forgiving + ES2026 `fromBase64` modes), hex, DFPWM `Encoder`/`Decoder` (state per stream, bit-compatible with the speaker); non-blocking, types hand-written | `core/apis/CodecAPI.java`, pure Java in `core/codec/` (`Utf8`, `Utf8Decoder`, `SingleByte`, `Base64`, `Hex`, `Dfpwm`), types `src/ts/types/codec.d.ts`; tests `core/codec/*Test`, `CodecAPITest` |
| Device programs (M6): `/rom/bin/turtle` (`go turn refuel tunnel excavate stripmine craft dance`; stripmine's logic in `rom/lib/internal/stripmine/`, tested against a simulated world in `src/test/ts/stdio/stripmine.ts`), `/rom/bin/command` (`commands exec`), `equip` / `unequip` (turtle + pocket), `eject` / `umount`; device directories on `PATH` only on that device (`rom/os/index.ts`); energy helpers `absorbUntil` & co. in `turtle` | `src/ts/rom/bin/{turtle,command}/`, `rom/bin/{equip,unequip}.ts`, `rom/os/bin/{eject,umount}.ts`, `rom/lib/internal/{program,turtle_work,equip}.ts`, `rom/lib/turtle.ts`; tests `src/test/ts/stdio/devices.ts` (wrong device), gametests `Turtle_Programs_Test` / `Devices_Test` / `Pocket_Programs_Test` + `testMod/ts/computer/tests/*programs_test*`, `devices_test.*` |
| Web-standard globals (M2, #67): encoding / base64 / hex, DOM events + abort, URL, structuredClone, fetch, WebSocket | `src/ts/rom/lib/internal/{encoding,dom,url,structured_clone,fetch,websocket}.ts`, installed lazily by `internal/globals.ts`; types `src/ts/types/web.d.ts`; tests `src/test/ts/stdio/{encoding,abort,url,structured-clone}.ts` (`StdioLibraryTest`) and `fetch.ts`, `websocket.ts`, `fetch-disabled.ts` against the Kotlin test server (`core/apis/http/HttpServer.kt`, `WebGlobalsHttpTest`) |
| Devices (#61): ids (`DeviceIds`), one registry for direct and wired devices, `/dev`, ROM `peripheral`, OS registry, the bell | `core/apis/PeripheralAPI.java`, `core/filesystem/DevMount.java`, `common/.../shared/computer/core/DeviceIds.java` (`ServerComputer.deviceId`, `WiredModemLocalPeripheral`, `WiredModemPeripheral`, `MonitorBlockEntity.keepDeviceIds`, `shared/util/IDAssigner.java`, `{forge,fabric}/.../shared/platform/DeviceIdAttachment.java`; tests `DeviceIdsTest`, `IDAssignerTest`, gametest `Device_Ids_Test`), `src/ts/rom/lib/peripheral.ts`, `internal/devices.ts`, `rom/os/index.ts`; types `src/ts/types/peripheral.d.ts` |
| Scripting API for addon mods (`@ScriptFunction`, `MethodResult`, `Result`, `TaskCompletion`) | `projects/core-api/src/main/java/dev/averagewebdev/ccrhino/api/scripting/` |
| Turtle API + command queue | `projects/common/.../shared/turtle/apis/TurtleAPI.java`, `turtle/core/TurtleBrain.java` |
| Facing and compass (#93): `turtle.getFacing()` / `pocket.getFacing()` (yaw / pitch) only with a compass or a wireless modem equipped (`ERR_NO_COMPASS` otherwise; both modem recipes contain a compass); the compass upgrade (turtle sides, pocket back; recovery compass pocket only) is the `compass` peripheral with `getTarget()` | `common/.../shared/peripheral/compass/CompassPeripheral.java`, `turtle/upgrades/TurtleCompass.java`, `pocket/peripherals/PocketCompass.java`, `pocket/apis/PocketAPI.java`, `pocket/core/PocketHolder.java` (`yaw` / `pitch`); gametests `Turtle_Test.Facing_needs_compass` / `Compass_target`, `Pocket_Computer_Test.Facing_on_lectern` |
| Turtle energy (FE / Tech Reborn Energy) | `forge|fabric/.../shared/turtle/TurtleEnergyStorage.java`, `TurtleBrain.pushEnergy` |
| TypeScript → `.d.ts` generator | `projects/tsdoclet/` |
| TS → JS compiler (tsc type-check + Babel emit per engine), `babel-preset-rhino`, `babel-preset-graaljs` (18.4), native `babel-helpers` module | `projects/core/src/build/compile-ts.mjs`, `projects/core/src/build/babel-preset-rhino/`, `src/build/babel-preset-graaljs/`, `core/engine/JSBabelHelpers.java`; feature matrices: `core/engine/JSRhinoFeatureTest.java`, `core/engine/GraalJSFeatureTest.java` + `src/test/ts/features/`; ROM on both engines: `core/computer/GraalJSRomTest.java` |
| Pixel graphics (#90): `canvas` (`Canvas` over a display's pixel framebuffer, 6 × 9 pixels per cell; drawing into its own `Uint8Array` of palette indices, `render()` sends the changed rectangle; text in the font from `getFont()`; no fallback: `ENODEV` without a display); the `clock` game | `src/ts/rom/lib/canvas.ts`, `rom/lib/internal/canvas/color.ts`, `rom/games/clock.ts`; types `src/ts/types/canvas.d.ts`; man `man/lib/canvas.md`; tests `src/test/ts/stdio/canvas.ts` (`StdioLibraryTest.canvas`), `computer/StdioFramebufferTest` (clock) |
| Direct display mode (#91): a pixel framebuffer per screen console and per monitor (`Terminal.CELL_WIDTH` × `CELL_HEIGHT` = 6 × 9 pixels per cell, one palette index per pixel, own palette; shown instead of the TTY, which renders on off screen). A `Terminal` has an optional pixel layer (`getPixels` / `setPixels`, `getPixelVersion`) that `DisplayCopy` copies onto the display; `TerminalState` sends it nibble-packed and deflated (`PixelCodec`, a whole frame at most once per tick; sizes in `PixelSyncBenchmark`); the client draws it as a texture (`TerminalPixels`: GUI, pocket, lectern, monitors). `TtyHandle.openFramebuffer` checks the caller (foreground group, `EPERM` / `EBUSY` / `ENODEV`), `FramebufferHandle` (`setPixels` with stride, `getPixels`, `fill`, `clear`, palette, `getFont` from `TerminalFont`) releases on the holder's end / kernel close and hides while it is stopped (`Kernel.ProcessWatcher`); the visible console / monitor buffer is copied onto the display once per tick (#57 A) | `core/tty/Framebuffer.java`, `DisplayCopy.java`, `Screen.java` (`Console.openFramebuffer`, `tick`), `core/terminal/{Terminal,TerminalFont}.java`, `core/apis/tty/{TtyHandle,FramebufferHandle}.java`, `core/kernel/Kernel.java` (watchers), `common/.../computer/terminal/{TerminalState,PixelCodec}.java`, `common/.../peripheral/monitor/ServerMonitor.java` (`tick`), client `render/text/TerminalPixels.java`; tests `core/tty/ScreenTest`, `computer/StdioFramebufferTest`, `ScreenDrawBenchmark`, common `TerminalStateTest`, `PixelSyncBenchmark`, gametest `Monitor_Test.Framebuffer_shows_pixels` |
| `image` (pixels, lines, boxes, .nfp / .nft on a Term), `Term.tabulate` / `page`, `system.gameDate` (#63), the `js` REPL (#3, #42) | `src/ts/rom/lib/image.ts`, `rom/lib/term.ts`, `rom/lib/system.ts`, `rom/os/bin/js.ts` (evaluator `rom/lib/internal/repl.ts`; tests `stdio/repl.ts`, `StdioReplTest`); types `src/ts/types/{image,term,system}.d.ts` |
| vi editor (#10): program, and the editor core without a terminal (buffer + undo, motions, Normal / Visual modes, registers, search, ex commands, view) | `src/ts/rom/bin/vi.ts` (`vim.ts`), `src/ts/rom/lib/internal/vi/` (`buffer.ts`, `editor.ts`, `normal.ts`, `motions.ts`, `registers.ts`, `search.ts`, `ex.ts`, `view.ts`, `tabs.ts`); tests `src/test/ts/stdio/vi.ts` |
| Config (#69): `config.define(name, schema)` → typed, validated values with defaults in `/etc/<name>.json`, `config_change` event on the bus; the `config` program | `src/ts/rom/lib/config.ts`, `rom/os/bin/config.ts`; types `src/ts/types/config.d.ts`; keys of the ROM are defined in `rom/lib/internal/shell/settings.ts` (`bash.*`, `motd.*`), `rom/bin/edit.ts`; tests `src/test/ts/stdio/config.ts` |
| Shell (M7, #72 / #59): command language (lexer/parser, aliases, expansion, globs), pipelines / redirects / lists, job table and job control, builtins, Tab completion | `src/ts/rom/bin/bash.ts`, `rom/lib/internal/shell/` (`syntax.ts`, `expand.ts`, `shell.ts`, `builtins.ts`, `metadata.ts`, `settings.ts`, `motd.ts`), `internal/tty.ts` (`waitForeground(group)`, `continueForeground` / `continueBackground`, `Job.background`), `internal/stream.ts` (`PipeWriteStream.onBrokenPipe` → SIGPIPE); tests `StdioShellLanguageTest`, `StdioShellTest` |
| Program metadata (#79): `util.defineCommand` / `parseArgs`, completion kinds, the build-time manifest `/rom/commands.json` | `rom/lib/internal/util/{command,parse_args}.ts`, `rom/lib/internal/completion.ts`, `src/build/compile-ts.mjs` (`ccRhino.commandManifest`, `ccRhino.assets`), `rom/lib/internal/shell/metadata.ts`; types `src/ts/types/util.d.ts`; tests `src/test/ts/stdio/command.ts` |
| Help: `man` (pager `internal/pager.ts`), man pages (`src/ts/rom/man/<program>.md`, `man/lib/<module>.md`), `motd` (`rom/motd.txt`), `import` | `src/ts/rom/os/bin/{man,motd,import}.ts`, `src/ts/rom/man/`; REUSE annotation in `REUSE.toml` |
| Linux basics (M8, #73): `touch less more head tail wc grep sort uniq tee df du find which sleep date env`; input helpers (`eachLine`, `readText`, `fileError`, `humanSize`, `numericArgs`), pager (`page`, `more`) | `src/ts/rom/os/bin/`, `rom/lib/internal/{program,pager}.ts`; tests `src/test/ts/stdio/coreutils.ts` (`StdioLibraryTest.coreutils`), `StdioCoreutilsTest` (TerminalHarness), gametest `devices_test.eject_umount` (`df` with a disk) |
| ROM (TypeScript, transpiled to `/rom`, bios to `bios.js`) | `projects/core/src/ts/` (`bios.ts`, `rom/os`, `rom/bin`, `rom/os/bin`, `rom/lib`, `types/`) |
| Legacy Lua ROM (removed in #76; reference only) | Git tag `lua-rom-last` (`projects/core/src/main/resources/data/computercraft/lua/`) |
| Core test harness (runs `/test.js` on a real computer; GraalJS unless `-PtestEngine=rhino`) | `projects/core/src/test/java/dev/averagewebdev/ccrhino/core/computer/ComputerBootstrap.java` |
| Interactive harness (real bios/ROM, type keys, read the screen; GraalJS unless `-PtestEngine=rhino`) | `core/computer/TerminalHarness.java` (used by `StdioShellTest`, `StdioTerminalTest`); ROM library tests: `StdioLibraryTest` + `src/test/ts/stdio/*.ts` |
| Engine unit tests (`JSMachineBuilder` + `Recorder` probe API) | `projects/core/src/test/java/dev/averagewebdev/ccrhino/core/engine/` |
| Games (#75): `/rom/games/{hello,worm,falling,paint,clock}.ts` on `PATH` (`[/rom/bin/<device>:]/rom/os/bin:/rom/bin:/rom/games`); rules/canvas/shared helpers in `rom/lib/internal/games/`; tests `src/test/ts/stdio/games.ts` (rules, `StdioLibraryTest.games`) and `StdioGamesTest` (TerminalHarness; harness mouse coordinates are 1-based) |
| Networking (M5, #70): `dgram` over modems (one modem channel, ports/addresses in the datagram, repeater support), `dns` (+ `/etc/hostname`, `/etc/hosts`, hostname queries on port 53), `rednet`, `gps`; the OS answers echo + hostname queries; programs `hostname`, `ping`, `gps`, `wget`, `curl`, `chat`; daemons in `/rom/os/sbin` with units in `/rom/services` (`gps-host`, `rednet-repeat`) | `src/ts/rom/lib/{dgram,dns,rednet,gps}.ts` (+ `dns/`, `rednet/`, `gps/` `promises.ts`), `rom/lib/internal/{net,hostname,lookup,rednet,gps,netd,chat}.ts`, `rom/os/bin/{hostname,ping,gps,wget,curl,chat}.ts`, `rom/os/sbin/`, `rom/services/*.json`; types `src/ts/types/{dgram,dns,rednet,gps}.d.ts`; tests `src/test/ts/stdio/{net,download}.ts` (`StdioLibraryTest.net`, `WebGlobalsHttpTest`), gametests `Net_Test` + `testMod/ts/computer/tests/net_test.*` (computer ids 2–12) |
| Audio (M9, #74): `Audio` (HTML media element, global, lazy), `audio` / `audio/promises` (notes, sounds, `speakers`), `audio/dfpwm` (streaming `Encoder` / `Decoder` over `internal/codec`), programs `speaker` / `dj` | `src/ts/rom/lib/internal/audio.ts` (player: feeding with back-pressure from `speaker_audio_empty`, sessions, keep-alive + owner-dead stop), `internal/audio_track.ts` (DFPWM / WAV tracks, magic-byte rejection), `rom/lib/audio.ts`, `audio/promises.ts`, `audio/dfpwm.ts`, `rom/os/bin/{speaker,dj}.ts`; types `src/ts/types/audio.d.ts`; tests `src/test/ts/stdio/audio.ts` (`StdioLibraryTest.audio`, fakes `FakeSpeaker` / `FakeDrive`), `StdioAudioTest` (TerminalHarness: Ctrl+C, detach), gametests `Audio_Test` + `testMod/ts/computer/tests/audio_test.*` |
| Gametest mod (TS test programs in `ts/computer/`, structures, Kotlin tests) | `projects/common/src/testMod/` |

## Runtime model (short)

- Globals, like Node: the engine injects only `require`; the bios adds `process`, `console`, the timer functions
  (`setTimeout`/`clearTimeout`/`setInterval`/`clearInterval`/`setImmediate`/`clearImmediate`) and `queueMicrotask`
  (`/rom/lib/internal/globals`, also `require('process')` / `require('console')` / `require('timers')`, same
  objects; the list is pinned by `JSSandboxTest.BIOS_GLOBALS`). The web-standard globals (M2, #67: `TextEncoder`,
  `TextDecoder`, `atob`, `btoa`, `URL`, `URLSearchParams`, `DOMException`, `Event`, `CustomEvent`, `EventTarget`,
  `AbortController`, `AbortSignal`, `structuredClone`, `fetch`, `Request`, `Response`, `Headers`, `WebSocket`,
  `MessageEvent`, `CloseEvent`, `Audio` and `MediaError` (M9), and the ES2026 `Uint8Array` base64 / hex methods) and, since 18.6c, `console` are installed **lazily** by the same
  file: an accessor that `require`s `/rom/lib/internal/<module>` on first read and then turns into a plain value (add a
  new one with `lazyGlobals(…)` there, to `JSSandboxTest.BIOS_GLOBALS` and `types/web.d.ts`). They follow the web
  standards, not Node (no `Buffer`; `fetch` has no streams / `Blob` / `FormData`). `fetch` and `WebSocket` sit on
  `internal/http` (request ids; the outcome arrives as `http_*` / `websocket_*` events, which they match by id with
  `events.on`) and hold a keep-alive handle (`internal/loop.handle`) while pending, so a program stays alive for them. There is no `print`/`write`: use `console.log` /
  `process.stdout.write`. There is no global `sleep`: `require('system').sleep(ticks)`.
- Module layout (#62, Phase 17.1): **every native (Java) module is `internal/<name>`** (`@cc.module internal/<name>` +
  `getNames()`; `internal/fs`, `internal/redstone`, `internal/screen`, `internal/http`, `internal/events`,
  `internal/turtle`, `internal/pocket`, `internal/commands`, `internal/system`, `internal/peripheral`, `internal/pty`;
  the engine's `internal/async`, `internal/loop`; Rhino's `internal/parallel` until 18.7c), each with an `internal/<name>/promises`
  flavour. Programs use the **ROM module** `/rom/lib/<name>.ts` (+ `<name>/promises.ts`, a ROM core module) that
  passes the native functions on and owns the public type (`types/<name>.d.ts`, `FsModule extends FSAPI`); the
  doclet declares `internal/<name>` (`declare module`), the wrapper's `.d.ts` the public name. `turtle` / `pocket` /
  `commands` only exist with their hardware (`JSRequire.HARDWARE_MODULES`: `MODULE_NOT_FOUND` when
  `internal/<name>` is missing). `http` has no public wrapper (programs will use `fetch`). Native error messages
  name the public module (`JSAPIBuilder`). Node names mean Node's modules: `events` is Node's `EventEmitter` module
  (`/rom/lib/events.ts`: the module *is* the class, from `internal/emitter`, with `once`, `on`, `errorMonitor`, …
  as statics), `os` is Node's `os` (`hostname`, `uptime`, `platform`, `type`, `release`, `version`, `arch`, `EOL`,
  `homedir`, `tmpdir`, `constants.signals`), `path` is Node's POSIX `path` (pure TS). `tslib` / `babel-helpers` keep
  their names. **Every module may require the native `internal/*` modules** (Phase 18.3, decided by the user
  2026-12-08; this ended #78's ROM-only rule, which `JSRequire` used to enforce): they come before files on
  `require.paths`, also for programs, `eval` and the REPL. The ROM wrappers stay the public modules, and the `.d.ts`
  still mark `internal/<name>` as meant for ROM library code. What a native function may do is checked where it
  acts, for the **calling process** (`Kernel.caller()`: `EventLoop.currentPid` on Rhino, the running `GraalProcess` on
  GraalJS; `IAPIEnvironment.callingProcess()` for core APIs), failing with an `EPERM` error: `internal/kernel`'s
  setters, `start` / `attach` / `exit` / `catchSignal` only for the caller and its descendants
  (`Kernel.mayControl`), `setForeground` only from the TTY's session and for a group of it (`mayControlTty`),
  `handleSignals` / `onSignal` / `onStateChange` / `setCloner` and `internal/loop.postRoot` root only (so the
  service manager is started by init, or without the OS by a test's root code: `internal/services.startManager()`),
  `internal/loop.failContext` / `stopContext` / `continueContext` by `mayControl` on the thread's process,
  `internal/peripheral.setDeviceFile` / `removeDeviceFile` root only (the OS). `FileSystem.mountRom` / `isRom` still
  tell the ROM mount apart (`FileSystem.mount` / `mountWritable` refuse any location inside `/rom`). Native module
  objects have a null prototype; `babel-helpers`, `tslib` and `internal/async` are frozen
  (`babel-preset-rhino/helpers.mjs` keeps the self-replacing helpers off the frozen object). The ROM's JS helpers in
  `/rom/lib/internal` (`internal/program`, `internal/tty`, …) are plain modules: anyone can require them by path, or
  by the bare name (`internal/program`) when `/rom/lib` is on `require.paths` (ROM programs and ROM tests use them).
  Running and describing programs (`internal/tty`'s job body, `internal/shell/metadata`) pass absolute paths they
  resolved themselves (`findProgram`, `resolveProgram`, `commandAt`), never a bare id. `ComputerBootstrap` tests of a
  native module use the test bios's `requireInternal(id)` or plain `require`.
- GraalJS modules (Phase 18.3): **native ES modules** (`import` / `export`, top-level `await`, `import()`), loaded by
  GraalJS through a read-only polyglot file system over the computer's mounts (`graal/ModuleFileSystem`,
  `ModulePath`: `/`-separated computer paths, `?query` = a fresh instance; no host files, no sockets, no other URI
  schemes). Bare specifiers resolve like `require` (ROM core modules, `node:`, natives as made-up modules
  `/@native/<id>.js`, `require.paths`); `.mjs` is ESM, `.cjs` CommonJS, a `.js` file is ESM when it has
  `import`/`export` declarations (`ModuleFormat`, confirmed by parsing). `import` of a CommonJS file goes through a
  made-up module whose default export is `module.exports` (or its `default` with `__esModule`) and whose named exports
  are lexed from the source; `require` of an ES module evaluates it synchronously and returns its namespace (or its
  `"module.exports"` export). A ROM ES module imported *by name* (`import fs from 'fs'`) is read through a builtin face
  (`/@builtin/rom/lib/fs.js`, 18.4) whose default export is the module's namespace or `"module.exports"`, as on Rhino
  and in Node; an import by path has no default. `require` of an ES module throws its evaluation error (each time, as
  Node; `js.esm-eval-returns-exports` is off so the nested eval throws, and the copy GraalJS throws later from a
  promise job is dropped: `FailureKind.HANDLED`), and `ERR_REQUIRE_ASYNC_MODULE` for a graph with top-level await. The
  runtime's `main` imports the program. Rhino keeps the CommonJS loader (`JSRequire`).
- `system` (`/rom/lib/system.ts`) around `internal/system` adds the process table (#60): `system.processes()` /
  `process(pid)` (`ProcessInfo`: pid, ppid, pgid, sid, argv, cwd, tty (null without a controlling TTY), startTime,
  state `'running' | 'stopped'`, service) and `Signal` (`SIGHUP` 1, `SIGINT` 2, `SIGQUIT` 3, `SIGKILL` 9, `SIGUSR1` 10,
  `SIGUSR2` 12, `SIGTERM` 15, `SIGCONT` 18, `SIGSTOP` 19, `SIGTSTP` 20) for `process.kill(pid | -pgid, signal)` /
  `child.kill(signal)` (Node's names work too). Signals (#68) have Node's default
  actions — end with 128 + number (no `'exit'` listeners after SIGKILL), stop (`SIGSTOP`/`SIGTSTP`: the job's thread
  tree is suspended, `EventLoop.suspend`), continue — unless the program listens (`process.on('SIGTERM', …)`,
  delivered by `EventLoop.post` into the program's thread; not SIGKILL/SIGSTOP). It is also the computer's **event
  bus** (`internal/events`): `system.on/once/off(event, listener)` (return the module), `system.emit`,
  `system.listenerCount`; `'processStart'` / `'processEnd'` are friendlier names of `process_start` / `process_end`.
- ROM process model (Phase 18.5; GraalJS is the only engine since 18.7b, `MachineEngines` boots GraalJS's build of the
  bios and ROM): every job is a kernel process with its own context. `internal/tty` creates it (`kernel.spawn`) and
  starts it with `kernel.start(pid, { program: '/rom/os/process.js', env, data })`; the child (`/rom/os/process.ts` →
  `internal/tty.runChild`) builds its `Job` from `data` (streams as descriptors: TTY / pipe handles, a file path,
  `ignore`; other streams are bridged through a pipe the parent copies from) and imports the program
  (`internal/process.importModule`, since the ROM is compiled for Rhino too, which cannot parse `import()`). The parent
  sees its children through the machine's statuses (`cc:child` event, `reap`, blocking `waitChild(pipes?)`), so
  waiting blocks in the kernel, never in a nested loop. The child runs its own `'exit'` / signal listeners and reports
  its failure through `internal/process.setHooks`. Processes talk through kernel messages (`send(pid, value)`,
  `receive`, `tryReceive`, `cc:message`): the service manager runs in the root (pid 0) and answers
  `{ service: { id, op, name } }` requests; its logic is async (`bootAsync`). Each process
  has an environment snapshot of its own; a job's children in its own session get SIGTERM when it ends and SIGKILL 2 s later if still running (the ROM asks, `childExit` → `internal/kernel.terminate`; the kernel escalates, `Kernel.killOverdue` on the watchdog thread; it leaves other orphans alone); a broken pipe sends its writer SIGPIPE. The ROM has
  no engine branches any more (18.7b removed `internal/engine`, `parallel`, `async.unwrap` and the sync `rednet` /
  `gps` wrappers; Rhino's build of the ROM still compiles until 18.7d but no longer runs).
  Tests: `GraalJSShellTest` (`TerminalHarness.bootGraal`: bash, pipes, Ctrl+C / Ctrl+Z, signals, services),
  `GraalJSRomTest`.
- Kernel (Phase 18.1, `core/kernel`): every computer has a Java `Kernel` that owns the process model — the process
  table (`KernelProcess`: pid, ppid, pgid, sid, argv, cwd, tty, state, service, background, caught signals; pid 0 is
  the root = bios + OS), the rules for new sessions / groups, each TTY's session and foreground group, `Signal` (numbers,
  messages, default actions), `kill` / `killGroup` and Ctrl+C / Ctrl+Z (`routeInput`, once the OS called
  `handleSignals()`). It decides; the engine delivers through a `ProcessRuntime` per process (`terminate`, `stop`,
  `resume`, `signal`, `interrupt`, `close`). The executor drives the kernel, which wraps the engine's `IMachine` (the
  host of the computer's processes, `MachineEnvironment.kernel()`); the engine is chosen per computer
  (`MachineEngines`; since 18.7b only `graaljs`): the computer's own choice (`computers.json`,
  `ComputerEnvironment.engine()`, read at every boot; `/ccrhino engine`, the `engine` program, `system.setEngine`), else
  the server's default (`default_engine` in the server config, overridden by `-Dcc-rhino.engine`; GraalJS). A stored
  `rhino` is ignored with a warning and boots GraalJS; `setEngine('rhino')` throws. Tests reach Rhino only through
  `MachineEngines.rhinoForTests()` (`-PtestEngine=rhino`) until 18.7c. The Rhino notes below describe that code. On Rhino every process is a job's thread tree in the one context:
  `internal/kernel.attach(pid)` tags the job's thread (`JSThread.pid`, inherited like the context) and `RhinoProcess`
  maps the runtime calls onto `EventLoop.failThread` / `suspend` / `resumeThread` / `post`. ROM library code reaches the
  kernel through the native `internal/kernel` (`spawn`, `start`, `attach`, `exit`, `info`, `list`, `kill`,
  `killGroup`, `foreground`, …; types `kernel.d.ts`); `internal/tty`'s `Job` keeps the program's own JS state
  (streams, listeners, TTY modes, waiters) and reads / writes its table fields through it. `CpuPermit` (one holder per
  computer, fair) and `Watchdog` (on GraalJS the root's work before the OS's `endBoot()` gets 60 s instead of 7 s:
  `GraalWatchdog.BOOT_TIMEOUT`) (soft `interrupt`, hard `close` of only the holder) are tested but, on Rhino, held
  around each event by the root and replaced by `TimeoutState`; they run per process from 18.2 on. **Processes share no
  objects:** a queued native event is converted once per listening process, and `system.emit` / `system/promises.emit`
  / `fireNow` hand listeners of another process a structured clone of the arguments (`internal/kernel.setCloner`, the
  ROM's `structuredClone`, registered by `internal/globals`; one clone per process, made before any listener runs;
  uncloneable values throw `DataCloneError` at the emitter). Listeners of the emitting process get references.
- TTYs (#50): a TTY is native (`core/tty`): a pair of pipes (`Pipe`) plus a line discipline (cooked:
  echo, editing, Ctrl+U/D/C; raw: passed through), created virtually (`internal/pty`) or owned by a device. A
  `TerminalEmulator` renders a TTY's output onto a `Terminal` grid (VT-style: pending wrap, scrolling, SGR colours →
  CC colours plus the CC extension `38/48;6;i`; truecolor `38/48;2;r;g;b` (also `38:2::r:g:b`) and 256 colours take the CC
  colour whose current palette entry is nearest; Unicode sextants U+1FB00–U+1FB3B and `█ ▌ ▐` become CC's 2×3 block
  characters exactly, half / quadrant blocks approximately (`TerminalEmulator.mosaicPattern`, #90), cursor/erase sequences, the blit sequence `ESC P cc-blit;fg;bg;text
  ESC \`, mouse modes, the alternate screen `?1049`, the kitty keyboard flag stack); an `InputEncoder` turns keys/chars/mouse into what a terminal
  sends: legacy VT bytes, or the kitty keyboard protocol (`CSI code;mods:event;text u`: presses, repeats, releases)
  when a program pushed flags (`CSI.pushKeyboardFlags`; only in raw mode). GLFW key codes: `core/tty/GlfwKeys`. Colours
  are ANSI indices 0–15, mapped one-to-one onto the 16 CC colours (`TerminalEmulator.ANSI_COLOURS`, VGA order with
  3 = brown, 14 = orange); the ANSI index is the `Palette` entry. Programs change what an index shows with xterm's
  OSC 4 / OSC 104 (`CSI.setPaletteColor` / `resetPalette`; `ESC c` resets too); each console keeps its own palette
  (`Screen.copyToDisplay` copies it), and the device reports it back through `Tty.setPaletteSource` →
  `TtyHandle.getPaletteColor`. Every computer has a
  `Screen` (module `screen`) with virtual consoles (1 on normal, `advanced_consoles` on advanced computers; Alt+1…9);
  it stays inactive until a script activates it (the ROM's `internal/tty` does), then mirrors the visible console onto
  the computer's terminal once per server tick (`Screen.tick()` from `Computer.tick()`, #57 A); keys, typed characters, pastes and the mouse reach it through `EventComputerInput` and are
  **not** queued as events (no `key`/`key_up`/`char`/`paste`/`mouse_*` events for scripts). As in a Linux terminal the
  client pastes with Ctrl+Shift+V / Shift+Insert / the middle button (plain Ctrl+V is a key): as typed text, or
  bracketed (`ESC[200~ … ESC[201~`) once a program asked (`CSI.bracketedPaste`, mode 2004; readline does). The right
  Alt key is AltGr (`InputEncoder`): it types a key's third character instead of being a modifier (#64: let the
  client decide, layout-independently). The mouse
  belongs to the terminal until a program asks for it (`CSI.mouse`); then clicks are reports in its input and the
  middle button pastes only with Shift (`Terminal.mouseReporting`, synced to the client). Scrollback (#92): each
  console's emulator keeps the rows that scroll off the top of its normal screen, with colours
  (`TerminalEmulator.setScrollbackLimit`, `scrollback_lines` = `CoreConfig.scrollbackLines`, 500; monitors keep none);
  `Screen` takes Shift+PageUp / PageDown (half a screen), Shift+Up / Down, Shift+Home / End and the wheel (while no
  program has the mouse) and shows the scrolled view itself (`copyToDisplay`, server side: the client just renders),
  with `[+n]` top right and no cursor; the view stays on its rows while output arrives (`scrolledOff` counter), any
  other key, typed character or paste returns to the bottom. On the alternate screen there is none: the keys go to the
  program and the wheel sends cursor keys (alternate scroll, mode 1007, on by default, `CSI.alternateScroll`; a job's
  end turns it on again). `ESC [ 3 J` (`CSI.clearScrollback`) empties it, the screen stays; `clear` sends it, `clear -x`
  does not. Monitors have
  a TTY too (`monitor.getTty()`; the peripheral itself only keeps the text scale — there are no drawing or palette
  methods on monitors any more). A TTY that changes size queues `tty_resize(tty)` (monitors, virtual TTYs), which
  `WriteStream` turns into `'resize'`. There is no native `term` module any more: the ROM module `term` (class `Term`)
  draws by writing ANSI into a TTY, and `tty.CSI` (source: `internal/csi`, also used by `util`/`console`) holds the
  escape sequences (no raw `'\x1b[…'` in ROM code).
- Devices (#61): every peripheral has an id like computers and disks (`monitor_3`), the same on every computer and
  wherever it is attached, and a random UUID next to it (#89, `DeviceIds.Stored`; `peripheral.getUuid`, `uuid` in
  `DeviceInfo` / wrapped devices, `/dev/by-uuid/<uuid>`, a UUID finds the device wherever an id does:
  `PeripheralAPI.find`, `ComputerEnvironment.deviceUuid` ← `DeviceIds.uuidOf`). Both are stored with the device
  (`DeviceIds` in `ServerContext`), made when a computer first attaches it: a block's in its block entity as a data attachment (`PlatformHelper.getDeviceIds`: NeoForge
  `AttachmentType`, Fabric `AttachmentRegistry`; ours and other mods' blocks alike), so a broken and re-placed block
  gets a new id; a monitor's on its origin (`MonitorBlockEntity.keepDeviceIds`: a merge keeps the biggest old
  monitor's id, a split leaves it with the origin's part, a removed origin hands it on); a moving turtle takes its own
  along (`DeviceIds.move`); a turtle / pocket upgrade's in the upgrade data of its side (data component
  `cc_rhino:device_id` = id + UUID, kept in the turtle / pocket item, dropped on unequip). A device with nowhere to keep one gets a
  server-lifetime id (`transientId`). A copied block (structure, Ctrl + pick block) whose id another loaded block holds
  gets a new one. The counters of computer, disk and device ids are `SavedData` (`IDAssigner`, `data/cc_rhino_ids.dat`,
  skipping ids whose `<kind>/<id>` folder exists); there is no `ids.json` / `device_ids.json` any more (no migration). `PeripheralAPI` keeps **one registry** for devices on the sides and devices a
  peripheral attaches (`IComputerAccess.attachDevice` / `detachDevice`; wired modems attach their network's
  peripherals — there are no `*Remote` methods or `peripheral_hub` any more); a device reached twice is attached once.
  Events and `getAttachmentName()` carry the id; a side name still finds its device (`getDeviceOn(side)` gives the
  id). `peripheral` is a ROM module around the native `internal/peripheral` (`list`, `get`, `wrap`, `find`,
  `on('attach' | 'detach')`); every function takes an id, a `/dev` path or a side. The OS (`internal/devices`, started
  in `rom/os/index.ts`) names devices in `/dev` per type with the lowest free number (`/dev/monitor0`, reused after a
  detach): `DevMount`, read-only character devices (`isCharacterDevice()`) holding `{"id":…,"uuid":…,"types":[…]}`
  (also as `/dev/by-uuid/<uuid>`; `DevMount` allows one directory level), filled
  through `internal/peripheral.setDeviceFile` / `removeDeviceFile` (not passed on by `peripheral`); it emits
  `device_attach` / `device_detach`. A BEL in a program's output (not one ending an OSC) makes `tty.WriteStream` emit
  `tty_bell`; the OS plays it on the first speaker (`playNote('bell', 1, 12)`, at most once per tick).
- Networking (M5, #70): `dgram` sockets send *datagrams* `{ dgram: 1, src, dst, sport, dport, id, ttl, data }` as modem
  messages on one channel (`internal/net` `CHANNEL`) through the computer's own side modems (`net.modems`); the address is
  the computer id, `(src, id)` dedupes copies, `ttl` bounds repeaters (`rednet-repeat` passes datagrams on, GPS uses ttl 0).
  Every computer's OS (`internal/netd`, started in `rom/os/index.ts`) answers echo (port 7) and hostname queries (port 53), so
  without the OS (engine tests, the gametest bios) a test calls `require('/rom/lib/internal/netd').start()`. `rednet` keeps
  one reuseAddr socket per program (`WeakMap` keyed by the job context). Datagrams to the own computer go through the event
  `net_loopback` (not through a modem). Modem methods go through `peripheral.call`, which is refused in async code and
  in `emit()` listeners of other threads: touch a modem only from `setImmediate` / timers, native event listeners or a
  program's own code (`dgram` opens the channel and transmits that way; `FakeModem` + `stdio/net-modem.ts` test it).
  ROM `.json` files (service units in `rom/services/`) are copied by `compile-ts.mjs`
  (`ccRhino.copyJson`). Gametests with several computers use ids 2–12 (CCTestCommand copies the test programs to each).
- Node-style stdio (#34) is ROM TypeScript in `/rom/lib`: `process`, `console`, `util`, `readline`,
  `readline/promises`, `tty`, `term`, plus `geometry` (immutable `Point` / `Vector`) and `color` (immutable RGBA
  `Color`; `Dye`, the 16 dye ids, e.g. for bundled cables). These "ROM core modules" resolve before `require.paths` and with a `node:`
  prefix (`JSRequire.ROM_CORE_MODULES`). `tty` has Node's `ReadStream`/`WriteStream` over native TTYs plus the `TTY`
  class; `process.stdin/stdout/stderr` are those of the first screen console (`/rom/lib/internal/tty.ts`). While a
  ReadStream flows, the TTY pushes what can be read as `pipe_data` events; `stream.on(...)` registers native listeners
  in the *calling* thread, so a program's stdin handlers may block and die with the program. Input typed while stdin
  is paused stays in the TTY (type ahead). Keys: `ReadStream` emits browser-like `'keydown'` / `'keyup'`
  (`TtyKeyInput`: `key`, `code`, `repeat`, `ctrlKey` …, decoded by `internal/keys`; compare `code` against the `Key`
  constants, `KeyboardEvent.code` strings), delivered key by key in typed order across a job's listeners; there is no
  Node `'keypress'` / `emitKeypressEvents` (readline edits on `'keydown'` too). In raw mode on a device TTY the stream
  asks for the kitty protocol (`setKeyboardProtocol('kitty' | 'legacy')`, kitty by default, saved per job), while
  `'data'` / `readSync` still get keys as legacy bytes (`toLegacy`, so `data === '\u0003'` works). `process` follows
  Node's API strictly; everything beyond it (cursor, colour indices — `ColorIndex.RED` … — and the palette, blit, reading keys:
  `readKey`/`readInput`) is on `Term` (`new Term()` uses `process.stdin/stdout`). Programs run as **jobs** (`/rom/lib/internal/tty`: `run`, `Job`): a job is the *context*
  of the program's thread (`internal/loop.setContext(job, ttyId)`, inherited by every descendant thread, timer and
  listener, also after a parent returns), so `process` (stdin/stdout/stderr, argv, cwd, exitCode, pid) always means
  the calling program; a child's `chdir` does not move its shell. Programs are started through `child_process`
  (`spawn`/`spawnSync`/`exec`/`execSync`; `stdio`: 'pipe' = native pipes, 'inherit', 'ignore', an array per stream,
  or a TTY; `detached`, `env`, `input`) or `child_process.run(program, args, { tty?, cwd? })` (waits with the
  caller's streams, returns the exit code; was `os.run`). A job's stdin/stdout/stderr are streams (#68: a TTY's, a
  native pipe's, a file's — `internal/stream`; `isTTY` false for pipes and files) plus an optional controlling TTY
  (`job.tty`), and it has its own environment, a process group and a session. Every TTY has a foreground process group
  (`internal/tty.setForeground`): only its listeners get the TTY's input, Ctrl+C sends it SIGINT, Ctrl+Z SIGTSTP.
  Interactive bash runs each command as a job in a new group in the foreground (`runForeground`; a stopped one is
  reported and `fg` continues it); non-interactive bash (`bash -c`, backing `exec`) uses `spawnSync`. A failing
  program is reported on its own stderr (not one SIGINT ended). Services (#68) are jobs of the service manager
  (`internal/services`, started by init before the first shell): own session, no TTY, stdout/stderr appended to
  `/var/log/<name>.log`; units in `/rom/services` / `/etc/services`, `service` module, `systemctl`. The OS layer (`rom/os/index.ts`) runs a shell on every shown console that no program uses (getty-like,
  `console_show` / `tty_released` events; `chvt`); see job lifetime below. `readline.Interface#question` without a callback **blocks**; `readline/promises` returns a promise (hand-written —
  the engine's generated `/promises` modules exist only for native modules).
- Timers (#45): `setTimeout` & co. are ROM TypeScript (`/rom/lib/timers`, `timers/promises`) over a native queue
  (`JSTimers`, via the engine-internal `internal/loop` module). Delays are rounded up to whole ticks (≥ 1 tick, so
  `setTimeout(cb, 0)` waits for the next tick); one CC timer per pending timer; timers due in the same tick run in
  due-time/creation order (`MachineTimers.start` reports the due tick, as CC queues same-tick `timer` events in
  hash order). Callbacks run in the creating thread (may block, discarded when it stops); they return a Node-like
  `Timeout` (`ref`/`unref`/`hasRef`/`refresh`/`close`, `Number(t)` = id).
- Job lifetime (#46): after a program's `main()` / top-level code returns, the job (`internal/tty`) blocks in
  `internal/loop.waitIdle()` until the job's thread is idle (`EventLoop.isIdle`): no child threads and no *ref'd*
  pending work — blocked calls, pending `/promises` operations, queued immediates/microtasks, ref'd timers, ref'd
  keep-alive handles (`handle(onOwnerDead?)`/`handleRef`/`handleClose`; tty holds one per `process.stdin` listener while stdin
  flows). `handle(onOwnerDead)` also takes a hook that the event loop calls once, as the root thread, when the owner is stopped
  before the handle was closed (`EventLoop.purge`): `fetch` / `WebSocket` use it to abort the request / close the socket of a program
  that was ended (Ctrl+C, `process.exit`, an error), which would otherwise keep its slot of `httpMaxRequests` / `httpMaxWebsockets`. Plain pending promises and `system.on` listeners don't count (Node semantics). If `main()` returned a
  thenable (`async main`, #44), its rejection is the program's error (exit code 1). `process.exit()` ends the
  program at once, as in Node, also from a callback or another thread while its main code blocks
  (`internal/loop.exitContext`: the job's thread fails with the end signal). Otherwise the job throws its end signal
  (`exitCodeOf` → `null` for a normal end), which *stops* the job's thread: everything it left behind (listeners,
  unref'd timers, reactions, spawned threads) is discarded and nothing runs after the prompt. Daemons that outlive
  their program are not supported yet.
- Blocking calls look synchronous. A Java method returns a `MethodResult` with a destination
  (`TIMER` / `IO` / `YIELD`); `JSMethodBridge` captures a Rhino continuation, `EventLoop` parks it in the matching
  bucket, and `JSMachine.handleEvent` resumes it when the event arrives. Other `system.on` listeners keep running
  meanwhile.
- Main-thread work: `@ScriptFunction(mainThread = true)` or `TaskCallback`; externally-completed work (turtle
  command queue) uses `TaskCompletion.await(taskId)` and the standard `task_complete` event.
- Return values: one value per call. `void` / `MethodResult.of()` is `undefined` in JS, a `null` return (`@Nullable`,
  typed `T | null`) is `null`; `@ScriptFunction(undefinedIfNull = true)` turns a `null` return into `undefined` (typed
  `T | undefined`, for Node APIs like `fs.statSync(…, { throwIfNoEntry: false })`). Main-thread functions keep the
  difference too (`TaskCallback` returns the function's `MethodResult`); fs callbacks get `undefined` data when there
  is none, as in Node. Can-fail actions return a `Result` record (`{ success, reason? }`); structured data
  should be Java **records** (converted by reflection in `JSValues.toJs`, field names = component names).
  Real errors are thrown (`ScriptException`).
- Binary data (#66, decision (g): `Uint8Array`, no Node `Buffer`): `byte[]` and `ByteBuffer` (its remaining bytes)
  become a fresh `Uint8Array` (`JSValues.toJs`, one `System.arraycopy`); a JS `ArrayBuffer`, typed array of any element
  type or `DataView` becomes a read-only `ByteBuffer` holding a copy of the bytes it covers (`JSValues.toJava`, also
  inside objects/arrays, e.g. modem payloads, which therefore arrive as `Uint8Array`). `IArguments.getBytes` /
  `optBytes` / `getBytesCoerced` (and `ByteBuffer` parameters) accept binary data or a string (Latin-1, one byte per
  char). The tsdoclet types `ByteBuffer` / `byte[]` returns as `Uint8Array` and `ByteBuffer` parameters as
  `string | ArrayBufferView | ArrayBuffer`. Text stays `String`: decode/encode explicitly where bytes are text
  (`fs` encodings, text-mode handles, websocket text frames).
- A failed blocking call (`task_complete` with `ok = false`) throws a normal, catchable JS `Error` at the call site
  (`JSCallShim`). `ScriptException` extra properties (e.g. fs `code`) are copied onto the error (`JSErrors`).
- Continuations only work when JS is entered via `executeScriptWithContinuations` / `callFunctionWithContinuations`.
  A JS callback invoked directly from Java (`fn.call(...)`) **cannot** call blocking APIs — schedule it through
  `JSScheduler.callLater` instead. Blocking APIs also fail inside generators and promise jobs (Rhino runs them
  through Java): there they throw "`x.y` blocks and cannot be used inside async code — use require('x/promises')
  instead" (`JSPromises.blockingError`). Methods that may block are rejected *before* they run, also in other native
  callbacks (`forEach`, a `Promise` executor): `JSMethodBridge` captures the continuation *before* calling such a
  method and drops it if the method returns immediately. "May block" = a `MethodResult` return or `mainThread`, and
  for `IFunction`s / `IDynamicObject` methods everything not declared otherwise (`IFunction.nonYielding(fn)`,
  `IDynamicObject.isNonYielding(i)`).
- Concurrency on Rhino (until 18.7c; the ROM's `parallel` module left in 18.7b): green threads. Every parked continuation, listener, microtask and
  `setImmediate` belongs to a thread; stopping a thread discards them; a *stopped* (suspended) thread tree keeps them
  held until it is continued. Ctrl+C typed on a TTY in cooked mode (as on Linux: `Tty.setOnInterrupt` → `terminate`
  event carrying the TTY id; the GUI's terminate button sends the visible console's; there is no Ctrl+T any more; in
  raw mode Ctrl+C is just the key `\x03`) is SIGINT for the TTY's foreground process group; Ctrl+Z (`tty_suspend`)
  is SIGTSTP. The OS handles `terminate` itself (init calls `internal/tty.handleSignals()`, which calls
  `internal/loop.handleSignals()`); without the OS (engine tests, the gametest bios) the engine still raises
  `Error("Terminated")` in the threads waited for by `internal/parallel.waitFor*` (`JSThread.isForeground`). There is deliberately **no** public `pullEvent`/`queueEvent`.
- Events: native events (`@Event` records → `EventMap`) are queued with `queueEvent(record)` from any thread and reach
  listeners on a later tick (listeners may block; blocked calls waiting for the event are woken). `system.emit(name,
  ...args)` delivers *script-defined* events synchronously (Node semantics, returns "had listeners"); native names
  are rejected (`ERR_RESERVED_EVENT`), custom ones are typed by augmenting `CustomEventMap`. Java code already inside
  the machine (a script method) can use `JSEventEmitter.current().fireNow(record)`. `emit` is a JS function
  (`JSEventEmitter.installEmit`) so that listeners of the calling thread and its ancestors may block (blocking the
  caller); listeners of unrelated threads, and every listener called by `fireNow` / `system/promises.emit` or by an
  `emit` inside `forEach` & co. (#38), cannot block. Listeners in another process get structured clones (see Kernel). `@Event` holders outside core must be registered with `Events.register` (e.g. `PeripheralEvents` in
  `ModRegistry.register`), or scripts could emit them.
- Async model (#35): blocking stays the default. Every native module `x` also exists as `require('x/promises')` with
  the same functions returning real `Promise`s (`fooSync` + callback `foo` pairs collapse to a promise `foo`, as in
  Node's `fs/promises`); objects returned through it get promise methods too. Rhino's promise jobs run in the event
  loop's microtask queue (`JSMachine.CCContext.enqueueMicrotask` → `EventLoop.schedulePromiseJob`). A pending
  operation is parked like a blocking call, but with a `Waiter.Promised` instead of a continuation.
  `require('async')` has `run(function* () {…})` (yield = await; `unwrap` left in 18.7b);
  TS `async` functions, async generators and `for await` work: Babel lowers them to generators driven by the
  `babel-helpers` module (`Symbol.asyncIterator` is polyfilled); `require('tslib')` is native too, for TS compiled
  elsewhere (`importHelpers`; it also has the `#private` helpers). Rhino has no `async`/`await` syntax. Generator functions inherit
  from `Function.prototype` only because the global scope is a `TopLevel` (`JSMachine`; without it Rhino never creates
  the hidden `GeneratorFunction`).
- Promise reactions belong to the thread that registered them (`Promise.prototype.then` is wrapped, see `JSPromises`):
  a stopped thread's reactions never run. A pending `/promises` operation of a stopped thread is discarded and its
  promise rejected with `Error("Terminated")`, so other threads awaiting it don't hang. Aborts inside promise code are
  noted by the event loop (`EventLoop.noteAbort`), as Rhino's promise machinery catches them.
- Unhandled rejections (`EventLoop.checkRejections`): a rejection without a handler at the end of a microtask drain
  fails the thread that created the promise with `Error("Unhandled promise rejection: …")` (Node ≥ 15 semantics; bash
  prints it like any program error). If that thread is the root thread or already returned, the error goes to the
  `unhandled_rejection` event (bash prints it); a stopped thread's promises never report. Rhino's own
  `UnhandledRejectionTracker` is unusable (static map shared by all computers), so the global `Promise` is a wrapper
  that reports every new promise.
- Programs are loaded with `require.uncached` (fresh every run); libraries use the cached `require`.
- `fs` follows Node.js semantics and signatures (options objects, `withFileTypes`, `recursive`, Node error codes;
  `readFile` without an encoding returns a `Uint8Array`);
  CC-specific calls (`getDrive`, `getFreeSpace`, …) are extensions.
- Sandbox: `initSafeStandardObjects` + deny-all `ClassShutter`; the allowed globals are pinned by `JSSandboxTest`.
  On Rhino programs and the ROM share one realm whose built-ins (and the ROM modules' exports objects) are mutable,
  so the realm is **no security boundary**: rights are checked in Java for the calling process (see above), not by
  hiding modules. Closing the realm would need frozen built-ins (SES-style lockdown), which would break user
  polyfills. On GraalJS every process has its own context.

## Conventions

- **Writing ROM/test TS:** modern syntax works (#47): `class` (fields, `#private`, static blocks, `extends Error`/`Map`),
  `const`/`let` anywhere, spread, rest/default parameters (native), destructuring,
  `new.target`, `async`/`await` — Babel (`babel-preset-rhino`) rewrites what Rhino gets wrong. ES module syntax
  (`import fs from 'fs'`, named exports; see "Module syntax" above). Type-only imports may use `import type`.
  Leaving a `for-of` early closes the iterator (a generator's
  `finally` runs; native in Rhino). What is left: decorators and `using` are unsupported (a missing
  helper fails the build). Hand-written JS that bypasses the pipeline (Java text blocks, engine-test snippets) still
  has to respect Rhino: no `class`, no spread in calls, no `const` in loops.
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
  - **Ending**: `process.exit(code?)`, from anywhere (a listener, a timer, another thread), or by letting the pending
    work run out. No hand-written cleanup: the job's end drops every listener, timer and thread of the program,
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

Tracked as GitHub issues on `average-web-dev/CC-Rhino` (labels `security`, `bug`, `todo`, `enhancement`).
Check `gh issue list --repo average-web-dev/CC-Rhino` before starting work so you don't duplicate effort.
