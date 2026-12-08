# GraalJS evaluation — Phase 1: Rhino inventory

Branch `experiment/graaljs-eval` (cut from `phase17` at `a65a20d7e`). Every claim is marked
**[V]** = verified (code read, command run) or **[A]** = assumed.

## Rhino version

- **[V]** Not the Maven artifact. `gradle.properties` sets `rhinoGit=https://github.com/average-web-dev/rhino.git`,
  `rhinoBranch=rhino_1_9_backports`; `settings.gradle.kts` turns that into a Gradle source dependency that replaces
  `org.mozilla:rhino` (the `libs.versions.toml` entry `rhino = "1.9.1"` is only the coordinate being substituted).
  Optional `-PrhinoDir=<path>` substitutes a local checkout instead.
- **[V]** Branch head `52300a84d` (cached clone in `.gradle/vcs-1/rhino_*/rhino`, equal to `git ls-remote` on
  2026-12-07), `version=1.9.3-SNAPSHOT`, `git describe` = `Rhino1_9_2_Release-22-g52300a84d`.
- **[V]** On top of 1.9.2: 10 merged branches — iterator helpers, Reflect/Proxy `get` receiver, destructuring rest,
  `Error.stack` CCE, generator-function prototype without `TopLevel`, rest params via `apply`, ES6 `yield` parsing,
  compiled-generator `yield` codegen, `for-of` iterator close, and **`679628c34` "Add resource limits and
  interruptible built-in loops"** (authored in this project: `setMaximumStringLength`, `setMaximumArrayBufferLength`,
  `setMaximumArgumentsLength`, array built-ins counting towards the instruction threshold).
- **[A]** The resource-limit commit is not in upstream Rhino; the engine depends on it (see "Instruction limits").

## Where Rhino is used at all

- **[V]** Java/Kotlin files importing `org.mozilla.*`: 21 in `projects/core/src/main/java/.../core/engine/`
  (≈4.9 k LOC in the package) plus `core/apis/FSAPI.java` and `core/apis/EventsAPI.java`. Nothing in
  `common`, `forge`, `fabric`, `core-api` or any test imports Rhino.
- **[V]** The seam is `IMachine` (`handleEvent`, `close`, `printExecutionState`) + `MachineEnvironment`.
  `ComputerContext` (default factory `JSMachine::new`), `ServerContext`, the gametest `ManagedComputers.kt` and the
  test fixture `KotlinMachine.kt` only see `IMachine` / the `JSMachine` constructor.
- **[V]** Build: Forge `jarJar(libs.rhino)`, Fabric `includeRuntimeOnly(libs.rhino)` (one jar, no further deps).

## Inventory by concern

Coupling: **high** = the design depends on a Rhino-only feature; **medium** = Rhino API used throughout, but a
mechanical equivalent is plausible; **low** = isolated use.

| Concern | Files | What is Rhino-specific | Coupling |
|---|---|---|---|
| Contexts & scopes | `JSMachine` | One `Context` per computer from a custom `ContextFactory`/`Context` subclass (`CCContext`), entered/exited around every `handleEvent` on whichever `ComputerThread` worker runs it. `initSafeStandardObjects(new TopLevel())`; `REMOVED_GLOBALS` (`Continuation`, `Script`, `With`, `Call`, `__GeneratorFunction`). `hasFeature(FEATURE_LITTLE_ENDIAN)`. Per-machine helpers stored with `cx.putThreadLocal` (`JSPromises`, `JSScheduler`, `JSEventEmitter`). **[V]** | medium |
| **Continuations** | `JSMethodBridge`, `EventLoop`, `JSCallShim`, `JSParallel`, `JSPromises`, `JSLoopModule`, `JSScheduler`, `JSRequire`, `Waiter`, `Strand` | Interpreter mode (`setOptimizationLevel(-1)`) is required. Capture: `cx.captureContinuation()` in `JSMethodBridge` (every native call that may block), `JSParallel` (`waitFor*`), `JSPromises.unwrap`, `JSLoopModule` (`waitIdle`). All JS is entered through `executeScriptWithContinuations` / `callFunctionWithContinuations` (bios, listeners, timers, microtasks, `setImmediate`, thread start) and woken with `resumeContinuation` (`EventLoop.resume`). `JSCallShim` exists because a continuation can only be resumed with a value, not an exception (interpreted wrapper rethrows a failure marker). `JSRequire`/`REQUIRE_SETUP_JS` and `JSScheduler` keep module bodies and callbacks in interpreted frames so capture works through them. **[V]** | **high** |
| Green threads / process model | `JSThread`, `Strand`, `JSTaskGroup`, `JSParallel`, `EventLoop` (+ ROM `internal/tty`, `child_process`, `bash`) | Many continuations of one computer are parked at the same time, one per blocked strand: every `parallel` thread, every program (a job = a thread tree with its own context), listeners that block, held work of stopped (`SIGSTOP`) jobs. Killing a thread drops its continuations. The ROM's whole job control / services / shell is built on this. **[V]** | **high** |
| Serialised script state | — | None. No `ObjectOutputStream`/serialisation in `core`/`common` main code; `BaseFunction` subclasses carry `@SuppressWarnings("serial")` "never serialized". The machine is created fresh on `TURN_ON` (`ComputerExecutor.createJSMachine`). **[V]** Computers reboot after a world reload as in upstream CC **[A]**. → **No persistence blocker.** | none |
| Host object exposure | `JSAPIBuilder`, `JSMethodBridge`, `JSObjects`, `JSValues`, `JSArguments`, `JSErrors`, `FSAPI`, `EventsAPI` | No LiveConnect. Every `@ScriptFunction` becomes a `BaseFunction` subclass (`JSMethodBridge`, built twice per module: blocking + `/promises`) wrapped by `JSCallShim`. Results are **copied** into JS (`JSValues.toJs`: records by reflection → `NativeObject`, `Map`/`List` → objects/arrays with cycle handling, `byte[]`/`ByteBuffer` → `NativeUint8Array`, `ConsString`); objects with methods → `JSObjects.wrap`. JS → Java walks `ScriptableObject`s (`JSValues.toJava`, accessor check, typed arrays → `ByteBuffer` copy). `ScriptException` → JS `Error` with extra properties (`JSErrors`). `FSAPI` receives `Function` callbacks, `EventsAPI` `Callable`s. 405 `@ScriptFunction`s overall, but they only see `IArguments`/Java values. **[V]** | medium |
| ClassShutter / sandbox | `JSMachine`, test `JSSandboxTest` | `setClassShutter(className -> false)` + `initSafeStandardObjects`; `JSSandboxTest.ALLOWED_GLOBALS` / `BIOS_GLOBALS` pin the global object. **[V]** | low |
| Instruction limits / runaway scripts | `JSMachine.CCContextFactory`, `JSAbort`, `EventLoop` (`noteAbort`, `checkAbort`), `CoreConfig` | `setInstructionObserverThreshold(jsInstructionThreshold = 10 000)` → `observeInstructionCount` throws `JSAbort` (soft after 7 s, hard 1.5 s later, `TimeoutState`). Relies on Rhino not resetting the counter, so `catch` cannot swallow it; promise machinery swallows it, hence `EventLoop.noteAbort`. `setMaximumInterpreterStackDepth(2000)`; fork-only `setMaximumStringLength` (32 MiB), `setMaximumArrayBufferLength` (64 MiB), `setMaximumArgumentsLength` (500 000); `StackOverflowError`/`OutOfMemoryError` caught in `handleEvent`. `TimeoutState.isPaused()` is **not** honoured (no preemption between computers; issue #40). **[V]** | high (semantics) |
| Module loading | `JSRequire`, `JSMachine.REQUIRE_SETUP_JS`, `JSBabelHelpers` | `JSRequire extends ScriptableObject` (`lookup`, `resolve`, `setCache`, `deleteCache`); each module compiled with `cx.compileFunction` into a wrapper named after its path; `require`/`require.uncached`/`require.resolve`/`require.paths` in JS. Native modules registry (`internal/*` + `/promises`), lazy `babel-helpers` whose `Script` is compiled once per JVM (static) and shared by all computers. **[V]** | medium |
| Threading | `JSMachine`, `ComputerExecutor`, `ComputerThread` | A computer runs on one `ComputerThread` worker at a time; the `Context` is bound per `handleEvent`. Inside a computer everything is single-threaded (green threads are not OS threads). Static, JVM-wide state: byte-order check, `JSBabelHelpers.script`. **[V]** | medium |
| Event delivery | `JSMachine.handleEvent`, `EventLoop`, `JSEventEmitter`, `JSPromises`, `JSTimers`, `JSLoopModule`, `EventsAPI` | Node-style phases per CC event (timers → I/O → listeners → microtasks → yields → check), synthetic `cc:js-tick` self-tick. Promise jobs routed through `CCContext.enqueueMicrotask` into the loop's microtask queue. Global `Promise` replaced (unhandled-rejection tracking; Rhino's tracker is static), `Promise.prototype.then` wrapped (reaction ownership per thread), `%GeneratorPrototype%.next/throw/return` wrapped (async-code detection, so blocking calls fail early). `system.emit` is JS (`installEmit`) so blocking listeners keep interpreted frames. **[V]** | high |
| Tests | `core/src/test/.../engine/*` (21 classes, 181 tests), `Stdio*Test` + 55 TS programs, 41 gametest TS programs | Engine tests import no Rhino class: they drive JS through `JSMachineBuilder` and are a reusable black-box suite. Rhino-specific assertions: `JSRhinoFeatureTest` (feature matrix of the fork), `JSAbortTest`/`JSSafePointTest`/`JSResourceLimitTest` (abort + limit semantics), `JSPromisesTest` (the "blocks and cannot be used inside async code" errors), `JSSandboxTest` (exact globals). **[V]** | low–medium |
| Build pipeline | `src/build/compile-ts.mjs`, `src/build/babel-preset-rhino/*` (760 LOC together), `JSBabelHelpers`, `:core:generateBabelHelpers` | Babel lowers async, async generators, `for await`, classes/fields/`#private`/static blocks, block scoping in loops, spread, destructuring, `new.target`, ESM → CJS for Rhino; native `babel-helpers` and `tslib`/`async` modules; `Symbol.asyncIterator` polyfill. **[V]** | medium |

## How much depends on blocking calls

- **[V]** 67 `@ScriptFunction(mainThread = true)`, 37 script functions returning `MethodResult` directly,
  34 `pullEvent`/`TaskCompletion.await`/`yield`/`sleep` sites in Java — all of these block the caller today.
- **[V]** ROM: 190 TS files, ≈30 k lines. Synchronous style dominates: `spawnSync` 22, `async.unwrap` 22,
  `execSync` 8, `readSync` 7, `readInput` 7, `readline.question` (blocking) 6, `sleep(` 10, `parallel.waitFor*` 10;
  only 12 `async` functions / 33 `await`s and 29 `/promises` imports.
- **[V]** The engine's own docs already list the costs of continuations (issue #40, open): interpreter mode only, no
  blocking behind Java frames (#38 array callbacks, promise jobs, generators, other threads' `emit` listeners), no
  preemption via `isPaused()`.
