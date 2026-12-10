<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# CC: Rhino — Lua/Cobalt → Rhino JS Migration

Replace the Cobalt Lua runtime with a Mozilla Rhino-based JavaScript engine.
Users write JavaScript / TypeScript instead of Lua inside the mod.

**API design** (details in [JS_API_REDESIGN.md](JS_API_REDESIGN.md)):

- Standard first: ECMAScript / web-platform APIs where they exist, then Node's, then an own design
- Events → listeners (`system.on('redstone', cb)`, stream events like `process.stdin.on('keydown', …)`)
- Blocking ops → synchronous `turtle.dig()` — Rhino continuations yield the script, let other events fire, then resume transparently; `require('<module>/promises')` and `async`/`await` as the alternative
- Modules → `require()` / ES `import` for everything: ROM modules (`turtle`, `fs`, `system`, …, wrapping the native `internal/<name>` modules, #62), ROM libraries and user files alike
- The old CC `os` is split into **`system`** (computer control + in-game time + the event bus) and the Node timer globals; Node's **`process`** is the calling program, Node's **`os`** and **`events`** are Node's modules
- Globals as in Node: the engine injects `require`, the bios `process`, `console`, the timer functions and `queueMicrotask` (Phase 17 adds web-standard globals such as `fetch`)

**Key constraints:**

- Rhino interpreter mode (`optimizationLevel(-1)`) — pure Java JAR, no per-OS native builds; interpreter mode is also required for continuations
- `Context.setInstructionObserverThreshold()` safepoint — tight loops never lock up the system
- `ILuaMachine` / `MachineEnvironment` interface surface stays unchanged
- All Java API implementations (turtle, fs, peripheral, …) kept as-is

**Modern syntax on Rhino (#47):** Rhino (1.9.x with the backports of `average-web-dev/rhino`) lacks or breaks part of ES2015+ (no `class` syntax, `const` in loops
keeps its first value, no spread in calls, array destructuring ignores
iterators, no `new.target`, no `async`, …). TypeScript is therefore compiled by
`projects/core/src/build/compile-ts.mjs`: tsc only type-checks, then Babel strips the types and `babel-preset-rhino`
(`src/build/babel-preset-rhino/`) transforms exactly the features Rhino gets wrong (since #49 also `async` functions,
async generators and `for await`, to native generators) and turns ES modules into CommonJS; its runtime helpers come
from the engine's native `babel-helpers` module. ROM, test and user code use ES module syntax (`import fs from 'fs'`,
`export function main…`) and can use classes, spread, `const` in loops, rest/default parameters and destructuring
freely. `JSRhinoFeatureTest` pins the
feature matrix (what is native, what is transformed). Leaving a `for-of` early (`break`, `return`, labelled jumps,
exceptions) closes the iterator (#41): Rhino does that natively since `average-web-dev/rhino@rhino_1_9_backports`
gained the backport, so the preset no longer transforms `for-of` (its former `for-of.mjs` plugin is gone). Array
destructuring is closed by Babel's `slicedToArray` helper, `for await` by Babel's lowering (`asyncIterator` +
`return()`).

**Event loop model (how `events.on` survives a blocking `turtle.dig()`):**

```text
┌─────────────────────────────────────────────────────────┐
│  Computer thread (Rhino Context)                        │
│                                                         │
│  handleEvent("__start__")                               │
│    → eval bios.js → user code registers events.on(…)   │
│                                                         │
│  handleEvent("turtle_response")           ←── wakes up  │
│    → resumes stored continuation with dig result        │
│    → JS continues: const ok = turtle.dig()  ← returns  │
│                                                         │
│  handleEvent("redstone")                  ← fires WHILE │
│    → fires events.on("redstone", cb) callbacks dig waits│
└─────────────────────────────────────────────────────────┘
```

`turtle.dig()` captures a Rhino `ContinuationPending`, stores it, submits the
main-thread task non-blocking, then **returns OK** to the CC scheduler.
While the dig is pending, `handleEvent()` keeps dispatching other events normally.
When the `task_complete` event arrives, it resumes the stored continuation — JS
continues from the `turtle.dig()` call site with the return value.

---

## Commit convention

After completing every phase:

1. `git add` all files introduced or modified by that phase (list them explicitly — no `git add .`)
2. Propose a commit message using the format below; do **not** run `git commit` until the user explicitly approves
3. The `Co-Authored-By` trailer marks the commit as AI-generated and must always be present

```text
feat(js-engine): <one-line summary of the phase>

<2–3 sentences describing what was implemented and why>

Co-Authored-By: Claude Sonnet 4.6 <noreply@anthropic.com>
```

---

## Phase 1 — Project setup & dependency wiring

- [x] **1.1** Add Rhino to `gradle/libs.versions.toml`:
  - `[versions]` entry: `rhino = "1.9.1"`
  - `[libraries]` entry: `rhino = { module = "org.mozilla:rhino", version.ref = "rhino" }`
- [x] **1.2** Replace GraalJS `implementation` dependency in `projects/core/build.gradle.kts` with `implementation(libs.rhino)`; keep Cobalt for now
- [x] **1.3** Add `public static int jsInstructionThreshold = 10_000;` to `CoreConfig.java`
- [x] **1.4** Smoke-check: `./gradlew :core:compileJava` passes with no errors
- [x] **Commit** — stage Phase 1 files; propose commit message; wait for user approval

---

## Phase 1.5 — TypeScript build pipeline

Set up the transpile-on-build pipeline before writing any bios or ROM files.
All JS authored for the CC runtime lives under `projects/core/src/ts/` and is never
committed as raw `.js` — Gradle emits the `.js` output into the resource tree.

- [x] **1.5.1** Add `projects/core/src/ts/tsconfig.json`:
  `module: commonjs`, `target: es2017`, `strict`, `noEmitOnError` — emits CommonJS `require()` calls, matching the Rhino runtime
- [x] **1.5.2** Wire transpile into the `:core` build reusing `NpxExecToDir` task; `tsc` outputs into `build/generated/js`
- [x] **1.5.3** Feed generated dir into `processResources` under `data/computercraft/js/`
- [x] **1.5.4** Smoke-check: `./gradlew :core:processResources` succeeds (empty `src/ts/` is fine at this point)
- [x] **Commit** — stage Phase 1.5 files; propose commit message; wait for user approval

---

## Phase 2 — JSMachine skeleton

- [x] **2.1** Create `projects/core/src/main/java/dan200/computercraft/core/lua/JSMachine.java` implementing `ILuaMachine`
  - Fields: `Context cx`, `Scriptable scope`, `boolean started`, `boolean isDisposed`
  - Constructor:
    - `cx = Context.enter()`
    - `cx.setOptimizationLevel(-1)` — interpreter mode (required for continuations and safepoints)
    - `cx.setLanguageVersion(Context.VERSION_ES6)`
    - `cx.setInstructionObserverThreshold(CoreConfig.jsInstructionThreshold)`
    - `cx.setClassShutter(name -> false)` — block all Java class access from JS
    - `scope = cx.initSafeStandardObjects()` — no LiveConnect globals (Packages, java, getClass, …)
  - `handleEvent(String name, Object[] args)` → runs bios on first call (startup), returns `MachineResult.OK`
  - `printExecutionState()` → stub
  - `close()` → `isDisposed = true; Context.exit()`
- [x] **2.2** Create `projects/core/src/main/java/dan200/computercraft/core/computer/JSContext.java` implementing `ILuaContext`
  - `issueMainThreadTask()` → same as `LuaContext` (queue via `computer.queueMainThread()`, return task ID)
  - `executeMainThreadTask()`: See Phase 5 — this is where continuations are captured instead of blocking
- [x] **2.3** In `ComputerContext.Builder.build()` change the default factory from `CobaltLuaMachine::new` to `JSMachine::new`
- [x] **2.4** Create `projects/core/src/ts/bios.ts` — minimal stub (transpiles to `data/computercraft/js/bios.js` at build time):

  ```ts
  const term = require('term');
  term.write("JS bios loaded");
  ```

- [x] **2.5** In `ComputerExecutor.createLuaMachine()` change the resource path from `"lua/bios.lua"` to `"js/bios.js"` (the transpiled output), and pass `JSContext` instead of `LuaContext`
- [x] **2.6** Verify: `JSMachineTest` (3 tests) — boot returns OK, `print()` runs without error, subsequent events return OK
- [x] **Commit** — stage Phase 2 files; propose commit message; wait for user approval

---

## Phase 3 — CommonJS `require()` module resolver

- [x] **3.1** `JSRequire.java` — `BaseFunction` implementing CommonJS `require(id)`:
  - Resolution order for `id`:
    1. **Native module registry** — `nativeModules.get(id)` (Java `Map<String, Scriptable>`); return immediately if found (no caching needed, they are singletons)
    2. **Path resolution** for file-based modules:
       - Starts with `/` → absolute CC filesystem path
       - Starts with `./` or `../` → relative to the requiring file's directory
       - Otherwise → search `require.paths` (default: `["/rom/apis"]`)
       - Append `.js` if no extension
    3. **Module cache** — `require.cache[resolvedPath]`; return cached `exports` if present
    4. **Filesystem load** — read bytes from CC `FileSystem`; throw `Error("MODULE_NOT_FOUND: " + id)` if absent
  - Wrap source: `(function(module,exports,require,__filename,__dirname){` + source + `\n})`
  - Eval with `cx.evaluateString(moduleScope, wrapped, path, 1, null)`
  - Call wrapper with fresh `module = { exports: {} }` and `exports = module.exports`
  - Store `require.cache[resolvedPath] = module.exports`; return `module.exports`
- [x] **3.2** `JSMachine` creates a `JSRequire` instance, exposes it as the **sole global** (`scope.put("require", scope, jsRequire)`); sets `require.paths = ["/rom/apis"]`; sets `require.cache = {}`; Java APIs are pre-registered via `jsRequire.registerNative(name, obj)` (see Phase 6.6)
- [x] **3.3** `bios.ts` `__start__` handler does `require("/startup")` (loads `/startup.js` if present); silently ignores `MODULE_NOT_FOUND` error
- [x] **Commit** — stage Phase 3 files; propose commit message; wait for user approval

---

## Phase 4 — Tight loop safepoint (observeInstructionCount)

- [x] **4.1** Subclass `ContextFactory` as `CCContextFactory` in `JSMachine`:
  - Override `observeInstructionCount(Context cx, int instructionCount)`:
    - `isDisposed || timeout.isHardAborted()` → `throw new EvaluatorException("hard abort")` (terminates script)
    - `timeout.isSoftAborted()` → `throw new EvaluatorException(ABORT_MESSAGE)`
    - `timeout.isPaused()` → spin-wait with `LockSupport.parkNanos(1ms)` (blocks this call; Rhino will retry)
    - Normal → return (threshold resets automatically, execution continues)
  - Register via `ContextFactory.initGlobal(new CCContextFactory())`
- [x] **4.2** In `handleEvent()` / `mapException()`: catch `EvaluatorException` / `RhinoException`:
  - Message equals hard-abort sentinel → `MachineResult.TIMEOUT`
  - Message equals `ABORT_MESSAGE` → `error(ABORT_MESSAGE)`
  - Other → `error(message)` + close
- [x] **4.3** `onTimeoutChanged()` listener calls `cx.observeInstructionCount(cx, 0)` on hard abort as a wake signal — the safepoint will then throw the hard abort exception on the next instruction check
- [x] **Commit** — stage Phase 4 files; propose commit message; wait for user approval

---

## Phase 5 — EventEmitter bridge

The listener registry is implemented entirely in Java — no JS eval, no embedded string, no
resource file. This avoids bridging overhead and keeps the event infrastructure as a plain Java
object with a clear lifecycle tied to `JSMachine`.

- [x] **5.1** Create `JSEventEmitter.java`:
  - Inner record `ListenerEntry(Callable fn, boolean once)`
  - Field: `Map<String, List<ListenerEntry>> listeners = new HashMap<>()`
  - `void on(String event, Callable fn)` — appends `ListenerEntry(fn, false)`
  - `void once(String event, Callable fn)` — appends `ListenerEntry(fn, true)`
  - `void off(String event, Callable fn)` — removes entries whose `fn` matches
  - `void emit(Context cx, Scriptable scope, String event, Object[] jsArgs)` — snapshots the list, removes `once` entries, calls each `fn.call(cx, scope, scope, jsArgs)`
  - `int listenerCount(String event)` — returns list size
- [x] **5.2** Do **not** inject anything as a global. Instead, register a native `events` module (see Phase 3) that exposes the emitter. `JSMachine` holds `JSEventEmitter emitter` as a field; `require('events')` returns a `NativeObject` wrapping `emitter.on/once/off/listenerCount` as `BaseFunction` instances, plus `emit`/`queueEvent` and the CC timer/alarm methods (`startTimer`, `cancelTimer`, `setAlarm`, `cancelAlarm`). The remaining CC `os` methods (shutdown, reboot, label, clock, in-game time/day/epoch) are registered as a separate `process` module. See [JS_API_REDESIGN.md](JS_API_REDESIGN.md) for the split.
- [x] **5.3** `handleEvent(String name, Object[] args)`:
  - First call (`!started`) → `started = true` → eval bios.js resource → `emitter.emit(cx, scope, "__start__", new Object[0])`
  - Subsequent calls → convert `args` via `toJsValue()` → `emitter.emit(cx, scope, name, jsArgs)`
  - `toJsValue()` handles: null → `null`; Boolean/Number/String → wrap; byte[]/ByteBuffer → JS array; Map/Collection → `NativeObject`/`NativeArray`; recursive, cycle-safe
- [x] **5.4** `handleEvent` returns `MachineResult.OK` immediately when `name` is null
- [x] **Commit** — stage Phase 5 files; propose commit message; wait for user approval

---

## Phase 6 — Continuation-based blocking API bridge

This is the heart of the event loop. Instead of blocking the computer thread inside
`executeMainThreadTask()`, we capture a Rhino continuation and return immediately.
The CC scheduler remains free to process other events while the main-thread task runs.

- [x] **6.1** Create `JSValues.java` — bidirectional Java ↔ JS value converter
  - `toJS(Scriptable scope, Object java)` → handles null, Number, Boolean, String, byte[], Map, Collection, Object[], ILuaFunction, IDynamicLuaObject (recursive, cycle-safe)
  - `toJava(Object v)` → unwrap NativeObject/NativeArray/primitives back to Java types
- [x] **6.2** `JSArguments.java` — `IArguments` backed by `Object[]` (Rhino values); `get()` uses `JSValues.toJava()`; `drop()` via offset
- [x] **6.3** `JSMethodBridge.java` — `BaseFunction` wrapping `LuaMethod`:
  - `call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args)`:
    - Wrap args as `JSArguments`
    - If method requires `ILuaContext` (i.e. calls `executeMainThreadTask`): capture continuation via `throw cx.captureContinuation()` after queuing; see **6.4**
    - No-callback methods: call method, convert result with `JSValues.toJS()`, return directly
- [x] **6.4** Continuation flow in `JSContext.executeMainThreadTask()`:
  - Queue task via `computer.queueMainThread()` (non-blocking, stores `taskId`)
  - Capture continuation: `throw cx.captureContinuation()` — **this unwinds the Rhino call stack back to `handleEvent()`**
  - `handleEvent()` catches `ContinuationPending`:
    - Store `ContinuationPending continuation` + `int taskId` in `JSMachine` as `pendingContinuation` / `pendingTaskId`
    - Return `MachineResult.OK` — scheduler is now free to handle other events
  - When CC fires `"task_complete"` event with `[taskId, success, results...]`:
    - `handleEvent("task_complete", args)` detects `pendingTaskId` matches
    - Converts result via `JSValues.toJS()`
    - Calls `cx.resumeContinuation(pendingContinuation.getContinuation(), scope, jsResult)` — JS resumes from `turtle.dig()` call site
    - Clears `pendingContinuation` / `pendingTaskId`
  - While task is pending, all other events (`"redstone"`, `"char"`, etc.) are dispatched normally via `__emitter__.emit()` — `events.on()` callbacks fire as usual
- [x] **6.5** `JSAPIBuilder.java` — enumerates methods via `forEachMethod`, wraps each as `JSMethodBridge`, returns `NativeObject` (scriptable map)
- [x] **6.6** `JSMachine` constructor registers every CC API as a **native module** in `JSRequire` (not as a global):
  - `jsRequire.registerNative(api.getModuleName(), JSAPIBuilder.build(api))` for each API in `env.apis()`
  - Split the CC `os` API: the EventEmitter `on/once/off` + `emit`/timers/alarms become the `events` module; the rest (shutdown, reboot, label, clock, in-game time) become the `process` module
  - The only global set on `scope` is `require` itself; the bios adds `process`, `console` and the Node timer functions (`setTimeout`/`setInterval`/`setImmediate` + clear functions, `queueMicrotask`; #45). There is no global `sleep` (`system.sleep(ticks)`)
- [x] **6.7** `bios.ts` updated — loads `term` via `require`; `print` is a plain TS helper defined in `bios.ts`. Terminal coordinates are **0-based** and `getCursorPos()` returns an object:

  ```ts
  const term = require('term');
  function print(text: string): void { term.write(String(text)); const { y } = term.getCursorPos(); term.setCursorPos(0, y + 1); }
  ```

- [x] **Commit** — stage Phase 6 files; propose commit message; wait for user approval

---

## Phase 7 — Sandboxing & security

- [x] **7.1** Tighten Rhino access in `JSMachine` constructor:
  - `cx.setClassShutter(className -> false)` — blocks `Packages.*`, `java.*`, `importClass()`, etc.
  - Remove `Packages`, `java`, `javax`, `org`, `com`, `edu`, `net` from top-level scope: `ScriptableObject.deleteProperty(scope, "Packages")` etc.
  - Override `CCContextFactory.makeScope()` or post-init cleanup to strip `JavaImporter`
  - `cx.setOptimizationLevel(-1)` already set — no class generation, no reflection bypass via bytecode
- [x] **7.2** Verify `java.lang.Runtime.getRuntime().exec("ls")` throws from JS — covered by `java_runtime_exec_is_blocked()` and `java_packages_global_is_removed()` / `java_interop_globals_are_removed()` tests
- [x] **7.3** Verify API objects only expose wrapped `BaseFunction` methods, not arbitrary Java fields — guaranteed by `JSAPIBuilder` which only puts `JSMethodBridge` (BaseFunction) instances on the returned NativeObject; no raw Java references are exposed
- [x] **Commit** — stage Phase 7 files; propose commit message; wait for user approval

---

## Phase 7.5 — ROM filesystem wiring

Wire the ROM directory into the CC filesystem so Phase 11 programs are accessible at runtime.
Do **not** write any `.ts` files under `src/ts/rom/` here — all ROM content is authored in Phase 11
after `JS_ROM_FEATURES.md` defines the feature contracts.

- [x] **7.5.1** Create `projects/core/src/ts/rom/` (empty placeholder; populated in Phase 11)
- [x] **7.5.2** Update `ComputerExecutor` to mount `js/rom` at `/rom` in the CC filesystem
- [x] ~~**7.5.3** `bios.ts` runs `/startup`~~ — dropped: the bios boots `/rom/os`, boot-time programs are services (Phase 17, M3)

---

## Phase 8 — Testing

- [x] **8.1** `JSMachineTest.java` — create `JSMachine` with a dummy `MachineEnvironment`; call `handleEvent(null, null)`; expect `MachineResult.OK`
- [x] **8.2** `JSEventBridgeTest.java` — eval `var os = require('os'); os.on("foo", cb)` from JS (the emitter is exposed on the `os` module, not a separate `events` module); call `handleEvent("foo", new Object[]{"bar"})` from Java; verify the callback receives `"bar"`. Also covers `once`/`off`.
- [x] **8.3** `JSBlockingAPITest.java` — mock an `ApiMethod` that calls `executeMainThreadTask`; verify the continuation is captured on the first `handleEvent` (code after the call has not run); fire `task_complete`; verify JS resumes with the task result. Also covers a non-matching task id.
- [x] **8.4** `JSConcurrentEventTest.java` — while a continuation is pending (dig in progress), call `handleEvent("redstone", ...)` and verify the `os.on("redstone", cb)` callback fires without resuming the dig continuation; then `task_complete` resumes it.
- [x] **8.5** `JSRequireTest.java` — write a virtual `.js` file to a `MemoryMount` filesystem; `require()` it from bios.js; verify it executes and `module.exports` is returned, is cached across requires, and that a missing module throws `MODULE_NOT_FOUND`.
- [x] **8.6** `JSSafePointTest.java` — run `while(true){}` in user JS and trigger an abort from another thread; verify `MachineResult.TIMEOUT` (hard) / abort-message error (soft) is returned within a bounded time.
- [x] **8.7** Remove/adapt Cobalt-specific tests: — *done: Cobalt tests deleted; `ComputerBootstrap`/`MethodTest`/`ComputerTest` ported to JS*
  - Delete `CobaltLuaTableTest.java`, `VarargArgumentsTest.java`, `ErrorInfoLibTest.java`
  - Adapt `ComputerTestDelegate.java` to use `JSMachine` instead of `CobaltLuaMachine`
  - Delete `LuaCoverage.java` (Lua-specific)

---

## Phase 9 — Cleanup & rename

- [x] **9.1** Remove Cobalt from `gradle/libs.versions.toml`, `projects/core/build.gradle.kts`, `projects/fabric/build.gradle.kts`, `projects/forge/build.gradle.kts`
- [x] **9.2** Delete `CobaltLuaMachine.java`
- [x] **9.3** Delete `ResultInterpreterFunction.java`
- [x] **9.4** Delete `VarargArguments.java`
- [x] **9.5** Delete `TableImpl.java`
- [x] **9.6** Delete `errorinfo/ErrorInfoLib.java` and `errorinfo/DebugHelpers.java`
- [x] **9.7** Delete `projects/web/src/builder/java/cc/tweaked/web/builder/PatchCobalt.java`; remove `PatchCobalt::patch` transformer from `Builder.java`; update `TComputerThread.java` comment
- [x] **9.8** Rename `ILuaMachine` → `IMachine` and `ILuaMachine.Factory` → `IMachine.Factory` everywhere (including `KotlinLuaMachine.kt`)
- [x] **9.9** Rename `MachineEnvironment`, `MachineResult`, `MachineException`, `TimeoutState` Javadocs to drop Lua-specific language
- [x] **9.10** All new JS-engine source files already carry MPL-2.0 SPDX headers
- [x] **Commit** — stage Phase 9 files; propose commit message; wait for user approval

---

## Phase 10 — TypeScript type definitions

The build pipeline is already running from Phase 1.5. This phase adds typed module declarations
so the TypeScript compiler can check all ROM/bios sources against the actual CC API surface.
Defer until the API surface has stabilised (after Phase 9).

- [x] **10.1** Typed module declarations for all CC native modules live in `projects/core/src/ts/types/` — one `.d.ts` per module (`fs`, `path`, `process`, `events`, `http`, `term`, `redstone`, `peripheral`, `turtle`, `commands`, `pocket`), plus `globals.d.ts` (`require` overloads), `timers.d.ts` (timer globals, `timers`, `timers/promises`) and `modules.d.ts` (ambient `declare module` for `import` syntax). The `bundleTypeDeclarations` Gradle task collects all `.d.ts` into `build/generated/types/` for publishing as an npm types package. See [JS_API_REDESIGN.md](JS_API_REDESIGN.md).
- [x] **10.2** Model blocking calls as plain synchronous return types — "can-fail" actions return `Result` `{ success: boolean, reason?: string }` (not a tuple, not a Promise; the generated `<module>/promises` flavour wraps the same types in `Promise<T>`, #35)
- [x] **10.3** Keep `.d.ts` in sync as Phase 11 / Phase 9 reshape the API surface — `transpileTypeScript` (part of `assemble`) type-checks the ROM against freshly generated types, and the tsdoclet fails on undocumented `unknown`s
- [x] **10.4** Audit every `@LuaFunction` method across all API classes (`TurtleMethods`, `FsMethods`, `RedstoneMethods`, `PeripheralAPI`, `HttpMethods`, `PocketAPI`, `CommandsMethods`, etc.) and migrate:
  - **Complex return types** — any method returning `Map<String, ?>`, `Object[]` tuple, or multi-value `MethodResult` that represents a structured value should instead return a typed Java record. The `JSValues.toJs()` record branch and `LuaUtil.toRecord()` infrastructure is already in place.
  - **Complex parameters** — any method taking a `Map<?, ?>` or manually destructuring an `IArguments` table should instead declare a typed Java record parameter; `Generator.java` already generates the coercion automatically.
  - Update the corresponding `.d.ts` interfaces to reflect the record shapes (field names must match Java record component names since `JSValues` uses reflection).

---

## Phase 11 — JS ROM feature planning & implementation

### 11.A — Planning (do this before writing any ROM code)

- [x] **11.1** Read every Lua file under `lua/rom/` and write a one-line feature summary per file.
- [x] **11.2** Collect summaries into `JS_ROM_FEATURES.md` as a JS design spec (not a port guide).

### 11.A.1 — Architecture concept (Linux-inspired OS layer)

The Lua ROM glued everything together in `bios.lua`: globals, shell path, aliases, autorun, startup
discovery — all in one file. The JS ROM separates those responsibilities into three distinct layers,
mirroring the Unix firmware → kernel → shell split:

```text
┌──────────────────────────────────────────────────────────────────┐
│  bios.ts  (firmware / bootloader)                                │
│  • Terminal reset, boot banner                                   │
│  • require.paths = ["/rom/lib", "/rom/bin"]                      │
│  • Sets require.cache for native Java APIs (term, fs, …)         │
│  • Transfers control: require("/rom/os")                         │
└──────────────────────┬───────────────────────────────────────────┘
                       │
┌──────────────────────▼───────────────────────────────────────────┐
│  /rom/os/index.ts  (the OS — init / "kernel" layer)              │
│  • Detects device type (turtle / pocket / command / standard)    │
│  • Builds PATH from device type + term.isColor()                 │
│  • Sets process.env.PATH, process.env.HOME = "/"                 │
│  • Registers standard aliases (ls, cp, mv, rm, …)               │
│  • Registers tab-completion functions for all ROM programs        │
│  • Runs /rom/autorun/ files in alphabetical order                │
│  • Discovers and runs user startup scripts                        │
│    – Disk startup (if process.settings.get("shell.allow_disk_startup"))│
│    – /startup.js, /startup/, or /startup                         │
│  • Launches the default shell: require("/rom/bin/bash")           │
└──────────────────────┬───────────────────────────────────────────┘
                       │
┌──────────────────────▼───────────────────────────────────────────┐
│  /rom/bin/bash.ts  (interactive shell)                           │
│  • Readline loop: prompt → parse → resolve → execute             │
│  • PATH search + alias resolution                                │
│  • Tab completion (delegated to cc/shell/completion)             │
│  • Built-ins: cd, exit, help, alias, set                         │
│  • Ctrl+T → terminate current program                            │
│  • Returns to OS when user calls exit()                          │
└──────────────────────────────────────────────────────────────────┘
```

**Directory layout** (`src/ts/` → transpiled at `/`):

```text
src/ts/
├── bios.ts                        → /bios.js   (loaded by JSMachine on __start__)
└── rom/
    ├── os/
    │   └── index.ts               → /rom/os/index.js  (the OS init layer)
    ├── bin/                       → /rom/bin/   (executables on PATH)
    │   ├── bash.ts                → interactive shell
    │   ├── ls.ts, cp.ts, …        → file-management commands
    │   ├── edit.ts                → full-screen text editor
    │   ├── vi.ts, vim.ts          → modal editor (vi / vim, #10)
    │   └── …                      (one file per program from JS_ROM_FEATURES.md)
    ├── lib/                       → /rom/lib/   (libraries, on require.paths)
    │   ├── colors.ts
    │   ├── textutils.ts
    │   ├── keys.ts
    │   └── cc/
    │       ├── expect.ts
    │       ├── strings.ts
    │       └── …
    └── help/                      → /rom/help/  (copied as-is, not transpiled)
```

**Key `require.paths` change**: `["/rom/lib", "/rom/bin"]` instead of the Lua `/rom/apis`.
Programs in `/rom/bin` are both runnable and requireable as libraries (same as Unix commands).

**OS environment object** (`/rom/os` exports):

```ts
{
  env: Record<string, string>,   // PATH, HOME, TERM, COMPUTER_ID, COMPUTER_LABEL
  path(): string,                // current PATH string
  setPath(p: string): void,
  alias(from: string, to: string): void,
  aliases(): Record<string, string>,
  setCompletionFunction(prog: string, fn: CompletionFn): void,
  run(program: string, ...args: string[]): boolean,
  exec(program: string, ...args: string[]): never,  // replaces current process
}
```

### 11.B — Implementation (driven by `JS_ROM_FEATURES.md` + 11.A.1 architecture)

Implement in strict dependency order. Each item is a separate file commit.

#### Tier 0 — Pure utilities (no dependencies on other ROM files)

Done in #2 on top of the TTY model (#50), differently from the Lua ROM:

- [x] **11.3** Colours: no `colors` module. Colours are ANSI indices 0–15 (`CSI.color(fg, bg)`, mapped one-to-one onto
  the CC colours); `term` has `ColorIndex` (`ColorIndex.ORANGE` → 14) and `Term.setTextColor` takes indices. Palette
  (#54): OSC 4 / 104 per TTY, `Term.setPaletteColor` with a `Color` (module `color`); bundled cables: arrays of `Dye` channels (#53)
- [x] **11.4** Keys: `Key` constants (`KeyboardEvent.code` strings, exported by `tty` and `term`) for the browser-like
  `'keydown'` / `'keyup'` events of `ReadStream` (kitty keyboard protocol in raw mode); the native `key` / `key_up` /
  `char` events are internal now, Node's `'keypress'` is gone
- [x] **11.5** `cc/expect` → internal `internal/validators` + `internal/errors` (Node-style codes and messages); not
  public, programs check their own arguments
- [x] **11.6** `cc/strings`: not ported (JS has `split`, `trim`, `includes`, `padEnd`); `Term.print` wraps, a shared
  `wrap` helper comes with `window` / `textutils` if they need it
- [x] **11.7** `geometry` (ROM core module): immutable `Point` (a position) and `Vector` (a direction / offset), typed
  so points cannot be added; `Vector.NORTH` …, `Point.relative(direction, steps)`, `Vector.between(a, b)`

#### Tier 1 — Terminal + formatting (depends on `term` native)

Done the Node way (#3): no `textutils` / `cc.pretty` / `paintutils` / `window` modules.

- [x] **11.8** textutils → what JS lacks, where it belongs: `system.gameDate()` (a `Date`, #63; was `formatTime`), `Term.tabulate`,
  `Term.page`; serialisation is `JSON`, URL encoding `encodeURIComponent`, debugging output `util.inspect`
- [x] **11.9** cc.pretty → colours in `util.inspect` (`inspect.styles` / `inspect.colors`) and `console` (`colorMode`)
- [x] ~~**11.10** `window`~~ — dropped: the virtual consoles (Alt+1…9) replace multishell, the alternate screen replaces
  buffering, `monitor` runs programs on the monitor's TTY; split screen would be an issue of its own
- [x] **11.11** paintutils → the `image` ROM module over `Term` (pixels, lines, boxes, images; 0-based, clipped)
- [x] **11.12** cc.image.nft → `image.parseNft` / `loadNft` / `drawImage`

#### Tier 2 — OS layer + shell (depends on Tier 0–1)

- [x] **11.13** `src/ts/bios.ts` — hardware init only: terminal reset, boot menu (disks with `boot.js`), `require.paths`, the Node globals (`process`, `console`, timers, #34/#45), boots `/rom/os`
- [x] **11.14** `src/ts/rom/os/index.ts` — device detection, `/mnt`, `PATH` (`[/rom/bin/<device>:]/rom/os/bin:/rom/bin:/rom/games`, apart from `require.paths`), a shell on every free console; aliases, completion and boot-time programs moved to Phase 17 (M3 services, M7 shell)
- [x] ~~**11.15** `cc/shell/completion`~~ → Phase 17 M7: completion from program `usage` metadata and `complete()` exports
- [x] **11.16** `src/ts/rom/bin/bash.ts` — `readline` loop (history, prefix search, Tab completion, Ctrl+C), PATH search, `$VAR`, builtins `cd exit export unset env`, programs as jobs; pipes, redirects, aliases, more builtins and job control → Phase 17 M7

#### Tier 3 — Peripheral + network libraries (depends on Tier 0–2)

- [x] **11.17** `src/ts/rom/lib/peripheral.ts` — `wrap`, `find`, `getNames`, `isPresent`, `getType`, `call`; plus
  `list`, `get`, `on('attach' | 'detach')`, devices by id or `/dev` path (#61)
- [x] ~~**11.18** `rednet`~~ → Phase 17 M5 (`dgram`, `dns`, a `rednet` helper; not wire-compatible with CC: Tweaked)
- [x] ~~**11.19** `http` wrappers~~ → Phase 17 M2 (web-standard `fetch` and `WebSocket`)
- [x] ~~**11.20** `gps`~~ → Phase 17 M5
- [x] ~~**11.21** `disk`~~ — dropped: drives are devices (`peripheral.wrap('/dev/drive0')`), `mount` / `drive`; `eject` / `umount` in Phase 17 M6

#### Tier 4 — I/O + settings (depends on Tier 0–3)

- [x] ~~**11.22** `settings`~~ → Phase 17 M4 (`config`: a schema per module, `/etc/<name>.json`; no CC format)
- [x] ~~**11.23** `io`~~ — dropped: streams are Node's `process.stdin/stdout/stderr` (#34), files are `fs`
- [x] **11.23a** Node-style stdio (#34): `process`, `console`, `util`, `readline`, `readline/promises` in `src/ts/rom/lib` (+ `internal/tty.ts` terminal driver and job control, `internal/emitter.ts`), `.d.ts` in `src/ts/types`; ROM core modules resolved by `JSRequire`; all ROM programs and test bioses migrated from `print`/`write`
- [x] ~~**11.24** `help` library~~ → Phase 17 M7 (`man`, program metadata)

#### Tier 5 — Built-in programs (depends on Tier 0–4)

- [x] **11.25** File management: `ls`, `cp`, `mv`, `rm`, `mkdir`, `cat`, `echo`, `type`, `drive`, `mount` (#7) in `rom/os/bin`; disks mount under `/mnt` (`/mnt/disk`, `/mnt/disk2`, …; the OS creates `/mnt`), `mount <drive> <path>` moves them (`drive.setMountPath`)
- [x] **11.26** Info/control (#7): `id`, `label`, `reboot`, `shutdown`, `clear`, `time`, `about` (`system.getHost()`, CC's `_HOST`)
- [x] **11.27** `programs` — list available commands; `help` / `man` → Phase 17 M7
- [x] **11.28** `edit.ts` — full-screen text editor (MVP): load/create, cursor + scroll, insert/Enter/Backspace/Delete, paste, term_resize, Ctrl menu (Save/Exit). Established the **interactive-program model**: `main()` blocks on a `system.yield()` spin while its own `events.on('char'/'key'/'paste')` callbacks edit; `bash` suspends its own input listeners while a program runs. Follow-ups:
  - [x] ~~**11.28a** syntax highlighting~~ → `vi` follow-up (#10); `edit` stays simple
  - [x] ~~**11.28b** completion~~ → `vi` follow-up (#10)
  - [x] ~~**11.28c** selection, Run/Print~~ — selection is in `vi` (11.28f); `edit` stays simple
  - [x] ~~**11.28d** mouse~~ — in `vi` (11.28f)
  - [x] **11.28e** `edit` uses `Key` and `ColorIndex` (#2)
  - [x] **11.28f** `vi.ts` / `vim.ts` (#10): a modal editor like vim (Normal / Insert / Replace / Visual modes, motions,
    operators, text objects, registers, `.`, search, ex commands with ranges, `:set`, mouse), event driven; see
    JS_ROM_FEATURES.md `vi`. Selection (11.28c) and the mouse (11.28d) exist there, `edit` stays simple.
- [x] **11.29** `js` (`/rom/os/bin/js.ts`, #3) — JS REPL: expressions as `Function()` (may block), statements through
  an indirect eval (declarations stay); results via coloured `util.inspect`, `_`; history, tab completion, `... `
  continuation, `.help` / `.break` / `.exit`
- [x] **11.30** `monitor` (#7): `monitor <name> <program>` runs the program on the monitor's TTY (touches are mouse input, size changes stdout `'resize'`; no keyboard), `monitor scale <name> <0.5-5>`
- [x] ~~**11.31** `wget`, `pastebin`~~ → Phase 17 M5 (`wget`, `curl`; `pastebin` dropped)
- [x] ~~**11.32** `chat`, `repeat`~~ → Phase 17 M5 (`repeat` becomes the service `rednet-repeat`)
- [x] **11.33** Peripheral utilities: `peripherals` (list attached), `redstone` (#7: `probe`, `set <side> <0-15|on|off>`, `set <side> <dye> <on|off>`, `pulse` with timers)
- [x] ~~**11.34** turtle programs~~ → Phase 17 M6
- [x] ~~**11.35** pocket programs~~ → Phase 17 M6 (`equip` / `unequip` shared with turtles) and M10 (`falling`)
- [x] ~~**11.36** command-computer programs~~ → Phase 17 M6
- [x] ~~**11.37** Multishell + bg/fg~~ — replaced by the virtual consoles (Alt+1…9, `chvt`); background jobs are #59
- [x] ~~**11.38** fun programs~~ → Phase 17 M9 (`speaker`, `dj`) and M10 (`hello`, `paint`, `worm`, `falling`); `adventure` and `redirection` dropped

#### Tier 6 — Help content + validation

- [x] ~~**11.39** copy the Lua help files~~ → Phase 17 M7 (new man pages, nothing copied)
- [x] ~~**11.40** help index~~ → Phase 17 M7
- [x] ~~**11.41** boot validation~~ → acceptance criteria of every Phase 17 milestone
- [x] ~~**11.42** MOTD~~ → Phase 17 M7


---

## Phase 12 — Node.js-style event loop

Decouple `pendingContinuations` from the raw CC event dispatch cycle.
Currently every continuation is driven by `handleEvent()`, meaning continuations
only advance when a CC event happens to arrive. The goal is a dedicated per-tick
event loop that processes all ready work in priority order — exactly like the
Node.js event loop — so that timers fire on schedule, microtasks flush before the
next I/O phase, and no continuation starves another.

### Architecture

```text
 ┌─────────────────────────────────────────────────────────┐
 │  Per-tick event loop (runs once per CC server tick)     │
 │                                                         │
 │  Phase 1 — Timers                                       │
 │    Resume continuations whose os.sleep / startTimer     │
 │    deadline has expired (stored in a priority queue      │
 │    keyed by expiry tick).                               │
 │                                                         │
 │  Phase 2 — I/O                                          │
 │    Resume continuations whose CC event filter matched   │
 │    (turtle.forward, modem messages, task_complete…).    │
 │    Replaces the current resumePending() scan.           │
 │                                                         │
 │  Phase 3 — Microtasks / nextTick                        │
 │    Drain a nextTick queue (Promise resolution,          │
 │    queueMicrotask). Runs after each of the above        │
 │    phases, before the next phase starts.                │
 │                                                         │
 │  Phase 4 — Idle / check                                 │
 │    Run setImmediate-style deferred callbacks.           │
 │    Last phase; feeds back into Phase 1 next tick.       │
 └─────────────────────────────────────────────────────────┘
```

### Storage model

Each continuation is bucketed by its phase rather than kept in a single flat list:

| Bucket | Key | Contents |
| --- | --- | --- |
| `timerQueue` | expiry tick (long) | `PriorityQueue<TimerContinuation>` |
| `ioPending` | event filter string | `Map<String, List<ContinuationPending>>` |
| `microtaskQueue` | — | `ArrayDeque<Runnable>` (JS callbacks) |
| `checkQueue` | — | `ArrayDeque<ContinuationPending>` |

### Tasks

- [x] **12.1** Introduce `EventLoop` class in `engine/` with the four-phase structure above; keep `JSMachine` as the owner
- [x] **12.2** Replace the `pendingContinuations` flat list with bucketed storage (`timerMap`, `ioMap`, `microtaskQueue`, `checkMap`)
- [x] **12.3** Move timer logic out of `OSAPI.doSleep()` / `waitForTimer()` into `EventLoop.SleepState` + `timerMap`; `os.sleep(n)` is now a `BaseFunction` in `JSMachine` that captures a continuation with `SleepState(timerId)` and enqueues directly into `timerMap`; `OSAPI.startTimerForSleep(ticks)` is the scheduling helper
- [x] **12.4** Move `resumePending()` logic into `EventLoop.drainIO(cx, scope, eventName, fullArgs)`; called from `handleEvent()` as Phase 2
- [x] **12.5** Add `EventLoop.drainMicrotasks()` — called after Phase 1 and Phase 2; drains recursively so microtasks queued by microtasks also run before the next I/O phase
- [x] **12.6** Expose `queueMicrotask(fn)` as a JS global backed by the microtask queue
- [x] **12.7** Expose `setImmediate(fn)` / `clearImmediate(handle)` as JS globals backed by `checkMap`
- [x] **12.8** Verify: `os.sleep(0.05)` resumes exactly 1 tick later; multiple concurrent sleeps each fire at the right tick; `queueMicrotask` runs before the next I/O phase — *done: `JSEventLoopTimingTest` (#13)*
- [x] **12.9** Update `JS_MIGRATION.md` cross-cutting reference table with event loop model


---

## Cross-cutting reference

| Concern | Approach |
| --- | --- |
| Tight loop | `cx.setInstructionObserverThreshold(N)` + `CCContextFactory.observeInstructionCount()` |
| Hard abort | `throw new EvaluatorException("hard abort")` from safepoint |
| Soft abort | `throw new EvaluatorException(ABORT_MESSAGE)` from safepoint |
| Pause/preemption | Spin-wait inside `observeInstructionCount()` until `isPaused()` clears |
| Main-thread tasks | Rhino continuation captured in JS; CC queues non-blocking task; `task_complete` event resumes continuation |
| Blocking during pending | Other `events.on()` events dispatch normally while continuation is stored |
| Rhino mode | `optimizationLevel(-1)` interpreter — pure Java, no class generation, continuations work |
| Security | `cx.setClassShutter(name -> false)`, strip `Packages`/`java` globals |
| Globals | `require` only — all APIs (`process`, `events`, `turtle`, `term`, `fs`, …) must be loaded with `require()` |
| Event model | `var events = require('events'); events.on(event, cb)` — synchronous callbacks in `handleEvent()` |
| Sync ops | `turtle.dig()` returns value directly (`{ success, reason? }`); blocking is the default |
| Async ops (#35) | `require('turtle/promises').dig()` returns a `Promise`; promise jobs run in Phase 3; `async.run` / `async.unwrap` bridge the styles; TS `async` compiles to generators + the native `babel-helpers` (see `JS_API_REDESIGN.md`, "Async model") |
| Modules | `require(id)`: checks native registry first, then CC filesystem; `require.paths = ["/rom/lib", "/rom/bin"]` |
| Native modules | Java APIs registered by name in `JSRequire.nativeModules`; CC `os` split into `process` + `events` modules; engine internals (emitter, scheduler) exposed via `require('events')` through `EventsAPI` |
| Continuation routing | `MethodResult.Bucket` enum encodes the event-loop phase: `TIMER` → Phase 1 timer map; `IO` → Phase 2 I/O map; `YIELD` → Phase 4 yield queue; `null` → return immediately (no continuation captured) |
| Event loop — Phase 1 Timers | `EventLoop.drainTimers()` — resumes `os.sleep()` continuations keyed by CC timer ID; O(1) lookup via `timerMap`. `EventLoop.drainJsTimers()` — runs due `setTimeout`/`setInterval` callbacks (`JSTimers`) in due-time order |
| Event loop — Phase 2 I/O | `EventLoop.drainIO()` — resumes continuations matched by event-filter string (or null wildcard); callback chain re-bucketed if not yet complete |
| Event loop — Phase 3 Microtasks | `EventLoop.drainMicrotasks()` — drains `queueMicrotask()` callbacks after every other phase; new microtasks enqueued during draining also run this cycle |
| Event loop — Phase 4 Yields | `EventLoop.drainYields()` — resumes `os.yield()` continuations with `undefined`; snapshot-clear so re-yields land in the next tick |
| Event loop — Phase 5 Check | `EventLoop.drainCheck()` — runs `setImmediate()` callbacks registered before the current cycle; cleared callbacks carry over to next tick |
| `os.sleep(n)` | `OSAPI.doSleep` calls `apiEnvironment.startTimer(n)`, returns `MethodResult.timer(id)` → captured continuation stored in `timerMap[id]`; resumed by Phase 1 when CC fires `timer` event |
| `os.yield()` | `OSAPI.doYield` queues a `cc:yield` event, returns `MethodResult.yield()` → continuation stored in `pendingYields`; resumed by Phase 4 on the same tick |
| `queueMicrotask(fn)` | `EventsAPI.queueMicrotask` → `EventLoop.scheduleMicrotask(fn)`; runs in Phase 3 after the current phase completes |
| `setImmediate(fn)` / `clearImmediate(id)` | `EventsAPI.setImmediate/clearImmediate` → `EventLoop.scheduleImmediate/cancelImmediate`; runs in Phase 5 (check phase) |

---

## Phase 13 — Unified event bus

Before this phase there was only one way for an event to reach `events.on` listeners:

```text
Queued — any thread, CC-originated events (Java APIs, peripherals, timers)
  computer.queueEvent(new SomeEvent(…))            (an @Event record)
    → CC computer event queue (cross-tick, cross-thread safe)
      → later: JSMachine.handleEvent(name, args)
        → wakes blocked calls waiting for it (EventLoop Phase 2), then
        → EventLoop.emit(…): each listener entered from the event loop (may block)
```

Java code already running inside the machine (a script method) had no way to deliver an event synchronously, and
JS had no `events.emit` at all.

### Result

`JSEventEmitter` is the single dispatch point, with two delivery modes:

```text
Queued (unchanged) — computer.queueEvent(record), from any thread
  → next handleEvent → drainIO + EventLoop.emit (listeners may block)

Synchronous — from inside the machine's JS execution, before the call returns
  Java:  JSEventEmitter.current().fireNow(record)          ← @Event record
    → EventLoop.dispatchNow(…): each listener called from Java (cannot block)
  JS:    require('events').emit('custom', ...args)         ← boolean "had listeners"
    → JS emit (JSEventEmitter.installEmit) loops over EventLoop.emitPlan(event):
        own / ancestor-thread listener → called from JS, may block (blocks the caller of emit)
        unrelated-thread listener      → ForeignListener: run as its owner from Java (cannot block)
```

- **`JSEventEmitter.fireNow(Record)`** (and `fireNow(Context, Scriptable, Record)`) — record-based like
  `queueEvent(Record)`; arguments are converted with `JSValues.toJs`. `JSEventEmitter.current()` finds the emitter of
  the machine executing on this thread (Context thread-local, like `JSScheduler`) and throws `IllegalStateException`
  anywhere else, so cross-thread callers cannot use it by mistake. It only reaches `events.on` listeners: blocked
  calls waiting for the event (`MethodResult.pullEvent`, `TaskCompletion`) are **not** woken — those need
  `queueEvent`.
- **`events.emit(event, ...args)`** — Node `EventEmitter.emit` semantics: synchronous, listeners in registration
  order (`once` listeners removed first), the arguments passed unchanged (same objects), returns whether there were
  listeners. `events/promises.emit` is the generated promise flavour: it emits synchronously too and returns an
  already-settled `Promise<boolean>` (a listener error or a reserved name rejects it).
- **Native event names are reserved.** `events.emit` throws an `Error` with `code: 'ERR_RESERVED_EVENT'` for every
  name registered through `Events.register` — all `@Event` records (`CoreEvents`, `KeyEvent`, `CharEvent`,
  `RedstoneEvent` from `JSEventEmitter`'s static initializer; `PeripheralEvents` from `ModRegistry.register`) plus the
  engine-internal `__start__` and `cc:js-tick`. Otherwise any program could fake input (`key`, `char`, `paste`, mouse
  events) that the shell or another program acts on, fake `terminate`, or emit `timer` / `task_complete` /
  `modem_message` / `http_success` with forged arguments that other programs' listeners trust. Every other name is
  allowed; addon mods register their own `@Event` records the same way. (Emitting a native name could not wake a
  blocked call anyway, since `emit` does not go through the I/O phase — it would only mislead listeners.)
- **`emit` is JS, so listeners can block.** Rhino can only capture a continuation across interpreted frames. The
  blocking module's `emit` is therefore a small JS function (`JSEventEmitter.EMIT_JS`, installed on the `events`
  module object by `installEmit`; no new global, the sandbox allow-list is unchanged). It asks the native, never
  blocking `plan(event)` (`EventLoop.emitPlan`) for the listeners — reserved-name check, `once` listeners removed,
  registration order kept — and calls them itself with `fn.apply` (which stays in the interpreter). Listeners are
  split by ownership:
  - **Own / ancestor listeners** (owned by the calling thread or one of its ancestors — always the case for root
    listeners) are called directly, as part of the caller's strand. They may block (`turtle.dig()`, `sleep`, …),
    which blocks the caller: `emit` returns once all listeners have finished, as Node's `emit` does for synchronous
    listeners. This is safe for ancestor-owned listeners because it is the caller's own lineage: the ancestor is
    waiting for the caller (or runs it in the background), and killing the ancestor kills the caller too. The
    difference to normal dispatch: work the listener starts (`events.on`, `parallel.spawn`, …) belongs to the caller
    rather than to the ancestor — inherited by the ancestor when the caller returns, discarded if the caller is
    stopped. Ctrl+T reaches a listener blocked in a foreground caller like any blocking call of the caller; the
    `Terminated` error propagates out of `emit`.
  - **Unrelated-thread listeners** are wrapped in a `ForeignListener`, which runs them as their owner from Java
    (`EventLoop.callAs`), exactly like `fireNow`: they cannot block (clear error), and an error fails their owner.
  - If `emit` itself is called where no continuation can be captured — inside `Array.prototype.forEach` & co. (see
    #38), generators or promise jobs — a blocking own listener gets the usual clear error.
- **`fireNow` and `events/promises.emit`** call every listener from Java (`EventLoop.dispatchNow`), so none can
  block: the blocking error says "… cannot be used inside async code or callbacks run by native code (such as
  Array.prototype.forEach, or a listener of another thread called by events.emit) — use require('x/promises')
  instead". The way out is `setImmediate` or a `/promises` module. `events/promises.emit` deliberately stays simple:
  synchronous, settled promise; it does not wait for (blocking or async) listeners.
- **Thread ownership** — every listener of another thread runs as that thread (`EventLoop.callAs`), so work it starts
  belongs to it; listeners of stopped threads are skipped.
- **Errors** — an error in a listener owned by the calling thread or one of its ancestors is thrown from `emit` /
  `fireNow`, skipping the remaining listeners, as in Node; failing the owner would kill the caller anyway, so the
  caller gets the chance to catch it. An error in a listener of an unrelated thread fails that thread exactly as in
  normal dispatch, and the remaining listeners still run.
- **Types** — `EventMap` (generated, native events) plus an empty, augmentable `CustomEventMap` (emitted by the
  doclet next to it). `emit` is typed `emit<E extends keyof CustomEventMap>(event: E, ...args: CustomEventMap[E])`
  plus `emit<E extends string>(event: E extends keyof EventMap | keyof CustomEventMap ? never : E, ...args: any[])`,
  so emitting a native name is a compile error, declared custom events are checked, and other names are free-form.
  `on` / `once` / `off` get a `CustomEventMap` overload as well.

### `queueEvent` audit (13.4)

Every call site runs on a thread other than the target machine's JS execution (or is a generic pass-through whose
caller is unknown), so **all stay queued** — none was migrated to `fireNow`. The queue is also what wakes blocked
calls waiting for an event (Phase 1/2), which `fireNow` does not do.

| Call site | Event(s) | Runs on | Verdict |
|---|---|---|---|
| `Environment` timer tick | `timer` | computer tick (server thread) | cross-thread: must stay (also wakes `sleep`, Phase 1) |
| `SystemAPI` alarm tick | `alarm` | server tick | cross-thread: must stay |
| `Computer` redstone tick | `redstone` | server tick | cross-thread: must stay |
| `PeripheralAPI.onPeripheralChanged` | `peripheral`, `peripheral_detach` | server tick (peripheral change) | cross-thread: must stay |
| `PeripheralAPI` `attachDevice` / `detachDevice` (wired modems) | `peripheral`, `peripheral_detach` | server thread (wired network) | cross-thread: must stay |
| `JSContext` main-thread task | `task_complete` | server thread (main-thread task) | cross-thread: must stay (wakes the `TaskCallback`, Phase 2) |
| `TurtleBrain` command completion | `task_complete` | turtle update tick (server thread) | cross-thread: must stay (wakes `TaskCompletion.await`) |
| `HttpRequest`, `CheckUrl`, `Websocket`, `WebsocketHandler` | `http_*`, `websocket_*` | Netty I/O threads | cross-thread: must stay |
| `EventComputerInput` | none any more: keys, chars, pastes and the mouse only go to the `Screen`'s TTY | server network thread | – |
| `ComputerActionServerMessage` | `terminate` | server network thread | cross-thread: must stay |
| `ServerInputState` | `file_transfer` | server network thread | cross-thread: must stay |
| standalone `InputState` | `file_transfer`, `terminate` | emulator UI thread | cross-thread: must stay (now queues `CoreEvents` records instead of raw names) |
| `ModemPeripheral` receive | `modem_message` | the *sending* computer's thread / server thread | cross-thread (another machine): must stay |
| `MonitorBlockEntity` | `monitor_resize`, `monitor_touch` | server tick / player interaction | cross-thread: must stay |
| `DiskDriveBlockEntity` | `disk`, `disk_eject` | server thread | cross-thread: must stay |
| `SpeakerPeripheral` | `speaker_audio_empty` | server tick | cross-thread: must stay |
| `RedstoneRelayPeripheral` | `redstone` | server tick | cross-thread: must stay |
| `TurtleBlockEntity` | `turtle_inventory` | server thread (inventory change) | cross-thread: must stay |
| `CommandComputerCraft` (`/computercraft queue`) | `computer_command` | server thread (command) | cross-thread: must stay |
| `ComputerExecutor` self-tick | `cc:js-tick` | any thread (executor wake-up) | must stay: it *is* the mechanism that schedules the next tick |
| `ComputerAccess`, `PeripheralAPI.PeripheralWrapper`, `AttachedComputerSet` | any (addon `IComputerAccess.queueEvent`) | unknown (usually server thread) | must stay: generic API; Java code inside a script method can use `JSEventEmitter.current().fireNow(record)` |
| `TestAPI` / `ManagedComputers` (testMod), `KotlinMachine` / `ScriptTaskRunner` (test fixtures), `ComputerTrackingPeripheral` (example) | test / example events | test harness / server thread | must stay (test-only / example) |
| `EventLoop.checkRejections` | `unhandled_rejection` | inside the machine | already dispatched directly (`EventLoop.emit`), never queued |
| `JSMachine.handleEvent` (boot) | `__start__` | inside the machine | already dispatched directly, never queued |

`projects/web` (TeaVM emulator, disabled, #17) has its own copies of the HTTP and speaker sites; same verdict.

- [x] **13.1** Remove the redundant `apiEnvironment.queueEvent("cc:yield", …)` from `OSAPI.doYield()` — the `MethodResult.YIELD` bucket already handles the yield without needing a CC event — *done: `SystemAPI.doYield` only returns `MethodResult.yield()`*
- [x] **13.2** `JSEventEmitter.fireNow(Record)` / `fireNow(Context, Scriptable, Record)` + `JSEventEmitter.current()` — synchronous, record-based delivery for Java callers inside the JS execution context (`EventLoop.dispatchNow`)
- [x] **13.3** `events.emit(event, ...args)` (and `events/promises.emit`) in `EventsAPI`: Node semantics, implemented in JS so own/ancestor listeners may block, native names rejected (`Events.register` / `Events.isNative`, `ERR_RESERVED_EVENT`), typed through `CustomEventMap`
- [x] **13.4** Audit all `queueEvent()` call sites — see the table above; all stay queued
- [x] **13.5** `JSEventEmitTest`: synchronous delivery within the call (`fireNow` from a script method, `emit`) vs. queued delivery on the next `handleEvent`, return value, reserved names, argument identity, listener ownership and stopped threads, error propagation, blocking own and ancestor listeners (I/O wait, timer, Ctrl+T), unrelated-thread listeners and emit inside forEach cannot block, registration order across threads, the promise flavour, nested emit from native callbacks; `EventsTest` covers the registry

---

## Phase 14 — Unify turtle commands with the task-completion continuation

Turtle functions (`turtle.forward()`, `dig()`, `place()`, …) resume through a **bespoke
event** instead of the normal continuation buckets. They re-implement, in parallel, the
exact pattern the standard main-thread-task path already provides:

```text
Standard blocking call (everything except turtles):
  IContext.executeMainThreadTask(task)
    → TaskCallback: MethodResult.pullEvent("task_complete", cb)   ← IO bucket, keyed by taskId
    → scheduler runs task, queueEvent("task_complete", [taskId, ok, result])
    → EventLoop Phase 2 (drainIO) resumes the continuation with `result`

Turtle call (the odd one out):
  TurtleBrain.executeCommand(command)
    → CommandCallback: MethodResult.pullEvent("turtle_response", cb)  ← IO bucket, but custom event
    → command is queued on the turtle's own commandQueue
    → turtle's update tick runs it, queueEvent("turtle_response", [callbackID, ok, …results])
    → CommandCallback.resume re-matches callbackID, returns the (ok, …) tuple
```

`CommandCallback` ([TurtleBrain.java](projects/common/src/main/java/dan200/computercraft/shared/turtle/core/TurtleBrain.java))
is a near-duplicate of `TaskCallback`
([core-api](projects/core-api/src/main/java/dan200/computercraft/api/scripting/TaskCallback.java)):
both park an IO-bucket `pullEvent` keyed by an id. The only real difference is that a turtle
command does not complete on the main-thread scheduler — it completes on the **turtle's own
update tick** (after any movement animation). So it cannot literally call
`issueMainThreadTask` (which runs the task and fires `task_complete` immediately), and it grew
its own event + id scheme instead.

### Goal

Fold turtle completion into the standard `task_complete` continuation: one IO-bucket path, one
id space (`computer.getUniqueTaskId()`), no `turtle_response` event and no `CommandCallback`.
The turtle keeps its `commandQueue` (per-tick serialisation + animation gating are inherent);
only the *completion signalling* changes.

```text
Unified turtle call:
  TurtleBrain.executeCommand(command)
    → taskId = computer.getUniqueTaskId()
    → commandQueue.add({ taskId, command })
    → return MethodResult.pullEvent("task_complete", resume-by-taskId)   ← same bucket as tasks
    → turtle update tick: result = command.execute(this)
        → queueEvent("task_complete", [taskId, true, shapedValue])
    → EventLoop Phase 2 resumes the continuation with `shapedValue`
```

### Implementation approach

- **`TurtleBrain.executeCommand`** — allocate `computer.getUniqueTaskId()`, enqueue `{taskId,
  command}` on `commandQueue`, return a `task_complete` pull keyed by `taskId` (reuse a small
  shared helper rather than a turtle-specific callback class — see below).
- **`TurtleBrain.dispatchCommand`** — replace `queueEvent("turtle_response", [callbackID, …])`
  with `queueEvent("task_complete", [taskId, true, shapedValue])`.
- **Result shaping** — the single resumed value is built per command/method (`Result` for
  can-fail actions, `boolean` for predicates like `detect`/`compare`, the data table for
  `inspect`/`getItemDetail`). This is the same shaping decision tracked for the `Result`
  migration; it lands here at the completion site.
- **Delete** `CommandCallback`, the `turtle_response` event, and the `[callbackID, success,
  …results]` packing/re-matching.
- **Shared helper** — optionally add `MethodResult awaitTaskCompletion(long taskId)` next to
  `TaskCallback` (it is `TaskCallback` minus `issueMainThreadTask`, for an externally-completed
  id), so the turtle and any future tick-driven API reuse one resume/match implementation.

### Important nuance — completion vs. action success

Standard `task_complete` semantics **throw** on `[taskId, false, message]` (a real Java/script
error). A turtle *action failure* ("Cannot break this block") is a **value**, not an error.
So the turtle always emits `[taskId, true, shapedValue]` — "the tick ran the command" — and the
action's success/failure lives inside `shapedValue` (the `Result`). Only a genuine exception
thrown from `command.execute` should emit `[taskId, false, message]` and surface as a thrown
error. This split must be explicit in `dispatchCommand`.

Behaviour is otherwise unchanged: the continuation stays parked across animation ticks, and the
computer keeps processing other events meanwhile — exactly as today, just on the unified path.

- [x] **14.1** Add `TaskCompletion.await(long taskId)` helper alongside `TaskCallback` (park a `task_complete` IO pull for an externally-completed id; resume with the carried value, rethrow only on `[id, false, message]`)
- [x] **14.2** `TurtleBrain.executeCommand` — allocate `ServerComputer.getUniqueTaskId()` (delegates to `Computer`, now public), enqueue `{taskId, command}`, return `TaskCompletion.await(taskId)`
- [x] **14.3** `TurtleBrain.dispatchCommand` — emit `task_complete` `[taskId, true, value]`; emit `[taskId, false, message]` only for a thrown `command.execute` exception (also fixes the previously-hung continuation on such a throw)
- [x] **14.4** Move result shaping (Result / boolean / data) to the completion site — *done in `0497a0e22` (queued turtle commands return `Result`)*
- [x] **14.5** Delete `CommandCallback`, the `turtle_response` event, the `commandsIssued` counter, and its `callbackID` plumbing (`TurtleCommandQueueEntry.callbackID:int` → `taskId:long`); refresh the `ITurtleAccess.executeCommand` javadoc
- [x] **14.6** Verify at runtime: `turtle.forward()` halts and resumes via the standard continuation; multi-tick movement still lets other events dispatch — *covered by the `Turtle_Test` gametests (`Move_task_complete`, `Move_dispatches_events`, `Command_error`, `Terminate_command`, `Energy_*`)*

---

## Phase 15 — ROM energy convenience helpers

`turtle.transferEnergy`/`absorbEnergy` are deliberately one-shot, single-tick primitives (return what
moved this tick, bounded by the source/sink's per-tick rate). The common "drain it fully / fill to N"
case needs a multi-tick loop; rather than baking blocking semantics into the Java primitive, ship it as
a thin TS helper in the turtle ROM library, built on the primitive + `sleep`:

```ts
// loops until `amount` moved or no further progress is possible (source dry / full / rate 0)
function absorbUntil(side: string, amount: number): number { /* loop absorbEnergy + sleep, stop on 0 */ }
function transferUntil(side: string, amount: number): number { /* loop transferEnergy + sleep, stop on 0 */ }
```

- [x] **15.1** Add `absorbUntil`/`transferUntil` (and maybe `chargeToFull`/`drainEmpty`) helpers to a turtle ROM library (Phase 17 M6)
- [x] **15.2** Stop on `=== 0` (no progress) so they never hang when the neighbour can't supply/accept

---

## Phase 16 — TTYs, Term and virtual consoles (#50)

Replaces the native `term` (the computer's screen *and* its drawing API) and the hand-written terminal driver in
`rom/lib/internal/tty.ts` with a Unix-like model: a TTY is a pair of native pipes plus a line discipline; whatever
shows it (a console of the screen, a monitor) renders its ANSI output with a Java terminal emulator; `Term` is a ROM
class that draws by writing ANSI. Branch `feature/tty-term`.

- [x] **16.1** Native pipes and TTY: `Pipe` (buffer, EOF, per-reader waiters, flowing push), `LineDiscipline`
  (cooked: echo, Backspace, Ctrl+U, Ctrl+D, Ctrl+C → `terminate(tty)`; raw), `Tty`; `internal/pty` + `TtyHandle` /
  `PipeHandle` (blocking `read` via `pipe_readable`, `pipe_data` while flowing)
- [x] **16.2** `TerminalEmulator` (VT/ANSI: pending wrap, scrolling, SGR → CC colours + `38/48;6;i`, cursor/erase,
  blit DCS `ESC P cc-blit;fg;bg;text ESC \`, mouse modes) and `InputEncoder` (keys, chars, mouse → VT sequences)
- [x] **16.3** `Screen`: virtual consoles (1 / `advanced_consoles`), Alt+1…9, input via `EventComputerInput`,
  module `screen`, `console_show`
- [x] **16.4** Monitors have a TTY (`monitor.getTty()`, touch → mouse reports), `tty_resize`
- [x] **16.5** ROM `tty` (Node `ReadStream` / `WriteStream`, `TTY`, `CSI`, `decodeInput` + `InputType` /
  `MouseAction` / `MouseButton`) and `term` (`Term`: `write` clips, `print` wraps, colours, cursor, blit,
  `readKey` / `readInput` / `readChar` / `readLine`, `Key`)
- [x] **16.6** Jobs: a program's thread carries its job as context (`internal/loop.setContext`), so `process` (Node
  API, strict) is always the calling program's; `child_process` and `os.run`; bash on `spawnSync`; `process.exit()`
  ends a program at once (`exitContext`); the OS runs a shell on every free shown console, `chvt`, `exit` on
  console 2+ shows console 1
- [x] **16.7** Removed: native `term` / `TermAPI` / `TermMethods`, monitor drawing and palette methods, hold-Ctrl+T
- [x] **16.8** Tests: `TtyTest`, `TerminalEmulatorTest`, `InputEncoderTest`, `ScreenTest`, `PtyAPITest`,
  `ScreenAPITest`, `stdio/tty.ts`, `stdio/child_process.ts`, `StdioShellTest` (consoles, Ctrl+C, `exit`), gametest
  `Tty_renders_output`
- [x] **16.9** Tier 0 (#2) on top of the TTY model: kitty keyboard protocol, `'keydown'` / `'keyup'` + `Key`, named
  colours (`ColorIndex`), `geometry`, internal validators; named constant groups instead of magic strings/numbers
  (#52: `CSI` in `internal/csi`, `GlfwKeys`)
- [ ] **16.10** Follow-ups: docs on VitePress (#51); syntax highlighting
  and completion in `vi` (#10, 11.28a/b); faster drawing through ANSI (#57)
- [x] **16.11** Palette (#54): OSC 4 / OSC 104 in `TerminalEmulator` (per console, `ESC c` resets), read back through
  `TtyHandle.getPaletteColor`; ROM `color` module (`Color`), `CSI.setPaletteColor` / `resetPalette`, Term colours by
  index, `Term.setPaletteColor` / `getPaletteColor` / `resetPalette`
- [x] **16.12** Turtle facing (#55): `turtle.place*({ text?, look? })` places as if looking along any vector (the fake
  player's yaw / pitch), `turtle.getFacing()` returns the world direction as `{x, y, z}`
- [x] **16.13** Bundled cables (#53): channel states as objects keyed by dye, for reading and writing
  (`redstone.setBundledOutput(side, { [Dye.RED]: true })` changes only the named channels;
  `getBundledInput(side)[Dye.RED]`; `setAllBundledOutput(side, on)`; `testBundledInput` is gone); `Dye` (Minecraft dye
  ids 0–15) in `color`
- [x] **16.14** Paste and mouse through the TTY: Ctrl+Shift+V / Shift+Insert / middle button paste (Ctrl+V is a key),
  bracketed paste on request (mode 2004, readline asks), mouse reports only after `CSI.mouse`; stdin `'paste'` /
  `'mouse'`; the native `paste` / `mouse_*` events are internal
- [x] **16.15** `vi` (#10): a modal editor like vim on the TTY (raw mode, kitty keys, bracketed paste, mouse), event
  driven; `edit` stays the simple editor
- [x] **16.16** Ending event-driven programs (#58): `edit` is event driven too; the alternate screen (`?1049`,
  `CSI.alternateScreen`) in the `TerminalEmulator`; a job's end leaves it (before an error is reported), so `vi` /
  `edit` just call `process.exit()`; Node's `process.on('exit')` (the only event of `process`; listeners run in the
  program's context after it ended and may change the exit code)
- [x] **16.17** Process table (#60): `system` is a ROM module around the native `internal/system`, with
  `processes()` / `process(pid)`, `on('processStart' | 'processEnd')` and `Signal`; `process.ppid`,
  `process.kill(pid, signal)` (SIGTERM / SIGINT / SIGKILL, exit code 128 + number), `child.kill(signal)`; `ps` and
  `kill` in `/rom/os/bin`; a killed program's own children end with it (process table, TTY released), and the first
  console always gets a new shell when its shell ends
- [x] **16.18** Devices (#61): every device has an id like computers and disks (`DeviceIds`, the same on a side and
  through a cable); one registry in `PeripheralAPI` (`IComputerAccess.attachDevice`, used by wired modems; the
  `*Remote` methods are gone); `peripheral` is a ROM module around `internal/peripheral` (`list`, `get`, `wrap`,
  `find`, `on('attach' | 'detach')`); the OS names devices in `/dev` (`DevMount`, character devices, lowest free number
  per type); a BEL in a program's output (`tty_bell`) plays on the first speaker

---

## Phase 17 — ROM completion

Decided with the user on 2026-12-05. Specs: [JS_API_REDESIGN.md](JS_API_REDESIGN.md) → "Planned: ROM completion"
(APIs) and [JS_ROM_FEATURES.md](JS_ROM_FEATURES.md) → "Programs / Planned". GitHub: milestone "ROM completion", one
issue per milestone.

**Principles**

1. **Standard first:** an ECMAScript or web-platform API if one exists (`fetch`, `TextEncoder`,
   `Uint8Array.fromBase64`, `URL`, `AbortController`, `WebSocket`, `Audio`), otherwise Node's API, only otherwise an
   own design. Public module names mean what they mean in Node (`events`, `os`, `http`, …).
2. **Every native (Java) module is internal** (`internal/<name>`) and gets a ROM wrapper that converts arguments and
   results (like `peripheral`, `system`, `timers`); programs never talk to Java directly (#62).
3. **Breaking changes are fine**, no Lua formats: `config`, networking and audio are new designs.
4. **CC: Rhino runs next to CC: Tweaked** in the same game (players pick JS or Lua per computer): own mod id
   `cc_rhino`, Java root `dev.averagewebdev.ccrhino`, nothing shared on disk, on the network or in registries (M11).
   No migration of CC: Tweaked worlds. The compatibility layer (#33, after this phase) lets Java addons written for
   CC: Tweaked's API work with CC: Rhino; only it uses the old `dan200.computercraft.api` names.
5. **Linux-like:** services instead of startup scripts, config in `/etc`, logs in `/var/log`, `man`, `--help`.
6. Dropped: `pastebin`, `apis`, `multishell`, startup scripts (#1), `io`, `disk`, `adventure`, `redirection`.

**Workflow:** one branch per milestone (`feature/m<n>-<topic>`) off the integration branch `phase17`; commits
without asking, pushed for CI; a finished milestone (tests green) is merged into `phase17` with `--no-ff` by the
agent, and the user merges `phase17` into `master` after review. Open design questions go to the user with 1–3
proposals while independent work continues.

**Parallel work.** Milestones run in their own sessions / git worktrees where their dependencies allow it; the
orchestrating session merges finished branches into `phase17` and starts the next wave:

| Wave | Milestones | Needs |
|---|---|---|
| 1 | M1 (17.1 module layout; 17.2 binary data, 17.3 codecs, 17.4 HTTP ids in parallel worktrees, merged into `feature/m1-foundations`) | — |
| 2 | M2 web globals · M3 process model + services · M4 config · M6 devices · M10 games | M1 |
| 3 | M5 networking (M3 services, M4 config) · M7 shell + help (M3) · M9 audio (M2) | wave 2 |
| 4 | M8 Linux basics (M7 pipes, metadata) | M7 |
| 5 | M11 own namespace (everything else merged) | all |

Programs written before M7 get their `usage` metadata in M7. Before a milestone is merged into `phase17` it gets a
code review (correctness, the definition of done below) and its findings are fixed.

**Gradle in parallel sessions:** only one Gradle build may run at a time on the machine (memory). Every session runs
Gradle through the shared lock and stops its daemon inside it:
`flock /tmp/cc-rhino-gradle.lock sh -c './gradlew <tasks>; ./gradlew --stop'`. Long builds (`runGametest`, full
`test`) run in the background; while waiting, work on TS / docs continues.

**Definition of done (every item)**

- TypeScript (strict ROM tsconfig), ES modules, named exports, MPL-2.0 SPDX header.
- Types in `src/ts/types/`; new ROM core modules in `JSRequire.ROM_CORE_MODULES` and `StdioLibraryTest.exports`; new
  globals in `JSSandboxTest`.
- Tests: libraries in `src/test/ts/stdio/`; programs through `TerminalHarness` (output, exit code, `--help`, errors);
  world interaction (turtle, pocket, speaker, modem, drive) as gametests.
- Programs: `export function main` + `usage` metadata (`--help`, parsing, completion, man page) once M7 provides it
  (earlier programs are retrofitted in M7); exit codes 0 / 1 / 2; errors on stderr as `prog: message`.
- `./gradlew :core:test` green after each item, `runGametest` at the end of each milestone (one Gradle build at a
  time, `./gradlew --stop` afterwards); specs and this checklist updated.

### M0 — Docs

- [x] **17.0** `JS_MIGRATION.md`, `JS_API_REDESIGN.md`, `JS_ROM_FEATURES.md` in line with the code and these
  decisions; open Phase 11 items moved here

### M1 — Foundations (found in the architecture review)

Things the later milestones would otherwise have to work around.

- [x] **17.1** Module layout (#62): every native module becomes `internal/<name>` with a ROM wrapper; Node names are
  freed: `events` = Node's `EventEmitter` module (`internal/emitter`), the CC event bus moves to `system`
  (`system.on('redstone', …)`, `system.emit`), `os` = Node's `os` (`hostname`, `uptime`, `platform`, `EOL`, …) with
  `os.run` moving to `child_process` (`child_process.run`), `http` becomes internal (programs use `fetch`, M2).
  Generated `.d.ts` follow the internal names; ROM wrappers carry the public types. Also: `path` (Node, POSIX) is
  implemented; `turtle` / `pocket` / `commands` only resolve with their hardware (`JSRequire.HARDWARE_MODULES`);
  native error messages name the public module
- [x] **17.2** Binary data across the Java boundary: `byte[]` / `ByteBuffer` ↔ `Uint8Array` (today they become
  Latin-1 strings), for handles, websockets, modem payloads, `fs` without an encoding; speaker audio as `Int8Array`.
- [x] **17.3** Native codecs for hot paths (the interpreter is too slow for per-byte loops): `internal/codec` with
  UTF-8, Latin-1, base64, hex and DFPWM encode / decode; the standard APIs (M2, M9) wrap it. (`CodecAPI`, pure codecs in
  `core/codec/`, types `types/codec.d.ts`; DFPWM bit-compatible with the speaker.)
- [x] **17.4** HTTP requests with an identity: a native request handle (id, `abort()`), events carrying the id —
  today `http_success` / `http_failure` only carry the URL, so two requests to one URL cannot be told apart.

Accept: no behaviour visible to programs is lost (StdioLibraryTest, StdioShellTest, gametests green); `ls`/`cat`
etc. use the wrappers only; a grep for native module names outside `rom/lib` finds nothing; byte round trips and
codecs tested against known vectors; two concurrent `fetch`-level requests to the same URL resolve independently.

### M2 — Web-standard globals

- [x] **17.5** `TextEncoder` / `TextDecoder`, `atob` / `btoa`, `Uint8Array` base64 / hex (ES2026) — `rom/lib/internal/encoding.ts`
  over `internal/codec`; the ES2026 methods are installed lazily on `Uint8Array`
- [x] **17.6** `URL` / `URLSearchParams` — `rom/lib/internal/url.ts`, the URL Standard's basic URL parser (hosts: IDNA is
  NFKC + lower-case + Punycode, not the full UTS #46 tables)
- [x] **17.7** `Event` / `EventTarget` / `DOMException`, `AbortController` / `AbortSignal` (`timeout`, `any`);
  `signal` in `timers/promises` — `rom/lib/internal/dom.ts`
- [x] **17.8** `structuredClone` — `rom/lib/internal/structured_clone.ts`
- [x] **17.9** `fetch`, `Request`, `Response`, `Headers` — `rom/lib/internal/fetch.ts` over `internal/http` (no streams,
  `Blob` or `FormData`; `redirected` is always false)
- [x] **17.10** `WebSocket` (WHATWG) — `rom/lib/internal/websocket.ts` (plus `MessageEvent`, `CloseEvent`; binary messages
  are `ArrayBuffer`s, `close()` sends no closing handshake)

Globals are installed lazily (a getter that loads the module on first use), so boot time does not grow.
Accept: spec-style unit tests per API (encoding round trips, URL parsing incl. relative / IPv6 / search params,
abort before and during a request, `fetch` and `WebSocket` against a local test server); `http` disabled →
`fetch` rejects with `TypeError`; no Node `Buffer`.

### M3 — Process model and services

- [x] **17.11** Job stdio as streams instead of one TTY: a job has stdin / stdout / stderr, each a TTY, a pipe or a
  file stream, plus an optional controlling TTY; `process.stdout.isTTY` is false for pipes and files;
  `child_process` `stdio: 'pipe'` uses native pipes instead of a virtual TTY. Prerequisite of pipes (M7), service
  logs and output capture. (`internal/stream`: `PipeReadStream` / `PipeWriteStream` / `FileWriteStream`, the
  `tty` streams extend them; native `internal/pty.createPipe()`; `stdio` also as an array `[in, out, err]` of
  `'pipe' | 'inherit' | 'ignore' | stream`, `detached`, `env` (per-job environment), `spawnSync` `input`; the
  `columns` / `rows` options are gone. Pipes have a capacity (config `pipe_capacity`, 64 KiB): `write()` returns
  false above it and `'drain'` follows, a blocking writer waits; `exec*` / `spawnSync` take Node's `maxBuffer`.
  `process.stdin.destroy()` only drops the program's own listeners of the terminal. A program spawned onto a TTY
  another session controls joins that session as a background group.)
- [x] **17.12** Signals, one mechanism: delivered to a process (job) with Node's default actions (terminate, stop,
  continue, ignore) and catchable with `process.on('SIGTERM' | 'SIGHUP' | 'SIGINT' | 'SIGTSTP' | 'SIGCONT')`;
  process groups and a foreground group per TTY (the line discipline sends Ctrl+C → `SIGINT`, Ctrl+Z → `SIGTSTP`
  to it), replacing the "foreground = chain of `parallel.waitFor*`" rule; `process.kill` and `terminate` use it.
  (Signals `SIGHUP`, `SIGINT`, `SIGQUIT`, `SIGKILL`, `SIGUSR1/2`, `SIGTERM`, `SIGCONT`, `SIGSTOP`, `SIGTSTP` in
  `system.Signal`; `process.kill(-pgid)`; Ctrl+Z is the new `tty_suspend` event; TTY input only reaches the
  foreground group's listeners. The engine's own `terminate` handling stays for machines without the OS (gametest
  bios) and is switched off by the OS init (`internal/tty.handleSignals()`). A program SIGINT ended is not reported
  by the shell, as on Linux; bash got a minimal `fg` and "Stopped" (full job control: M7); closing the shell
  (`exit`, Ctrl+D) sends its stopped jobs SIGHUP and SIGCONT. A stopped foreground job's alternate screen, mouse
  reports and bracketed paste are switched off for the shell and back on with `fg`; a program that stops itself
  stops at once.)
- [x] **17.13** Engine: stopping and continuing a thread tree (a `STOPPED` state: parked work stays parked, nothing
  of it runs until `SIGCONT`), needed for Ctrl+Z. (`JSThread.stopped`, `EventLoop.suspend` / `resumeThread`: work of
  a stopped tree is held at the one place it would run (`EventLoop.run`, promise reactions, listeners), an interval
  timer's missed ticks collapse into one, event deliveries are capped per thread (`HELD_EVENT_LIMIT`, the oldest are
  dropped); another program started from a stopped one is not stopped with it; `internal/loop.stopContext` /
  `continueContext` / `isStopped` / `post` / `postRoot`.)
- [x] **17.14** Init starts units (`/rom/services`, `/etc/services`, JSON) in dependency order; services are jobs with
  stdout / stderr appended to `/var/log/<name>.log`; restart policy with back-off and limit (`internal/services`: a
  manager thread, a child of the root thread; units also have `type: 'simple' | 'notify'`, `startTimeout`, `stopTimeout`; an `/etc` unit overrides
  a ROM unit field by field; logs carry `== <time> …` lifecycle lines and rotate at 32 KiB to `<name>.log.1`. No
  system units are shipped yet: the build only copies `.ts` from the ROM sources.)
- [x] **17.15** `service` module (`register`, `unregister`, `list`, `status`, `start`, `stop`, `on('start' | 'stop' |
  'reload')`, `ready()`) (also `restart`, `reload`, `enable`, `disable`, `logs`, `current`, `off`; `service/promises`)
- [x] **17.16** `systemctl` (`enable <program>` creates the unit) (`/rom/os/bin/systemctl`; `ps` shows PGID, STAT,
  `?` for no TTY and the service; `kill` takes every signal and `-- -<pgid>`)

Accept: an enabled service runs before the first shell; start / stop / restart / status / enable / disable / list /
logs work; on-failure restarts with back-off and gives up; stop ends the process tree after `SIGTERM` handlers ran;
a failing unit never blocks the boot; `ps` shows services; `SIGTERM` / `SIGHUP` handlers run; a program writing to
a pipe sees `isTTY === false`.

### M4 — Configuration

- [x] **17.17** `config` module (`define(name, schema)`, `get`, `set`, `unset`, `on('change')`, `/etc/<name>.json`)
- [x] **17.18** `config` program

Accept: typed, validated values with defaults; persisted; change event across programs; ROM config keys defined in
their modules (JS_ROM_FEATURES.md → "Config keys").

### M5 — Networking

- [x] **17.19** `dgram` over modems (computer id = address, ports independent of modem channels), `dns`
  (`/etc/hostname`, `/etc/hosts`, network lookup), `hostname`, `ping`
- [x] **17.20** `rednet` helper (`send`, `broadcast`, `receive`, `on('message')`, `host`, `lookup`)
- [x] **17.21** `gps` library, program and service `gps-host`
- [x] **17.22** `wget`, `curl`
- [x] **17.23** `chat`; service `rednet-repeat`

Accept: gametests with several computers: messages, broadcast, hostname lookup, timeout, relaying across range;
`gps locate` with four hosts returns the right position; `wget` saves a file from the local test server.

### M6 — Devices

- [x] **17.24** `equip` / `unequip` for turtles and pocket computers
- [x] **17.25** Turtle programs: `go`, `turn`, `refuel`, `tunnel`, `excavate`, `craft`, `dance`; energy helpers
  (15.1, 15.2)
- [x] **17.26** `eject`, `umount`; command computers: `commands`, `exec`; device directories on `PATH`

Accept: gametests per turtle program (tunnel, excavate n×n and return, refuel, stop on bedrock / full inventory /
low fuel with a clear message); pocket equip / unequip; on the wrong device `prog: requires a turtle`.

### M7 — Shell and help

- [x] **17.27** Argument parsing and program metadata (#79, JS_API_REDESIGN.md → "Program metadata and argument
  parsing"): `util.parseArgs` (Node), `util.defineCommand` → `Command.parse(argv)` → typed `Args` (`has`, `get`,
  positionals, nested subcommands, validation, completion handlers, generated `--help`); the exported `command` is
  the metadata for `--help`, completion and the man page (bash loads it through a side-effect-free require and
  caches it; ROM programs through a manifest generated at build time); retrofit every ROM program. Programs that only
  run top-level code get no metadata.
  Done: `internal/util/command.ts`, `internal/util/parse_args.ts`, `internal/completion.ts`; the manifest
  `/rom/commands.json` is written by `compile-ts.mjs` (`ccRhino.commandManifest`: definitions evaluated statically,
  entries with functions marked `dynamic`); `internal/shell/metadata.ts` reads it or loads `exports.command`. Every
  ROM program exports `command`; `internal/program` lost `wantsHelp` / `usageError`. `min` / `max` for numbers.
- [x] **17.27a** `util` aligned with Node's `util` (`types`, `callbackify`, `deprecate`, `debuglog`, `parseEnv`,
  `aborted`, `TextEncoder` / `TextDecoder`, `MIMEType`, `getSystemErrorName`); ROM helpers with a Node equivalent
  move there. Also `process.emitWarning`.
- [x] **17.28** bash: POSIX quoting, globbing, `;` `&&` `||`, pipes and redirects (`|`, `>`, `>>`, `<`, `2>`, `2>&1`)
  — `rom/lib/internal/shell/` (`syntax.ts` lexer/parser with aliases, `expand.ts` variables / field splitting /
  globs, `shell.ts` lists, pipelines over native pipes in one process group, redirects, SIGPIPE when a reader
  ends; `&>`, `2>>`, `$?` `$!` `$$` `$#` `$@`, `NAME=value cmd`). `bash -c` / scripts / `bash.run` use the same
  `Shell`.
- [x] **17.29** bash builtins `alias` / `unalias` (`bash.aliases`), `pwd`, `history`, `source`, `type`, `help`
  (`internal/shell/builtins.ts`, each with `defineCommand` metadata; also `cd -`, `export`, `unset`, `env`, `kill`
  with `%job`, `true`, `false`). The `type` program is gone: the builtin replaces it (bash semantics).
- [x] **17.30** Job control (#59): `&`, Ctrl+Z, `jobs`, `fg`, `bg`, `wait` (job table in `Shell`, `%n` `%+` `%-`
  `%prefix`; background jobs keep the terminal modes of the shell, `internal/tty` `continueForeground` /
  `continueBackground` / `waitForeground(group)`; a non-simple background command runs in a `bash -c` subshell)
- [x] **17.31** `man`, `help`, man pages for every program and module (`rom/os/bin/man.ts`: section 1 = the program's
  `command` help + `/rom/man/<name>.md`, section 3 = `/rom/man/lib/<module>.md`, `-s`, `-k`; paged by
  `internal/pager.ts` on a TTY, plain text in a pipe; assets copied by `ccRhino.assets`)
- [x] **17.32** `motd`, `import` (`/etc/motd` or a tip from `/rom/motd.txt`, `motd.enabled`; `import [-f]` waits for
  one `file_transfer`). Done early for the acceptance tests: `grep` and `sleep` (M8), `cat -n` / stdin, `ls -a -l -1`.

Accept: Tab completes options and arguments of every ROM program; `ls | grep x > f` works; `sleep 10 &` + `jobs` +
`fg`; Ctrl+Z stops and `bg` continues; `man ls` pages.

### M8 — Linux basics

- [x] **17.33** `touch`, `less` / `more`, `head`, `tail` (`-f`), `wc`, `grep`, `sort`, `uniq`, `tee`
  (`rom/os/bin/`; shared input helpers in `internal/program`; `less` uses the `man` pager, which gained a search and
  takes its keys from the controlling TTY when stdin is a pipe; `more` is `internal/pager`'s `more()`)
- [x] **17.34** `df`, `du`, `find`, `which`, `sleep`, `date`, `env` (`env` is a program, no longer a bash builtin;
  the shell reads variables through `process.env`)

Accept: TerminalHarness tests per program, reading stdin when no file is given, combined in pipes.

### M9 — Audio

- [x] **17.35** `audio/dfpwm` (streaming `Encoder` / `Decoder` over the native codec)
- [x] **17.36** `Audio` (HTML media element API) and `audio` (`playNote`, `playSound`); several speakers in sync
- [x] **17.37** `speaker`, `dj`

Accept: codec round-trip tests; gametest plays a DFPWM file and stops; streaming never blocks the caller.

### M10 — Games

- [x] **17.38** `/rom/games`: `hello`, `paint`, `worm`, `falling` (own implementations; on `PATH`)

Accept: they adapt to the terminal size, work with keyboard (and mouse where it makes sense), end cleanly.

### M11 — Own namespace, next to CC: Tweaked

- [x] **17.39** Mod id `cc_rhino`; Java packages `dan200.computercraft.*` → `dev.averagewebdev.ccrhino.*` (API:
  `dev.averagewebdev.ccrhino.api`); Maven group, artifact names, mixin / access-transformer configs
  (`ComputerCraft*` classes → `CCRhino*`; `cc_rhino*.mixins.json`, `cc_rhino.accesswidener`; the build tooling keeps
  its `cc.tweaked.gradle` packages, which are not in the jar)
- [x] **17.40** Nothing shared with CC: Tweaked: registry ids and resources (`cc_rhino:`), config files, the
  computer storage in the world save, network channels / payload ids, key mappings, creative tab, commands
  (`/computercraft` → `/ccrhino`), tags, data packs, the Modrinth project id and version scheme
  (also the turtle's fake player: own UUID, name `[CC-Rhino]`; `updateJSONURL` and the SquidDev Maven are gone;
  release notes come from `CHANGELOG.md`). `runGametestWithCCTweaked` (Forge, Fabric) runs every gametest with
  CC: Tweaked 1.119.0 in the `mods` folder, plus `Coexistence_Test` (both computers with id 0 in one world, files
  kept apart) and fails on log warnings about duplicates or conflicts; the tasks set `cctest.with-cc-tweaked` and fail
  when CC: Tweaked is not loaded. Known gap: coexistence is only tested on a dedicated server, not on a client (the
  client gametest tasks cannot be configured since Rhino became a Git source dependency). Shared base recipes: with both mods installed, a recipe may give either mod's item, so every such item has
  a pair of conversion recipes (`cc_rhino:conversion`, one item alone in the grid, CC: Tweaked ↔ CC: Rhino; generated
  by `ConversionRecipeProvider` with NeoForge and Fabric load conditions on `computercraft`). Only items without state
  convert (name and colour are kept; a computer/disk id, upgrades, fuel refuse); `Coexistence_Test` checks both
  directions, `Recipe_Test` that they only load with CC: Tweaked. JS computers using CC: Tweaked's devices: #33
- [x] **17.41** The legacy Lua ROM (`data/computercraft/lua`) leaves the jar (it stays in Git history). Before the
  removal, tag the last commit that still has it as `lua-rom-last` (ROM, `test-rom`, easy to restore later, e.g. as a
  reference for #33). Also gone: `test-rom`, the Lua benchmark, `checkChangelog`, the Lua inputs of the docs tooling
  (the `doc/` website stays for #17)

Decided for M11 (2026-12-07):
- **Lua leftovers in names go** while every file is touched anyway: `ServerContext.luaMachine` → `machineFactory`,
  `MachineEnvironment.luaMethods` → `apiMethods`, `JSContext` (the main-thread context) → `MainThreadContext`, and
  Lua wording in the javadoc (`MethodResult`, `ScriptFunction`, …).
- **Treasure disks are removed** (item, media, loot entries, `loot_test`): they mount `computercraft:lua/treasure`,
  which this repository does not have, so they are empty today. JS treasure disks may come back later as their own
  issue.
- **No world migration:** the new ids (`cc_rhino:computer`, …) drop computers and turtles from existing CC: Rhino
  worlds; only development worlds exist so far. Noted in the changelog; an id remapping on load can follow once there
  are player worlds.
- **Names** (chosen with the user): mod id `cc_rhino`, display name "CC: Rhino"; Java root package
  `dev.averagewebdev.ccrhino` (API `dev.averagewebdev.ccrhino.api`); Maven group `dev.averagewebdev.ccrhino`, jars
  `cc-rhino-<mc>-<project>`; main classes `ComputerCraft` → `CCRhino`, `ComputerCraftAPI` → `CCRhinoAPI`; command
  `/ccrhino`; config files `cc_rhino-server.toml` / `cc_rhino-client.toml`; world save folder `cc_rhino/`; own
  version scheme starting at `0.1.0` (jar `cc-rhino-1.21.1-0.1.0.jar`). The Modrinth project id (`gu7yAYhd` is
  CC: Tweaked's) is removed and publishing stays off until CC: Rhino has its own project.
- Multiple runtimes per computer are out of scope (a feasibility study exists; nothing is prepared for it in M11).

Accept: both mods in one Forge and one Fabric instance (dev run with CC: Tweaked as a runtime dependency): both kinds
of computer work in one world, their files and ids are separate, no log warnings about duplicate registrations;
all tests and gametests green.

---

## Phase 18 — One context per process on GraalJS (design b, #83, #40)

Planned 2026-12-08 at the user's request, after the GraalJS evaluation (#83; branch `experiment/graaljs-eval`:
`benchmarks/graaljs/ASSESSMENT.md`, `REPORT.md`, `MODLOADER.md`; mod prototype `experiment/graaljs-mod`). The user
leans towards GraalJS for native modern JS (real `async` / `await`, classes, ES modules) and a maintained engine. Not
started; the gates in 18.0 decide go / no-go.

**Target model.** Every process (a program run, a service, the shell) is its own GraalJS `Context` from one shared
`Engine` (code sharing), with its own globals, running a Node-style loop on its own **virtual thread**:
- The loop takes a task (event, timer, I/O completion, signal), runs it, and microtasks drain automatically.
- A blocking host call (`sleep`, turtle, peripherals on the main thread, `readSync`, `spawnSync`, …) parks that virtual
  thread instead of capturing a continuation. Sync APIs keep working, also inside callbacks and `async` functions.
- A Java "kernel" per computer owns the process table, groups, sessions, foreground TTY, signals and event routing.
- Kill = `context.close(true)`, which is immediate, also while blocked in a host call.
- Runaway code = `interrupt()` of only that process. Stop and continue hold the process's queue.
- There are no green threads (`parallel`), no continuations and no `async.unwrap`.
- Objects are not shared between processes: events, pipes and IPC are copied.

**Measured (#83, Ryzen 9 5900X, 200 computers):**

| | Rhino interpreter (today) | Rhino compiled | GraalJS, stock JDK | GraalJS + JIT, matching GraalVM |
|---|---|---|---|---|
| Tick | 48 ms | 17–20 ms | 27 ms | 1.2 ms |
| ROM workloads (vs. today) | 1.00 | 0.33–0.41 | 0.3–0.8 (`json` 1.6) | 0.01–0.05 |
| Heap per process context with prelude | 970 KiB | 415 KiB | 117 KiB | 117 KiB |
| Cold start | 0.60 s | 0.74 s (AOT) | 1.38 s | 1.55 s |

On top of that come +68 MiB of jars and JIT costs: compiler threads and a 44 MiB code cache.

**Fallback.** 18.1–18.3 and 18.5 are engine-independent. If a gate in 18.0 fails, the same plan runs on Rhino in
compiled mode (#40, ROM compiled ahead of time; see "Planned — engine" below).

Effort (assessment, [assumed]): ≈ 60–105 days.

### 18.0 — Gates (decide go / no-go)
Results (2026-12-08): `benchmarks/graaljs/GATES.md` on `experiment/graaljs-eval` (39bb0b0fb). The isolating loader
prototype is on `experiment/graaljs-mod` (f6c024598). All four gates are **go**; what is left moves into the later steps.

- [x] **Sandbox test**: go, with conditions.
  - The escape suite reached no host class, object or file.
  - There is no per-context heap limit. A best-effort heap guard (JFR allocation samples + an Old Gen threshold)
    kills the biggest allocator (#19). **Decided by the user:** the guard is enough for now, documented as best
    effort; it can be tightened later if problems show up.
  - The conditions for 18.2 are listed in GATES.md: wrapped host functions, `Throwable` mapping, nesting limit,
    `SandboxPolicy.CONSTRAINED`, the limit options, watchdog, heap guard.
- [x] **NeoForge on GraalVM**: go. An isolating class loader for GraalJS gives one NeoForge jar for both JDKs, with
  the JIT on GraalVM (verified on a production server).
  - Open: NeoForge ≥ 21.1.185 on Java 25 without the ASM swap.
- [x] **Packaging decision**: GraalJS is bundled; the isolating loader is used on NeoForge and the class path on Fabric.
  - The startup diagnostic is done.
  - The JIT rule (Truffle's bytecode): `MIN_COMPILER_VERSION ≤ GraalVM compiler ≤ bundled polyglot` (major.minor).
  - **Version policy, decided by the user:** ship the newest GraalJS (now 25.6.x) and rebuild when GraalVM moves
    ahead. The JIT then works on GraalVM 25.1 … the bundled version; everywhere else GraalJS runs in the interpreter.
  - Open: confirm the JIT on Oracle GraalVM 25.6.5.1, and test against a real second GraalJS mod (graalmc, Integrated
    Scripting). Both need downloads.
- [x] **Per-process cost**: go in the harness. A new context with a prelude costs 2–3 ms per start (today 0.7 ms) and
  about 175 KiB per process (a quarter of today's).
  - Thresholds for the real mod: median start ≤ 5 ms, p95 ≤ 10 ms, ≤ 300 KiB per live process at 200 computers.
    They are re-checked in 18.6.

### 18.1 — Kernel and machine interface

**Design (2026-12-08).** 18.1 is engine-neutral: the kernel and the runtime interface are built and tested on today's
Rhino engine, where every process still lives in the computer's single context as a job (a thread tree). The kernel
becomes the owner of the process model; the Rhino machine is its first runtime.

Layers:

```
ComputerExecutor ──▶ Kernel (core.kernel, one per computer, engine-neutral)
                       ├─ process table: KernelProcess by pid, sessions, process groups, TTY control
                       ├─ signals: Signal (numbers, names, messages, default actions), kill / killGroup, Ctrl+C / Ctrl+Z
                       ├─ CpuPermit (the computer's ComputerThread slot) and Watchdog (soft / hard per process)
                       └─ IMachine (the engine's host of this computer) ──▶ ProcessRuntime (one per process)
```

- `IMachine` keeps its role towards the executor's event loop (`handleEvent`, `close`), but it is now *the engine's
  host* for one computer: it boots the bios as the root process (pid 0) and delivers events, and hands the kernel one
  `ProcessRuntime` per process. The executor talks to the `Kernel` (`handleEvent`, `close`, `printExecutionState`),
  which wraps the machine. The machine gets the kernel through `MachineEnvironment.kernel()`.
  - Rhino (now): `JSMachine` is the host, with one context for every process. A process's runtime is a `RhinoProcess`:
    the job's thread tree in that context, found by the pid its thread carries (`JSThread.pid`, set by
    `internal/kernel.attach(pid)`, inherited like the thread context).
  - GraalJS (18.2): the host owns the shared `Engine`; each process's runtime is a context on its own virtual thread.
- The engine is chosen by the system property `cc-rhino.engine` (`MachineEngines.selected()`; `rhino`, the default,
  is the only value until 18.2 adds `graaljs`; an unknown value is logged as an error and Rhino is used).
  `ServerContext.machineFactory` and `ComputerContext.Builder` default to it; the gametests' `ManagedComputers` keeps
  its own factory.

`ProcessRuntime` (per process; every method is called by the kernel, inside the engine — on Rhino while the
computer's context is entered):

| Method | Meaning | Rhino (18.1) | GraalJS (18.2) |
|---|---|---|---|
| `terminate(signal)` → `boolean` | Default action of a terminating signal: end the process at once, exit code 128 + n. `false`: nothing runs yet (the kernel keeps the signal pending until `attach`). | `EventLoop.failContext` on the job's thread, with an `Error(signal.message)` carrying `__ccSignal`; when the caller is that process, the error is also thrown to unwind it. | Post an end task; `interrupt` if busy. |
| `stop()` / `resume()` | `SIGSTOP` / `SIGTSTP` / `SIGCONT` | `EventLoop.suspend` / `resumeThread` (a self-stopping program holds in the ROM, as today) | The loop holds its queue. |
| `signal(signal)` | Run the process's own listeners (`process.on('SIGTERM')`) | `EventLoop.post` of the ROM's signal dispatcher into the job's thread | A loop task. |
| `interrupt()` | Watchdog soft: abort the running JS of this process only | Ends the job with `Error("Too long without yielding")`; not scheduled on Rhino, where the computer-wide `TimeoutState` + safepoint stay the watchdog | `Context.interrupt` |
| `close()` | Watchdog hard: end at once, no listeners | `terminate(SIGKILL)`; not scheduled on Rhino (a hard abort closes the machine, as today) | `Context.close(true)` |

What moves from TypeScript (`internal/tty`) into Java (`core.kernel`):
- The process table: `KernelProcess` (pid, ppid, pgid, sid, argv, cwd, tty, state `running` / `stopped`, service,
  startTime, plus `background` and the signals the process catches); pid allocation; the rules of `createJob`
  (session, own group, join a group, joining the session that already controls a TTY); TTY control (session and
  foreground process group per TTY, how many processes use a TTY → `inUse`, released when the last one ends).
- Signals: `Signal` (numbers, Node's names, the messages a shell prints, catchable or not, the default action:
  terminate / stop / continue), `kill` / `killGroup` (the caller last), the pending signal of a process that has not
  attached yet, and the Ctrl+C / Ctrl+Z routing: once the OS called `handleSignals()`, the kernel turns `terminate`
  (the TTY id; 0 = the visible console) and `tty_suspend` into `SIGINT` / `SIGTSTP` for the TTY's foreground group.
  The machine calls `Kernel.routeInput(event, args)` before it dispatches an event.

What stays in TypeScript until 18.5 (each process's own JS state, which in 18.2 lives inside its own context
anyway): the `Job` object with the streams, `process.on('exit' | signal)` listeners, TTY modes, waiters; `start` /
`supervise` / `emitExit` / `waitForeground`; the `process_start` / `process_end` / `tty_released` events (emitted by
the ROM from the kernel's answers). `Job`'s table fields (`pgid`, `sid`, `ppid`, `cwd`, `argv`, `service`, `stopped`,
`background`) read and write the kernel.

The native module **`internal/kernel`** (ROM library code only, #78; types hand-written in
`src/ts/types/kernel.d.ts`; non-blocking; the calling process is the caller's pid, never an argument):

| Function | |
|---|---|
| `spawn({ argv, cwd, session?: { tty }, group?, pgid?, background? })` → `ProcessInfo` | A child of the calling process (see `createJob`), created but not started (not listed, cannot be signalled). A start that fails discards it with `exit(pid)` (the ROM's `discardJob`), which also gives up the TTY its new session took. |
| `start(pid)` | It starts: in the table from now on, a user of its TTY. |
| `self()` → pid | The calling process (0 = the root: bios, OS). |
| `attach(pid)` | Bind the calling thread to the process (Rhino: `JSThread.pid`); throws the signal it was killed with before it ran. |
| `exiting(pid)` | Its code has ended: bind the calling thread to run its `'exit'` listeners. It is no longer stopped, a pending signal is dropped; from now on only signals it does not catch that end a process reach it (they end the listeners) and none is kept pending. |
| `exit(pid)` → tty id or −1 | The process has ended: out of the table; the TTY id when that released it. |
| `info(pid)` / `list()` | `ProcessInfo` snapshots (pid order); `undefined` for an unknown pid. |
| `pids()` / `pgid(pid)` / `isStopped(pid)` / `isBackground(pid)` | Cheap reads for the ROM's hot paths. |
| `setCwd` / `setArgv` / `setService` / `setBackground` (pid, value) | Table updates. |
| `catchSignal(pid, signal, flag)` | Whether the process listens to `signal` (decides the default action). |
| `kill(pid, signal)` / `killGroup(pgid, signal)` → boolean | Send a signal (number or name). |
| `foreground(tty)` / `setForeground(tty, pgid)` / `inUse(tty)` / `acceptsInput(tty, pid)` | TTY control (tcgetpgrp / tcsetpgrp; only the foreground group reads the TTY). |
| `handleSignals()` | Ctrl+C / Ctrl+Z become signals (the OS's init). |
| `onSignal(fn(pid, name, number))`, `onStateChange(fn(pid))`, `setCloner(fn)` | ROM hooks, set once: the dispatcher of signal listeners, the waiters of stop / continue / end, the structured clone of cross-process events. |
| `signals()` / `signalOf(error)` | The signal table (`{ name, number, message, catchable }`); the signal an error ended a process with. |

Event routing per process (decided: **18.1 already copies on Rhino**). A process never sees another process's
objects, as in 18.2 (where it cannot):
- A queued native event is converted to JS once per receiving process, not once for the computer.
- `system.emit` passes its arguments by reference to listeners of the calling process (Node semantics) and as
  structured clones (the ROM's `structuredClone`, registered with `setCloner`) to listeners of every other process. A
  value that cannot be cloned (a function, a native object) throws `DataCloneError` from `emit`, as `postMessage`
  does: the clones for every listening process are made before any listener is taken (`once` listeners stay) or
  runs. Same for `system/promises.emit` and Java's `fireNow` (one conversion per process). `dgram.send` clones its
  message up front on every path (loopback and modems), so an uncloneable message fails the send with
  `DataCloneError` whether or not another program listens. Without a cloner
  (engine tests without the ROM) references are passed as before.
- Behaviour change, documented in `system.d.ts`: a listener in another program gets a copy, so mutating it does not
  reach the emitter, and frozen objects arrive unfrozen.

CPU permit and watchdog. `CpuPermit` is a fair one-holder lock per computer (the computer's `ComputerThread` slot):
a process `acquire`s it before running JS and `release`s it while blocked, and the kernel knows who holds it since
when. `Watchdog.check(now)` gives the holder `interrupt()` after the soft budget (`TimeoutState.TIMEOUT`) and
`close()` after the hard one (+ `ABORT_TIMEOUT`), and the kernel ends only that process (`SIGKILL`). On Rhino one
thread runs the whole computer per event: the machine holds the permit for each `handleEvent` as the root process,
and the watchdog's job is done by `TimeoutState` + the safepoint (`JSAbort`), computer-wide as today. Both classes are
unit-tested against fake runtimes; 18.2 runs the watchdog per virtual thread.

Defaults taken (no user decision needed):
- Copy now (above), so the behaviour change lands on the engine we know, before the engine switch.
- The kernel emits no events itself in 18.1; the ROM still emits `process_start` / `process_end` / `tty_released`.
- `process.argv` assigned anew is mirrored into the kernel; changed in place (`push`) it is not (`ps` shows the
  argv the process was started with).
- pid 0 is the root process (bios + OS) and cannot be signalled; pids grow and are not reused.

Left for 18.2: the GraalJS host and runtime, a loop per process, the watchdog and permit on virtual threads, a kernel
event queue per process (instead of the shared bus), `waitpid` as a parking call.

- [x] Split `IMachine` into a per-computer kernel plus a per-process runtime interface. The engine is selected by
  `cc-rhino.engine` while both exist. (`Kernel`, `ProcessRuntime`, `RhinoProcess`, `MachineEngines`.)
- [x] A Java process table (pid, ppid, pgid, sid, argv, cwd, tty, state, service), moved from `internal/tty`.
  (`KernelProcess`, native `internal/kernel`; `KernelTest`, `stdio/kernel.ts`.)
- [x] Signals and their default actions, foreground group per TTY, Ctrl+C / Ctrl+Z routing. (`Signal`,
  `Kernel.kill` / `killGroup` / `routeInput`; `KernelTest`, `JSKernelModuleTest`, the stdio and shell suites.)
- [x] Event routing per process: native events, and custom `system.emit` across processes as structured clones.
  (Copies already on Rhino; `JSKernelModuleTest`, `stdio/kernel.ts`.)
- [x] A CPU permit per computer: the `ComputerThread` budget. A process holds it while running JS and releases it in
  blocking calls. (`CpuPermit`; on Rhino held by the root around each event; `WatchdogTest`.)
- [x] A watchdog for runaway processes: soft = `interrupt`, hard = `close(true)` of that process only. (`Watchdog`;
  scheduled from 18.2 on, on Rhino `TimeoutState` stays the watchdog.)

### 18.2 — Per-process runtime on GraalJS

**Design (2026-12-08).** `-Dcc-rhino.engine=graaljs` (`MachineEngines`) runs a computer on GraalJS: the machine is
the host of the computer, every process is a GraalJS `Context` of its own on a virtual thread, and each process's
runtime is a `ProcessRuntime` of the 18.1 kernel. Rhino stays the default and is unchanged. The code lives in
`core/engine/graal/` plus `core/engine/GraalJSLoader` (packaging), split for Phase 19 into a language-neutral host and
the JS binding:
- host (no polyglot or JS type): `GraalJSMachine` (gate, routing, operations), `GraalProcess` (thread, loop, parking,
  permit, signals, timers, handles), `GuestRuntime` (what the host needs from a language), `NativeError` (the one
  mapping of a Java failure to a neutral error), `GraalWatchdog`, `HeapGuard`;
- JS binding: `GraalJSBinding` (the context, the loop's entry points, the host functions of `runtime.js`, the
  CommonJS loader), `GraalBridge`, `GraalValues`, `GraalKernelModule`, `graal/runtime.js`; `GraalEngine` (the shared
  `Engine` and the context options).

```
ComputerThread ──▶ Kernel.handleEvent ──▶ GraalJSMachine (host of one computer)
                                            ├─ shared Engine (GraalEngine: one per JVM, the sandbox options)
                                            ├─ the gate: processes run JS only while the computer thread lends its slot
                                            ├─ event routing: parked host calls (TIMER / IO / YIELD), listeners per process
                                            └─ GraalProcess (pid 0 = bios, then one per spawned process)
                                                 Context + virtual thread + task queue (the process's loop)
GraalWatchdog (one daemon thread) ──▶ Watchdog.check per kernel     HeapGuard (JFR + Old Gen) ──▶ Kernel.forceKill
```

Scheduling: **the computer thread lends its slot.** `handleEvent` routes the event (wakes the host calls parked
for it, queues a task in every process that listens), opens the gate and waits until every process is quiescent: idle
in its loop, or parked in a host call that waits for an event. A process takes the computer's `CpuPermit` for each
task (fair, so one process of a computer runs JS at a time) and releases it when the task ends or it parks.
- When the time slice is used up (`TimeoutState.isPaused()`, other computers waiting) or after half of
  `TimeoutState.TIMEOUT`, the machine closes the gate (no new task starts), queues a `cc:js-tick` and returns `OK`: the
  next event continues. A task already running finishes on its own thread: `handleEvent` waits 250 ms for it, and
  one that runs longer goes on outside the computer's slot, bounded by the watchdog (waiting longer would keep the
  next event, e.g. Ctrl+C, from the kernel until the watchdog ends the process). So one
  `handleEvent` never comes near the computer-wide timeout, and the computer-wide `TimeoutState` abort does not fire
  for a runaway process: the per-process watchdog ends only that process.
- Everything that wakes a process comes through `handleEvent`: timers are `timer` events, main-thread tasks end with
  `task_complete`, a `MethodResult.yield()` asks for a `cc:js-tick`. An idle computer costs nothing.
- `Kernel.handleEvent` holds the root's permit only for a machine that runs on the caller's thread (Rhino); a machine
  with threads of its own says so (`IMachine.ownsThreads()`).
- `handleEvent` therefore returns with every process quiescent, as Rhino's does, so the engine tests that drive a
  machine event by event run against both engines. The computer thread waits on a condition of its own (`quiet`),
  signalled only when a process becomes quiescent or ends; processes wait on `changed`. Nothing is signalled while
  everything is idle.
- A new process creates its context only inside the computer's slot (gate open, permit held). A computer has at
  most `CoreConfig.maxProcesses` processes (config `max_processes`, default 64); `spawn` beyond that throws `EAGAIN`.
- No lost wake-ups: a process that is between a host call returning a `MethodResult` and parking records the timer /
  IO events routed meanwhile (at most 64) and matches them when it parks; a timer is started and owned atomically.
- A process that ends outside the slot (killed from outside) asks for a tick when it woke a `waitpid`; an ending
  process counts as busy until it is gone, so `handleEvent` does not return while its parent is about to be woken.
- A machine that failed between events (the watchdog stopping the root, the heap guard) asks for a tick, and
  `handleEvent` of a closed machine returns the failure, so the computer shuts down instead of staying a zombie.

The process (`GraalProcess`, the loop):
- A Node-style loop on the process's virtual thread: take a task (an event for its listeners, a due timer, an
  immediate, a promise settled by a host operation, a signal, the end), run it; GraalJS drains microtasks after each
  task. Timers are game-tick timers (`MachineTimers`, `timer` events), as on Rhino; same-tick timers run in due order.
- Node's exit rule: the process ends when its main code has run and the loop has no ref'd work: no ref'd timer, no
  immediate, no pending `/promises` operation, no ref'd keep-alive handle (`internal/loop.handle`). Listeners of
  native events do not keep it alive (Node semantics, as on Rhino).
- A blocking host call parks the thread (it releases the permit) until the event it waits for arrives; the call then
  takes the permit again and returns. So sync APIs work everywhere: in callbacks, in `async` functions, in promise jobs.
- Ending: `process.exit(code)` runs the `'exit'` listeners synchronously (as Node does) and then closes the context
  from inside (`close(true)`: nothing of the process runs any more, `catch` cannot stop it). An uncaught exception or
  an unhandled rejection (`js.unhandled-rejections=handler`, at the end of the microtask drain, Node ≥ 15) ends the
  process with exit code 1 and the error on its stderr; the `'exit'` listeners run first.
- Signals: `terminate(signal)` interrupts the running JS (`Context.interrupt`, repeated from a helper thread while the
  task still runs; a parked host call is woken and ends the process from inside, so no `catch` sees it) and the loop
  then ends the process with 128 + n after its `'exit'` listeners (the kernel's `exiting`). A process that signals
  itself runs its `'exit'` listeners at once and closes itself, like `process.exit`. A signal that arrives while the
  `'exit'` listeners run interrupts them (the process ends with that signal's code).
- `SIGKILL` and `close()` (the watchdog's hard step, the heap guard) run **no** listener, `catch` or `finally`: the
  process thread closes its own context (`close(true)` from inside a parked call, after an interrupt of running JS,
  or when its loop wakes). Only if the running JS does not stop within 2 s is the context closed from outside.
  `signal(signal)` queues a task that runs `process.on(signal)` listeners. `stop()` holds the queue and keeps a woken
  host call parked; JS that is running finishes its current task first (GraalJS cannot suspend at a safepoint we
  control; Rhino cannot either). `resume()` releases what was held, in order.
- When a process ends, the runtime calls `Kernel.exit` and wakes its `waitpid` callers; the parent learns the code.

The host bridge (`GraalBridge`, `GraalValues`; the conditions of GATES gate 1):
- Native modules (`IComputerAPI`) and returned objects with script methods (`@ScriptFunction`, `IDynamicObject`,
  `ObjectProperties`) become plain JS objects whose functions are JS arrow functions around the host function
  (`new` on them is "not a constructor"); no host object or `ProxyExecutable` reaches a script.
- A `MethodResult` with a destination parks the thread (TIMER: the timer's id, IO: the event filter, YIELD: the next
  tick). The `ICallback` runs on the process's own thread with the permit held, never on the computer thread (it may
  touch the process's values); a new `MethodResult` with a callback parks again. `@ScriptFunction(mainThread = true)`
  is such a result already (`task_complete`). Arguments of a call whose work leaves the process thread
  (`IArguments.escapes()`, e.g. main-thread methods) are converted to Java at once, so no GraalJS value is read on
  another thread; functions among them are dropped.
- Each `x` also exists as `x/promises`: the same functions returning promises, settled by a task of the process's
  loop when the operation completes; objects returned through it get promise methods.
- Errors: one mapping point, `NativeError.of(Throwable)` → name, message and extra fields; the binding only turns
  that into a JS error (`GraalBridge.errorValue`), for native methods and the runtime's host functions alike. A
  `ScriptException` becomes a JS `Error` with its message and extra properties (`code`, …), thrown at the call site
  with `Value.throwException`; any other `Throwable` is logged and becomes `Error("Internal error in native
  method")`: no Java class name or message (also for `Error`s other than `StackOverflowError`, which becomes a
  `RangeError`). GraalJS's own exceptions passing through (an interrupt, a cancel, a JS error from a callback) and
  `VirtualMachineError`s are rethrown unchanged. A failed parked call throws at its call site (no `JSCallShim`).
- Nesting: host calls nested more than 64 deep in one process (JS → host → JS → …) throw
  `RangeError: Maximum call stack size exceeded`, before a Java `StackOverflowError` can happen in Truffle's frames.
- Values, as `JSValues` does for Rhino: numbers as `Long` when integral else `Double`, JS arrays as `ArrayTable`
  (1-based `Long` keys; now a public class shared by both engines, so modem messages between a Rhino and a GraalJS
  computer keep their shape), objects as `JSTable` (own enumerable data properties, no getter runs; cycles and depth >
  128 are a `ScriptException`, as on Rhino), binary data (`ArrayBuffer`, typed arrays, `DataView`) as a read-only
  `ByteBuffer` copy, a function as an opaque callback only as an argument itself (nested in an object or array it is
  dropped, so no function of one process reaches another, e.g. through a modem). Back: `byte[]` / `ByteBuffer` →
  `Uint8Array` (base64 through `Uint8Array.fromBase64`), records → objects (component names), maps → objects,
  collections / arrays / `ArrayTable` → arrays, enums (`name()`), `void` → `undefined`, `null` → `null`
  (`undefinedIfNull` honoured), objects with script methods → plain objects of wrapped functions (remembered in a
  `WeakMap`, so such a handle passed back, e.g. a TTY stream as a child's stdout, finds its Java object again). A
  GraalJS value of another context is never handed back (it becomes `undefined`). The function handle is no record,
  so Rhino's record conversion cannot read it either when it reaches a Rhino computer (a modem message).
- Scripts cannot steer the conversion: `runtime.js` captures the intrinsics it uses (`Reflect.apply`, `Array.isArray`,
  `Object.keys`, `Object.defineProperty`, `Promise`, `Map`, `WeakMap`, `Uint8Array`, …) before any script runs,
  binary data is recognised and sized by the engine, not by a script-visible `byteLength` or `instanceof` (an
  `ArrayBuffer` through the interop buffer, `hasBufferElements` / `getBufferSize`; a typed array or `DataView` through
  `ArrayBuffer.isView` and the captured intrinsic `buffer` / `byteOffset` / `byteLength` getters, then its buffer) and
  refused above `jsMaxArrayBufferSize`, and objects made for scripts
  get their keys defined (`Object.defineProperty`), so a `__proto__` key stays a key and no prototype setter runs.
  Native module objects have a null prototype.

The sandbox (`GraalEngine`; **decided by the user (2026-12-08): `SandboxPolicy.TRUSTED` plus our own hardening**,
because GraalJS 25.6.5.1 refuses the limit options, `js.timezone` and the `js.*-builtin` switches under
`CONSTRAINED`): `HostAccess.NONE`, no host class lookup or loading, `IOAccess.NONE`, no threads, processes, native
access, polyglot access, environment or inner-context options; `out` / `err` go to the log. Off: `js.print`,
`js.load`, `js.console`, `js.polyglot-builtin`, `js.polyglot-evalfile`, `js.agent-can-block`,
`js.java-package-globals`. Pinned: `js.locale=en-US`, `js.timezone=UTC`. From `CoreConfig`:
`js.string-length-limit` (`jsMaxStringLength`), `js.max-typed-array-length` (`jsMaxArrayBufferSize`),
`js.max-apply-argument-length` (500 000, as on Rhino). `js.graal-builtin` stays on only so that the runtime can take
`Graal.setUnhandledPromiseRejectionHandler` before it deletes `Graal`, `Java` and the other non-standard globals.
`SandboxSuite` (the escape suite of gate 1, now a JUnit test against the real bridge) checks all of it.

Watchdog and limits:
- `GraalWatchdog`: one daemon platform thread checks every live GraalJS kernel every 50 ms (`Watchdog.check`).
  Soft (the permit held for `TimeoutState.TIMEOUT`): `interrupt()` — the running task is aborted and the process ends
  with "Too long without yielding" (exit code 1). Hard (+ `ABORT_TIMEOUT`): `Kernel.forceKill` → `close(true)`. The
  root process (the bios) running away stops the computer ("Too long without yielding"), as today.
- A process whose context reports `resourceExhausted` (a host `OutOfMemoryError`, a stack overflow Truffle could not
  turn into a `RangeError`) is closed at once.
- Thread safety (the 18.1 review): every public method of `Kernel` is `synchronized`, so process threads, the
  computer thread and the watchdog share the table safely. Lock order: kernel, then machine; runtime methods only
  set state and wake threads. On Rhino nothing changes (the lock is uncontended), and the Rhino watchdog stays
  unscheduled (`RhinoProcess.interrupt` / `close` still need the computer's context; `TimeoutState` + the safepoint
  remain Rhino's watchdog until Rhino leaves in 18.7).
- `HeapGuard` (best effort, #19; **decided by the user: a guard instead of a hard heap limit**): one per JVM, started
  with the first GraalJS machine. JFR `jdk.ObjectAllocationSample` events (throttled) are kept for a sliding window of
  10 s, per process thread and in total. Every 2 s the guard reads the old generation's usage after the last
  collection (it sets no JVM threshold, which other tools may own). When that stayed ≥ 85 % of its maximum for 3
  checks in a row, the process with the most sampled allocation in the window is killed like SIGKILL (the root: the
  computer stops) — only if it allocated ≥ 16 MiB and the GraalJS processes made ≥ 25 % of all sampled allocation;
  otherwise the pressure is not theirs and nobody is killed (no fallback victim). After a kill it waits until the
  usage fell below 75 % or 10 s passed. Allocation is not retention, so a process that churns garbage can be killed
  instead of the one that leaks; without JFR the guard is off (logged).

Modules (the smallest loader; 18.3 then chose native ES modules, see there): every process has a CommonJS `require` over the
computer's file system (relative and absolute paths, `.js`, `index.js`, `require.paths` = `/rom/lib`, a module cache
per process) and the native modules: the computer's APIs (`internal/*` and their `/promises`), `babel-helpers`
(the same generated source as on Rhino, so the lowered ROM loads unchanged), and the GraalJS engine modules:
- `internal/events` (`on` / `once` / `off` / `listenerCount` / `emit` / `queueMicrotask` / `setImmediate` /
  `clearImmediate`): native events reach a process only while it listens; `emit` gives listeners of the same process
  the arguments by reference and those of other processes a copy (converted through Java like a native event, so a
  function throws `DataCloneError`); native names are refused (`ERR_RESERVED_EVENT`).
- `internal/loop` (`schedule` / `cancel` / `refresh` / `ref`, `handle` / `handleRef` / `handleClose`): the primitives
  of the ROM's `timers`. The job-context functions (`setContext`, `exitContext`, `post`, `stopContext`, …) and
  `waitIdle` do not exist: a process is a context now (18.5 rewrites their ROM users).
- `internal/kernel`: `kill`, `killGroup`, `info`, `list`, `pid`, `handleSignals`, plus `spawn({ program, argv, cwd,
  env, stdout, stderr, session, group, pgid })` → pid (create, start and run a program as a process), `waitpid(pid)` →
  `{ code, signal }` (parks; also in `internal/kernel/promises`; only the parent may wait, others get `ECHILD`; the
  statuses of a process's children go when it ends, at most 256 unreaped are kept) and `setOutput(stream)` (the caller's stdout and
  stderr; the in-game bios points the root at the first console). The rest of the 18.1 table functions (foreground,
  sessions for TTYs) follow with the ROM in 18.5.
- `parallel`, `async.unwrap`, `tslib` and the Rhino blocking checks do not exist on GraalJS (18.5 removes their users).

The globals of a process (`graal/runtime.js`, until the ROM's `internal/globals` takes over in 18.5): `require`,
`process` (`pid`, `ppid`, `argv`, `env`, `cwd()`, `exit`, `exitCode`, `on` / `once` / `off` for `'exit'` and signals,
`kill`, `nextTick`, `stdout` / `stderr` with `write`), `console` (`log` / `info` / `warn` / `error` / `debug`),
`setTimeout` & co. (with `ref` / `unref` / `hasRef` / `refresh`), `setImmediate` / `clearImmediate`,
`queueMicrotask`. A process's stdout / stderr are what its parent passed: a native stream with `write` (e.g. a TTY's),
the parent's own (`'inherit'`, the default), or nothing (`'ignore'`); the root's go to the log until the bios calls
`setOutput`. A write to a full pipe is dropped (streams with back-pressure come with the ROM in 18.5).

The bios: engine tests hand the machine their bios, which runs as pid 0. In the game the ROM's `bios.js` cannot run
on GraalJS before 18.5, so the `graaljs` factory boots a small GraalJS bios instead (as the prototype did): it
activates the screen and runs `/startup.js` from the computer's drive as a process on the first console; Ctrl+C and
the terminate button send it `SIGINT`.

Packaging (option C of gate 3, decided): NeoForge stores the GraalJS jars as resources under
`META-INF/cc-rhino/graaljs/` and `GraalJSLoader` loads GraalJS in a class loader of its own (child-first for GraalJS
packages the boot layer lacks, `META-INF/services` only from our jars); Fabric puts them on the class path (jar-in-jar;
since 18.6 Fabric uses the loader too, see there).
`-PgraaljsIsolated=false` falls back to jar-in-jar on NeoForge (with `-PgraaljsForGraalVM` for a GraalVM JDK);
`-PgraaljsVersion` builds against another GraalJS; `-PgraalvmHome` runs `runGametestGraal` on a GraalVM. Version: the
newest GraalJS, 25.6.5.1 (decided). The startup diagnostic logs the engine, the Truffle runtime and why there is no
JIT. The machine's own package (`core.engine.graal`) is loaded by the isolating loader and uses only public API of the
rest of the mod.

Defaults taken (no user decision needed):
- The computer thread lends its slot (above) instead of letting processes run freely on the carrier pool: the
  `ComputerThread` budget stays the knob for how much JS a server runs.
- In 18.2 a GraalJS process has the engine's globals, not the ROM's (`internal/globals`, `process.ts`, `internal/tty`
  build on Rhino's job contexts and green threads); the ROM programs and the shell run on GraalJS from 18.5 on.
- The FS callbacks (`fs.readFile(path, cb)`) build Rhino values directly (`FSAPI.withCallback`): on GraalJS they throw
  until 18.5 (the ROM's `fs` wrapper can implement them over `fs/promises`); the sync and promise flavours work.
- The `internal/*` restriction of #78 is not enforced on GraalJS (18.3 dropped it on both engines).
- `process_start` / `process_end` events are not emitted on GraalJS (the ROM emits them on Rhino); `waitpid` replaces
  them for the parent.
- A process blocked in a sync call runs nothing else (Node's semantics): its listeners of other events run after the
  call returns, where on Rhino they run meanwhile in other green threads (`JSConcurrentEventTest` pins both orders).
- Engine tests (`JSBlockingAPITest`, `JSConcurrentEventTest`, `JSEventBridgeTest`, `JSObjectPropertiesTest`,
  `JSRequireTest`, `JSValuesTest`) run on both engines (`@ParameterizedClass`). Rhino only, as they test Rhino's machinery or the ROM's job model: `JSAbortTest`, `JSSafePointTest`,
  `JSResourceLimitTest`, `JSSandboxTest`, `JSRhinoFeatureTest`, `JSTypeScriptAsyncTest` (Rhino's continuations,
  limits, sandbox and lowering; their GraalJS counterparts are `GraalJSSandboxTest` and `GraalJSProcessTest`),
  `JSParallelTest`, `JSPromisesTest`, `JSTimersTest`, `JSEventEmitTest`, `JSEventLoopTimingTest`, `JSFsAPITest`
  (FS callbacks), `JSMachineTest`, `JSKernelModuleTest` (the Rhino `internal/kernel`) and the `Stdio*` tests (18.5).

- [x] A context per process from the shared `Engine`, each on its own virtual thread. The loop owns timers,
  immediates, I/O completions and signals; Node's exit rules (the loop is empty).
- [x] The host bridge:
  - `@ScriptFunction` methods handed out wrapped in JS functions, never as a raw `ProxyExecutable`;
  - `MethodResult` and main-thread tasks park the virtual thread;
  - `Throwable` mapped to JS errors without Java names or messages (`Value.throwException`; no `JSCallShim`);
  - binary data as `Uint8Array`, records and objects;
  - a nesting limit for host calls.
- [x] `process.exit`, `'exit'` listeners, unhandled rejections (`js.unhandled-rejections`), stop / continue.
- [x] The sandbox of GATES gate 1 (`TRUSTED` + our hardening, see above), the limit options from `CoreConfig`;
  `SandboxSuite` in the tests.
- [x] The watchdog on its own thread (found in the 18.1 review; harmless on Rhino, where nothing schedules it):
  - `Watchdog.check` reads `Kernel.process()` (a plain `TreeMap`) from another thread: make the table safe to read
    there (a concurrent map, or the kernel's own lock), as `CpuPermit.hold()` already is;
  - `RhinoProcess.interrupt` / `close` need the computer's context (`Context.getCurrentContext()`): the GraalJS
    runtime must do both from any thread (`Context.close(true)`, an interrupt), and a Rhino watchdog would have to
    post them onto the computer thread;
  - soft = `interrupt`, hard = `close(true)`, and close a process whose context reported `resourceExhausted`.
- [x] The CPU permit per process.
- [x] The best-effort heap guard (#19).
- [x] Packaging (option C) and the startup diagnostic; GraalJS 25.6.5.1.
- [x] A GraalJS test harness running programs as kernel processes; the engine tests on both engines where they apply.
- [x] The 18.2 fixes add no language dependency (Phase 19, "Already in Phase 18"): `core.kernel` talks to a process
  only through `ProcessRuntime` and has no polyglot or JS type or hook; the host (`GraalJSMachine`, `GraalProcess`,
  `GuestRuntime`, `NativeError`, `GraalWatchdog`, `HeapGuard`) imports no `org.graalvm.polyglot` and touches no guest
  value, the binding is `GraalJSBinding` + `GraalBridge` + `GraalValues` + `runtime.js` (19.2 moves the host, it
  does not rewrite it); main-thread arguments are plain Java values converted on the process's thread; errors have
  one mapping point (`NativeError`); values between processes are plain copies (`system.emit` refuses functions with
  `DataCloneError`, data drops them, a function handle never reaches another process); no new flag on
  `@ScriptFunction`. The machine still names its binding in two places (`newGuest`, the bios), which 19.1's registry
  replaces.
  - `runtime.js`: everything at the host boundary (value conversion, handles, errors, the promises of host
    operations) uses intrinsics captured before any program ran. The interim Node globals it defines until 18.5
    (listener lists, timers, the `require` cache, `console` formatting) still call ordinary built-ins: a program that
    patches them only breaks itself. They go with 18.5, when the ROM's `internal/globals` takes over; what stays in
    the binding then must keep to captured intrinsics.
- [x] The review of `cd59dc780` (2026-12-08), each fix with a test (`GraalJSProcessTest`, `GraalJSSandboxTest`,
  `graal/GraalJSMachineTest`, `graal/HeapGuardTest`, gametest `graaljs_test.interrupt`; CI runs `runGametestGraal`):
  - main-thread methods read GraalJS values on the server thread → `escapes()` converts eagerly;
  - `SIGKILL` ran `'exit'` listeners, a process stuck in them could not be killed → the semantics above;
  - busy hand-over between the computer thread and idle processes → the `quiet` condition;
  - script-controlled sizes and intrinsics during conversion, forged handles → captured intrinsics, interop buffers;
  - functions nested in values crossed into other processes → dropped, foreign values refused;
  - lost wake-ups, context creation outside the slot, no process limit → see Scheduling; a task still running
    when the gate closes gets 250 ms, then runs on outside the slot until the watchdog ends it (deliberate, above);
  - the heap guard's window, fallback victim, trigger and JVM thresholds → the policy above;
  - only `Exception` caught; zombie machines; `waitpid` stealing / never reaping; `[[Set]]` on result objects; no
    Ctrl+C in the GraalJS bios; I/O callbacks on the computer thread → fixed as described above.
  - Left as is: `MainThreadContext` still words a host exception as "Java Exception Thrown" (shared with Rhino; the
    GraalJS cause, values read off-thread, is gone). The watchdog's budget is per task, as on Rhino per event: a
    process that yields between tasks starts a new budget, but it also gives up the permit in between.

### 18.3 — Modules
- [x] A loader: **native ES modules** (decided by the user, 2026-12-08, option B, against the recommendation to keep
  the CommonJS loader). Tests: `GraalJSModulesTest`, `ModuleFileSystemTest`, `GraalJSSandboxTest`
  (`modules_come_from_the_computer_only`), `JSRequireTest` (both engines), gametest `GraalJS_Test` (an ES module
  `/startup.js` with top-level await).
- [x] Parsed ROM sources are shared through the `Engine`. Tests: `GraalJSModulesTest`
  (`rom_sources_are_kept_and_others_are_not`, `processes_share_the_rom_sources`), `GraalJSStartBenchmark`.
- [x] ~~Keep the #78 rule per process~~ → **#78 is dropped on both engines** (decided by the user, 2026-12-08:
  "Dann die internal/* Regel abschaffen ist ja nicht schlimm wenn jemand darauf zugreifen kann"). Native functions
  that could let one process tamper with another check the caller's rights in Java instead. Tests: `KernelTest`
  (`a_process_controls_itself_and_its_descendants`, `only_the_session_sets_its_terminals_foreground`),
  `JSKernelModuleTest` (`a_program_changes_only_its_own_processes`), `GraalJSModulesTest`
  (`hooks_of_the_os_are_the_root_processes`), `stdio/kernel.ts`, `stdio/modules.ts`, `stdio/repl.ts`.

**The loader (GraalJS).** `import` is GraalJS's own ES module loader (`DefaultESModuleLoader`), with no MLE hook and
no stack inspection. Each process's context reads through `graal/ModuleFileSystem`, a polyglot `FileSystem` in the JS
binding:
- It is a read-only view of the computer's `FileSystem` (its mounts only, never the host). Writing, creating,
  deleting, moving and linking throw, also where the mount is writable. Paths are `graal/ModulePath`s
  (`/`-separated, `file:///rom/lib/fs.js` on every OS); `..` stops at the root.
- Sockets stay off: a non-`file:` URI (`http:`, `jar:`) fails with "Socket IO is not allowed".
- GraalJS hands a bare specifier to the file system as a relative path, so the binding resolves it there:
  - a native module (`internal/*`, the APIs, `babel-helpers`, the engine modules) → a made-up ES module at
    `/@native/<id>.js`. Its default export is the native object itself (the same null-prototype / frozen object
    `require` returns); every member is also a named export.
  - a ROM core module, also as `node:<name>` (GraalJS sees that one as a URI) → `/rom/lib/<name>.js`.
  - a name on `require.paths` (default `/rom/lib`). Unlike `require`, there is no lookup at the root.
- A path names the file, the file plus `.js`, or the directory's `index.js` (Node's CommonJS rules, used for `import`
  too).
- A query names a fresh instance of the same file (`import('./prog.js?v=2')`, as in Node).
  - Inside a module path the query is written `%3F…` (`ModulePath.QUERY_MARK`), and its URI has a real `?query`.
    Truffle turns every module path into a host path (`Paths.get`, to look for internal resources), and Windows
    refuses `?` in paths. Windows CI found this.
- Formats: `.mjs` is an ES module, `.cjs` CommonJS. A `.js` file is CommonJS unless it has `import` / `export`
  declarations and does not compile as a CommonJS function body (Node's syntax detection; `graal/ModuleFormat`).

CommonJS interop:
- `import` of a CommonJS file reads its *face*, a made-up ES module that runs the file through `require` (cached).
  - Its default export is `module.exports`, or `exports.default` when the module sets Babel's `__esModule` (#49).
    That is how the ROM's TypeScript sources import each other, so the meaning stays when the ROM becomes ES modules
    in 18.4.
  - The named exports are the names its source assigns (`exports.x =`, `exports['x'] =`,
    `Object.defineProperty(exports, 'x', …)`, as Node's cjs-module-lexer), read once the module ran.
- `require` of an ES module links and runs it at once and returns its namespace (Node's `require(esm)`):
  `GraalJSBinding.importSync` evaluates `import * as ns from '<path>'; export { ns }` with `js.esm-eval-returns-exports`.
  `require.uncached` of an ES module gives a fresh instance (`?fresh=n`).
- `require` itself is the CommonJS loader of `graal/runtime.js`, resolved in the binding (the same rules, plus the
  root fallback of Rhino's `JSRequire`). The made-up modules reach the loaders through `globalThis[Symbol.for
  ('cc-rhino.modules')]`, a non-writable, non-configurable property no script can redirect.

Programs:
- The runtime's `main(program)` imports the program (an ES module, or CommonJS through its face) and calls its
  exported `main(args, cwd)` (or `default.main`).
- Top-level await works: the process stays alive while the import or `main`'s promise is pending.
- Every process is a new context, so a program is loaded afresh on every run. Within one process, `import()` caches
  like Node; a query gives a fresh instance.
- The ROM's dynamic callers (the job body, the shell's program metadata, the REPL) still run on Rhino. They move to
  `import()` with 18.5 (below), when the ROM runs on GraalJS.

Rhino keeps its CommonJS loader (`JSRequire`, Babel's ESM → CJS step) until 18.7; only #78 is gone there too.

**#78 dropped, rights in Java instead.** Every module may require `internal/*` on both engines. The `.d.ts` still
mark them as meant for ROM library code, and the ROM wrappers stay the public modules. Audit of what that opened, and
how it is closed:
- The kernel knows the calling process (`Kernel.setCaller`: on Rhino the pid of the running thread, on GraalJS the
  process whose thread calls; host threads count as the root). `Kernel.mayControl(caller, pid)` allows the root, the
  process itself and its ancestors (a parent that ended still reaps its child). `Kernel.mayControlTty(caller, tty,
  pgid)` allows the root, members of the TTY's session and ancestors of its leader, for a group of that session.
- `internal/kernel` on Rhino:
  - `start`, `attach`, `exiting`, `exit`, `setCwd`, `setArgv`, `setService`, `setBackground` and `catchSignal` need
    `mayControl`.
  - `setForeground` needs `mayControlTty`.
  - `handleSignals`, `onSignal`, `onStateChange` and `setCloner` are the root's (the OS installs them at boot).
  - Anything else throws `EPERM`.
- `internal/kernel` on GraalJS: `handleSignals` is the root's. `kill` / `killGroup` stay open on both engines, as on
  POSIX for one user. `spawn` only creates children of the caller; `setOutput` only changes the caller.
- `internal/loop` on Rhino: `postRoot` (run code as the root, which passes every check) is the root's. `failContext`,
  `stopContext` and `continueContext` need `mayControl` on the context's process.
  - So only the root starts the service manager (`internal/services.startManager`, which used `postRoot` for whoever
    asked first). Init does that at boot. Without the OS, a test's root code calls it (gametest
    `net_test.repeater.r`). Otherwise a program gets "The service manager is not running".
- `internal/peripheral.setDeviceFile` / `removeDeviceFile` (spoofing `/dev`) are the root's, through
  `IAPIEnvironment.callingProcess()`.
- Nothing needed the polyglot file system as a fallback.
- Not closed, and not a boundary on Rhino anyway (one shared realm, see AGENTS.md):
  - `internal/loop.post` to the service manager's context runs a function in its (root) thread.
    `internal/services.request` is built on it. 18.5 turns the manager's requests into messages.
  - A program can patch built-ins that ROM code later calls.
- On GraalJS, processes share no realm, so the checks are a real boundary there.

**Measurements** (`GraalJSStartBenchmark`, `CC_RHINO_BENCHMARK=1`; stock JDK 25, interpreter only, a process that
loads 16 ROM modules): median start 2.6 ms without modules and 7.0–8.4 ms with them (p95 9–12 ms; 31 ms when nothing is
shared). Heap: 174 KiB per live process with those modules. GraalJS already shares parses through its source cache;
the ROM's CommonJS sources are also kept JVM-wide (`graal/ModuleSources`, ROM mounts only), so the weak cache cannot
drop them. With modules the start is above the 5 ms median: the time goes into running the module bodies in the
interpreter, not into parsing. That is for 18.5 / 18.6 (fewer modules on the start path, lazy globals, the JIT on
GraalVM). The heap is within the 300 KiB budget.

### 18.4 — Build pipeline
Rhino stays the default engine until 18.7, so its build stays as it was; GraalJS gets a second build next to it.

- [x] **Two builds** (`compile-ts.mjs`, one Babel worker per engine): Rhino's (`babel-preset-rhino`: lowering, ESM →
  CommonJS, the `babel-helpers` module), and GraalJS's (`babel-preset-graaljs`): `@babel/preset-typescript` strips the
  types and nothing else happens. The output is native ES modules with modern syntax (`async` / `await`, classes with
  fields, `#private`, static blocks, block scoping, spread, destructuring); no helper is used (the preset fails the
  build if one is asked for) and no `require("babel-helpers")` is emitted. Source maps (`sourceMap` / `inlineSourceMap`)
  map both outputs to the `.ts` files. Both presets drop import specifiers used only as types (tsc's elision,
  `elideTypeOnlyImports` in `compile-ts.mjs`): Babel 8 removes only those marked `type`, and a type name left in a
  native ES module's import is a link error (`… does not provide an export named 'Token'`). The import itself stays,
  as `import "m"`, so module loading is unchanged on Rhino.
- [x] **Layout** (decided; simple for 18.7 to delete): a tsconfig's `ccRhino.graaljsOutDir` names the second output
  directory. The ROM: `build/generated/js` (Rhino) and `js-graal` (GraalJS), in the jar `data/cc_rhino/js/` and
  `data/cc_rhino/js-graal/` (bios + `rom/` each, with its own `/rom/commands.json` and copied assets). Engine tests:
  `testJs` / `testJs-graal` on the test classpath as `ts-fixtures/` / `ts-fixtures-graal/`. Gametests: `testModJs` /
  `testModJs-graal` (`runGametestGraal` copies the latter). The second ROM costs about 2 MB uncompressed (~0.5 MB in
  the jar), and the workers run in parallel, so build time barely changes.
  - The engine picks its ROM: `IMachine.Factory.romDirectory()` (`MachineEngines.RHINO_ROM` = `js`, `GRAALJS_ROM` =
    `js-graal`); `ComputerExecutor` loads `<dir>/bios.js` and mounts `<dir>/rom`. GraalJS still boots its own bios
    (`graal/bios.js`, 18.2) until 18.5 / 18.6, over the GraalJS ROM.
  - `-Dcc-rhino.rom-dir` now names the directory holding both builds (`projects/core/build/generated`, like
    `data/cc_rhino/`), so the run configurations work with either engine.
- [x] **Not needed on GraalJS**: `tslib`, `async` (as a lowering helper; `async.unwrap` / `parallel` go in 18.5), the
  `Symbol.asyncIterator` polyfill: GraalJS never registered them. `babel-helpers` stays a native module there only for
  CommonJS output that user projects compiled for Rhino (`ccRhino.engine` defaults to `rhino`); it goes with Rhino in
  18.7. The ROM needs none of them on GraalJS.
- [x] **Imports of ROM modules mean the same on both engines.** On Rhino a default import of a ROM module (named
  exports only) is its `module.exports`; a native ES module has no `default`. Decisions:
  - Imported *by name* (`import fs from 'fs'`, `'node:path'`, a module on `require.paths`), a ROM ES module is reached
    through a **builtin face** (`/@builtin/rom/lib/x.js`, `ModuleFormat.builtinFace`): its exports, plus a default
    export that is the module's namespace, as Node's built-in modules' default is their `module.exports`. Imports by
    path read the module itself (no `default`).
  - A module whose value is one object exports it as `"module.exports"` (Node's convention for `require(esm)`):
    `export { proc as 'module.exports' }` (`console`, `process`, `events`, which is the `EventEmitter` class).
    `babel-preset-rhino/modules.mjs` turns that into `module.exports = proc`; on GraalJS `require` and the builtin
    face's default return it. `babel-preset-graaljs` refuses `module` / `exports` / `__filename` / `__dirname` in an ES
    module.
  - Modules that returned `module.exports` from their own functions (`system.on`, `peripheral.on`, `service.on`,
    `rednet.on` return the module) import themselves by name (`import self from 'system'`).
  - Lazy members became re-exports: `timers.promises`, `dns.promises`, `readline.promises` (`import promises from
    'timers/promises'; export { promises }`), `path.posix` (`import posix from 'path'`), and `util`'s `types`,
    `MIMEType`, `MIMEParams`, `TextEncoder`, `TextDecoder`, `parseArgs`, `defineCommand`. On Rhino they stay lazy:
    `modules.mjs` compiles an import whose bindings are only re-exported with Babel's `lazy` option (the target is
    required on first read, so load order and cycles are as before). On GraalJS they are loaded with the module.
  - `readline` ↔ `readline/promises` was a cycle (a temporal-dead-zone error as native modules): the implementation
    moved to `internal/readline`, which both import.
  - The 18.3 ES faces of the engine's own modules (`internal/events`, `internal/loop`) failed with
    `MODULE_NOT_FOUND`; they read the runtime's module now.
  - Pinned by `GraalJSRomTest`: every ROM module and every program with a `main` is loaded on both engines (on GraalJS
    with `import()`); all of them link on GraalJS, and the 113 that also evaluate there have the same type, keys and
    value types as on Rhino, the same object by bare name and by path, and a default import equal to `require`. The
    others fail while evaluating, not linking: `internal/tty` calls `internal/kernel.signals()`, which the GraalJS kernel
    module does not have yet (18.5 / 18.6). The test stands in for `internal/async` / `internal/parallel`, which GraalJS
    lacks. `GraalJSModulesTest.rom_es_modules_imported_by_name_are_like_node_builtins` pins the faces;
    `StdioLibraryTest.exports` still pins Rhino.
  - Open (found here, for the engine work after 18.4): `require` of an ES module that throws while evaluating does not
    throw. GraalJS's nested `Context.eval` of a module returns the namespace and throws the error later in a promise
    job, which ends the process as an uncaught error (`GraalJSModulesTest.a_module_that_throws_fails_each_require_of_it`,
    disabled). `import()` reports it correctly. (Fixed in 18.6b.)
- [x] **`GraalJSFeatureTest`** pins what GraalJS runs natively (async functions and generators, `for await` closing
  iterators, `Symbol.asyncIterator`, class fields, `#private`, static blocks, `#x in o`, extending built-ins,
  per-iteration bindings, spread / rest, destructuring, `new.target`, ES2022+ built-ins, dynamic `import()`, ES modules
  with top-level `await` and a `"module.exports"` export) and runs the compiled fixtures of `src/test/ts/features/` from
  `ts-fixtures-graal/` (checking that nothing was lowered). `JSRhinoFeatureTest` stays for Rhino until 18.7.
- [x] **User projects** (`compile-ts.mjs --project`): `"ccRhino": { "engine": "graaljs" }` compiles for GraalJS (ES
  modules, no lowering); the default `rhino` compiles as before. `graaljsOutDir` adds the GraalJS build next to the
  Rhino one. A file using TypeScript's CommonJS forms (`import x = require()`, `export =`) is compiled to CommonJS for
  GraalJS too (Babel's helpers inlined), which GraalJS loads through its CommonJS face.

### 18.5 — ROM process model
- [x] `internal/tty` (jobs, process table, signals), `child_process`, `services`, bash job control and `system`
  events become kernel calls. On GraalJS a job is a kernel process with a context of its own: the parent creates it
  (`internal/kernel.spawn`, as on Rhino) and starts it with `start(pid, { program: '/rom/os/process.js', env, data })`;
  the child (`/rom/os/process`, `internal/tty.runChild`) builds its `Job` from `data` (its streams as descriptors:
  native TTYs and pipes pass as handles, a file by path, `ignore`, any other stream through a pipe its parent copies
  from) and imports the program. The parent's `Job` of a child is a handle: the machine reports its children's
  state changes (`cc:child` event, `reap()`, blocking `waitChild(pipes?)`), so `wait` / `waitAll` / `waitForeground`
  block in the kernel instead of a nested event loop. The child runs its own `'exit'` and signal listeners and
  reports its own failure through hooks of the runtime (`internal/process.setHooks`: `exit`, `signal`, `uncaught`);
  the parent restores the terminal and reports a signal that ended it. `process_start` / `process_end` /
  `tty_released` are emitted by the machine. Rhino keeps its job threads unchanged (`GRAAL` in
  `/rom/lib/internal/engine` picks the path; `internal/kernel.engine()`).
- [x] `parallel` and `async.unwrap` are removed — on GraalJS: `internal/parallel` / `internal/async` are stand-ins of
  the runtime whose `spawn` / `waitFor*` / `unwrap` throw `ERR_RHINO_ONLY` ("… is not available on GraalJS: use
  promises (await) or a child process"); `async.run` works (a promise-driven generator). The ROM's users take
  other paths there: `child_process.spawn` (`whenEnded`), `spawnSync` (reads its pipes itself between
  `waitChild(pipes)` calls; `PipeHandle.notifyReadable`), the shell's `wait` (`waitOnce`), the services (async
  manager), the REPL (awaits a promise result without blocking), `readline`'s blocking `question()` (reads a cooked
  line with `readSync`). `wget`, `curl` and `gps` became `async main` on both engines. Rhino keeps both modules.
- [x] The blocking errors inside async code / native callbacks are removed (#38): GraalJS has none (a host call may
  block anywhere); Rhino keeps them until 18.7.
- [x] Programs mostly unchanged (sync APIs stay).
- [x] **`import()` instead of `require.uncached`**:
  - [x] The job body is the runtime's `main`: it imports `/rom/os/process`, which imports the program
    (`internal/process.importModule`, as the ROM is compiled for Rhino too, which cannot parse `import()`).
  - [x] The shell's program metadata (`internal/shell/metadata`) — decided during the night run (2026-12-09), to
    review: it stays synchronous (Tab completion is), through `require.uncached`, which on GraalJS evaluates a fresh
    instance of the ES module (`importSync` with a fresh query). Its source check also finds `export const command`.
  - [x] The REPL's top-level `await` (GraalJS): an input with a top-level `await` runs as the body of an async
    function (`AsyncFunction`, still inside the REPL's scope), and the REPL awaits a promise result without blocking.
  - [x] The REPL's `import` declarations as inputs (18.6b): rewritten into `var` declarations of the names they bind
    (default, named with `as`, `* as`, side-effect, attributes ignored), so they land in the REPL's scope; on GraalJS
    the module comes from `await import(…)` (the input becomes async), on Rhino from `require` with the build's
    interop (`default` = `module.exports`); relative specifiers resolve against the working directory. Tests:
    `stdio/repl.ts` (Rhino), `GraalJSShellTest.the_repl_awaits_at_the_top_level`.
- [x] **Top-level await** in programs: the child's `import()` of the program holds a keep-alive handle until it
  settles.
- [x] The service manager's requests become messages: on GraalJS the manager runs in the root process (pid 0); other
  processes send `{ service: { id, op, name } }` with `internal/kernel.send(0, …)` and block in `receive()` (or wait
  for the `cc:message` event, `service/promises`); the root answers `{ serviceReply: id, ok, value | error }`.
  `status` / `list` ask the root there (the state is its own). The manager's work (`startUnit`, `waitReady`,
  `stopService`, `bootAsync`) is async on both engines (promises instead of nested loops); Rhino still runs it in the
  manager's thread. The OS boots the services with `bootAsync` on GraalJS and starts the shells once it settled.
- [ ] **ROM and OS code use the `/promises` modules and `async` / `await` more** — decided during the night run
  (2026-12-09), reviewed by the user on 2026-12-09: deferred to its own step. The listed call sites (`turtle_work` inventory scans,
  `peripheral` / `/dev` discovery, `df` / `du` / `find`, network lookups) are synchronous helpers of synchronous
  programs (`tunnel`, `excavate`, …); a `Promise.all` there needs the whole call chain async, on both engines, with a
  gametest per program. Done so far: `wget`, `curl`, `gps` (`async main`).
  - Examples: inventory scans in `internal/turtle_work.ts` (`emptySlot`, `findItem`, `refuelFor`: all 16
    `getItemCount` / `getItemDetail` at once), `peripheral` / `/dev` discovery, `df` / `du` / `find` stats, and
    network lookups.
  - Turtle movements can be issued ahead, e.g. `tunnel` / `go` with a known path: `turtle/promises` queues them and
    runs one command per tick. The queue holds at most 16 pending commands (`TurtleBrain`, "Too many ongoing turtle
    commands").
  - Caveat: a failed queued command does **not** cancel the ones after it. Dependent steps stay sequential, such as
    dig → move → retry in `move()` / `clear()`; a queued move would still run after the dig before it failed.
    Pipelining needs a check of the results and a way back, or a native "abort the rest of the queue on failure".
  - Each conversion needs a test that the order and the failure handling stay the same.
  - **Decided during the night run (2026-12-09, 18.6b), reviewed by the user on 2026-12-09: kept, not converted.** Measured
    (`crossing_processes_and_the_host`): a sync host call costs 1.2 µs, an awaited `/promises` call 6.4 µs, one in a
    `Promise.all` 5.6 µs. The listed call sites make sync calls that do not wait for a tick: `getItemCount` and the
    plain `getItemDetail` read the turtle's inventory snapshot, the `/dev` discovery and `df` / `du` / `find` call
    `peripheral` / `fs` on the computer thread. `Promise.all` there would be slower and turn one-shot tools into async
    ones (against "one-shot tools are straight-line code"). It pays only for calls that wait for the main thread or the
    network: `getItemDetail(slot, true)`, inventory peripherals (`list`, `getItemDetail` of a chest), HTTP. Programs
    doing those in a loop are the candidates (none in the ROM today besides `wget` / `curl` / `gps`, done).
- [x] Leftovers of 18.2–18.4: `internal/kernel` on GraalJS has Rhino's functions (`signals()`, `info`, `list`,
  `pids`, the setters, `catchSignal`, `foreground` / `setForeground`, `inUse`, `acceptsInput`, `handleSignals`, …;
  `onSignal` / `onStateChange` / `setCloner` / `attach` / `exiting` stay Rhino's, as they serve a shared realm);
  `internal/loop.postRoot` is not used on GraalJS (the manager is the root's own code).

**Decided during the night run (2026-12-09), reviewed by the user on 2026-12-09:**
- A process's environment is its own on GraalJS: the parent hands the child a snapshot (`env.all()` plus the job's
  own variables), and `process.env` changes stay in the process. On Rhino the `env` module is shared by all.
- When a job ends, its children in its own session end too (as on Rhino, where they are threads of the job); detached
  children and those in another session live on. The ROM does it (`internal/tty`), not the kernel: a process that a
  plain `internal/kernel.spawn` started outlives its parent. **Changed in the review:** the night run sent SIGKILL; now
  they get SIGTERM, so that they can clean up (`process.on('SIGTERM')`, `'exit'` listeners), and the kernel sends
  SIGKILL to those still running 2 s later (`internal/kernel.terminate(pid, graceMs)`, `Kernel.terminate` /
  `killOverdue`, ticked by the GraalJS watchdog thread; as systemd stops a unit). Tests: `KernelTest`,
  `GraalJSShellTest.a_jobs_children_get_sigterm_then_sigkill`.
- Writing to a pipe whose reader closed it sends the writer SIGPIPE on GraalJS (as on Linux), not only in a shell
  pipeline.
- The runtime's own output of a child (an error before its streams exist) goes to the child's stdout / stderr when
  they are a TTY or a pipe (`start(…, { stdout, stderr })`), else to the parent's.
- `services.boot()` blocks and is Rhino's; GraalJS's root uses `bootAsync()`. A blocking `service.start()` & co. in
  the root process of GraalJS throws (use `service/promises`).
- Library functions that only wrap a promise with `unwrap` (`audio.playNote` & co., `gps.locate`, the sync `rednet`
  functions) throw `ERR_RHINO_ONLY` on GraalJS; their `/promises` forms work.

**Differences between the engines that remain (GraalJS vs. Rhino):**
- A Ctrl+C typed while a GraalJS process runs JS without pause (an endless loop) interrupts it only through the
  kernel's signal (the TTY in cooked mode); the REPL reads in raw mode, so it cannot stop such an input there.
- `require` of an ES module that throws while evaluating: fixed in 18.6b.
- The `/promises` conversions above are open; top-level `await` in the REPL is GraalJS only (Rhino has no native
  `async`).
- Error locations: GraalJS's stack frames (`at f (/path:line:col)`) are parsed by `formatError` too; the messages of
  engine errors differ (e.g. `TypeError: Cannot read property 'x' of undefined`).

### 18.6 — Limits, tests, docs
18.6a (branch `claude/18-6a-limits-ac02f0`): limits, packaging, the performance guides. **Decided during the night run
(2026-12-09), reviewed by the user on 2026-12-09** (all kept as decided) — each the recommended option:

- **Limits on GraalJS.** The `CoreConfig` limits were already context options (18.2); 18.6 checks each of them on
  GraalJS and closes the gaps:
  - `js_max_string_length` → `js.string-length-limit`: every way to build a long string (`+`, doubling, `repeat`,
    `pad*`, `join` also of a sparse array, `JSON.stringify`, `replace` with `$'`, template strings,
    `String.fromCharCode.apply`) throws a catchable `RangeError: Invalid string length`.
  - `js_max_array_buffer_size` → `js.max-typed-array-length`. GraalJS applies it **in bytes** to `ArrayBuffer`, every
    typed array (`Float64Array(n)` = 8n bytes), resizable buffers' `maxByteLength` and `resize`, `SharedArrayBuffer`
    (also growable), `transfer`; plus the host conversion (`GraalValues`, both directions). No new option needed.
  - `apply` / `Reflect.apply` / spread calls: `js.max-apply-argument-length` (500 000, as on Rhino).
  - **Call depth: `js_max_stack_depth` stays Rhino's.** GraalJS has no depth option; `sandbox.MaxStackFrames` exists in
    the community build (25.6.5.1) but *cancels the context* (uncatchable) and instruments every call. Truffle turns a
    stack overflow into a catchable `RangeError: Maximum call stack size exceeded`, so the depth is the thread stack:
    ~650 plain calls on a virtual thread at the default 1 MiB (`-Xss`; ~3 600 with `-Xss4m`, measured), more with the
    JIT. Deep recursion through builtins (`forEach`), deeply nested source (`eval`) and `JSON.parse` are catchable too;
    on Rhino the last two overflow the Java stack and stop the computer (pinned as such). The config comment says so;
    the server guide recommends `-Xss2m`.
  - CPU: `GraalWatchdog` (7 s soft = interrupt, +1.5 s hard = close). New tests: a backtracking regular expression
    (back-reference, so TRegex's backtracker) is interrupted; a runaway bios is interrupted (soft) and closed (hard)
    and the computer stops with "Too long without yielding".
  - Heap guard and `max_processes`: unchanged (tests from 18.2). No new config entries: the heap guard's thresholds and
    the watchdog's timeouts stay constants, as on Rhino.
  - Tests: `JSResourceLimitTest` runs on both engines (`@ParameterizedClass`) with the new cases (call depth, native
    recursion, nested source, every buffer kind, spread); `GraalJSProcessTest.the_watchdog_interrupts_catastrophic_regex_backtracking`,
    `graal/GraalJSMachineTest.the_watchdog_*_bios_*`.
  - BigInt digits (closed 2026-12-09): GraalJS checks the limit where it builds strings from strings (so `` `${big}` ``,
    `'' + big` and `JSON.stringify` with a `toJSON` already threw), but not where it turns a BigInt into digits:
    `(2n ** 10000000n).toString()` returned 3 M digits under a 1 Mi limit, and the next operation on them threw. GraalJS
    has no option for it (nor one for the size of a BigInt; its only cap is Java's `BigInteger` range). `runtime.js`
    replaces `BigInt.prototype.toString` and `toLocaleString` (same name, `length` 0, writable and configurable like the
    builtins, not frozen) with guards that throw the engine's `RangeError: Invalid string length`. `toString`: a value
    within ±2 ** (limit − 2) cannot be too long in any radix and goes straight to the builtin (one shift); above that,
    the bit length (shifts) gives a lower bound of the digit count, which throws before converting when it is past the
    limit, and the result's length is checked in the narrow band left. `toLocaleString` without options writes every
    decimal digit, so it uses the same bound before ICU formats (which takes seconds for 100 000 digits); with options
    (e.g. `notation: 'compact'`) it formats, and every result is checked. The limit comes from the host (`stringLengthLimit`, `CoreConfig.jsMaxStringLength`). Not covered:
    conversions that never call a JS function — `String(big)`, `new String(big)`, property keys, `[big].join()` of one
    element, `Symbol(big)`, `encodeURIComponent(big)`, `Intl.NumberFormat#format` — still give a string past the limit
    that throws at the next concatenation; its size stays proportional to the BigInt (at most one character per bit).
    BigInts themselves are bounded only by the heap guard (as on Rhino). Rhino is unchanged. Test:
    `JSResourceLimitTest.bigint_conversions_past_the_string_limit_are_catchable_range_errors` (GraalJS).
- **Packaging.** GraalJS stays **bundled** in the mod jars (gate 3: it becomes the only engine in 18.7, so a separate
  download would be required by everyone); it is **not** a separate artifact. What changes:
  - `:core` only compiles against GraalJS (`compileOnly(polyglot)`; the tests and `:standalone` add it at run time).
    The published `core` POM no longer lists GraalJS; without the jars Rhino works and `GraalJSLoader` fails with
    "Cannot load GraalJS".
  - **Fabric uses the isolating loader too** (`buildSrc/.../cc-tweaked.graaljs-bundle.gradle.kts`, shared with
    NeoForge): the jars are resources under `META-INF/cc-rhino/graaljs/`, extracted at the first GraalJS start and
    loaded child-first by `GraalJSLoader`, so another mod's Truffle / GraalJS on Knot's class path cannot replace or mix
    with ours, and a GraalVM JDK's own modules are used where they exist. The published Fabric POM lists no GraalJS (only
    exclusions). `-PgraaljsIsolated=false` restores jar-in-jar on both loaders. Verified: `assemble`, the POMs, the jar
    layout, `:fabric:runGametestGraal` (dev, `-Dcc-rhino.graaljs.classpath`); a production Fabric server with the
    extracted jars and a second GraalJS mod are not tested.
  - Size: unchanged, 35.4 MB (Fabric) / 34.9 MB (NeoForge); `icu4j` (18.6 MiB) and `js-language` (28.2 MiB) are most
    of it. Dropping `icu4j` would break `Intl` / `normalize`; not done.
- **Guides** (#51): `doc/guides/performance.md` (servers: loader, JDK, GraalVM version matching, the JIT, flags, the
  limits) and `doc/guides/fast_programs.md` (programs: start cost, memory, crossing between processes, blocking calls
  vs. promises, timers, recursion), with numbers re-measured by `GraalJSStartBenchmark` (`CC_RHINO_BENCHMARK=1`, now
  also `crossing_processes_and_the_host`). Re-measuring found:
  - The benchmark failed silently since 18.4: the ROM's ES imports of `internal/codec`, `internal/pty`,
    `internal/parallel` and `internal/screen` did not resolve, so every module failed to load (fixed with stand-ins).
  - A process starts in ~3 ms bare, but ~42 ms when it requires `path`, `events`, `geometry`, `color`, `util`, `os`,
    `config`, `term`: ES imports are eager on GraalJS, so these pull in a large part of the ROM (18.3: 7–8 ms for 16
    CommonJS modules). For 18.5: a small start path. (Fixed in 18.6b: 7 ms.)
  - **Dynamic `import()` does not share parsed code between contexts** in GraalJS 25.6.5.1 (a harness with a
    4000-function module: ~45 ms per context, against 2–9 ms for a static import or `Context.eval`). `runtime.js`
    `main` starts every program with `import()`; `require(esm)` (`importSync`, a static-import wrapper) is shared.
    For 18.5 (which moves program start to `import()`): start programs through a static-import wrapper. (18.6b: wrong
    cause, it was the number of exports; `import()` shares parsed code.)
  - `emit` converts its arguments for other processes even when none listens (same-process emits cost about as much as
    cross-process ones: 45 µs vs. 65 µs for a small object, 0.6 vs. 0.85 ms for a 1 KiB object).
  - A host call costs ~2 µs (sync) and ~10 µs (awaited `/promises`).

18.6b (branch `claude/18-5-rom-process-257daa`, after 18.5): the open points of the re-measurement. **Decided during the
night run (2026-12-09), reviewed by the user on 2026-12-09** (kept) — each the recommended option:

- **Start time.** `start_time_and_heap_per_process` (8 ROM modules, median, with the coverage agent): 45.8 ms →
  **7.2 ms** (5.5–7 ms with `-PnoCoverage`, new: the agent instruments every class as it loads); bare 2.4–2.9 ms; heap
  ~300 KiB per live process with the modules. Three causes:
  - **What the modules dragged in.** `internal/errors` (imported by nearly every module) imported `util` for its
    messages, and `path` imported `process`, so every process loaded most of the ROM. The errors now `require` the
    inspector when they format a message; `path` uses the global `process`; `util`'s core (`inspect`, `format`,
    `stripVTControlCharacters`, …) moved to `internal/util/inspect`, which `console` and `readline` import (`util`
    re-exports it; its keys are unchanged).
  - **Telling ES modules from CommonJS parsed every ROM file in every process** (a failed CommonJS parse, which GraalJS
    does not cache: ~0.5 ms per module). And every load asked the computer's file system again for each file (exists,
    directory, read; ~0.2 ms per module). **`graal/RomCache`** keeps both per ROM mount, for every process of every
    computer with that mount (`FileSystem.romMount`); the ROM is read-only, and a development ROM directory is a new
    mount per boot.
  - The parse itself was not the problem: holding the modules in the root, GraalJS's own source cache or no sharing at
    all measure the same.
- **`import()` shares parsed code** (new `big_program_start`: a program of 4000 functions starts in 3.9 ms with
  `import()`, 3.6 ms through `require`). The 45 ms of 18.6a came from **4000 exports** required from CommonJS: GraalJS
  resolves each export of a namespace (`import * as ns`, `importSync`'s wrapper) by scanning the others, quadratic in
  their number (4000 exports: 45 ms; ~0 for a ROM module's dozens). `import()` builds it without that cost. Programs
  keep starting with `import()`; the guide warns about thousands of exports.
- **Program start in bash** (new `ProgramStartBenchmark`, `-PnoCoverage`): Rhino 2.5 ms, GraalJS 14–17 ms (ES module
  17 ms, CommonJS 23 ms, nearly empty 14 ms; before the fixes ~25–36 ms with the agent). Where a nearly empty program's
  14 ms go: the parent's spawn 0.5 ms; context 0.4 ms; `runtime.js` 1.4 ms; the launcher's imports (26 files, 215 KiB:
  `globals`, `console` with the inspector, `internal/tty` with streams and keys) 4.3 ms to load and 2.5 ms to evaluate;
  the program 0.5 ms; reporting the end to the parent and its next prompt ~2 ms. Open: a lazier launcher (the inspector
  and keyboard decoding only when used), and fewer crossings for a child's start.
- **Leaner program start (18.6c)**. `ProgramStartBenchmark` now warms up (8 batches of 40 programs) and reports the
  median of 7 batches: the old single batch of 40 was still warming up and varied by a third between runs (its
  14–17 ms were a JVM that had not compiled the interpreter's hot paths yet). Same machine, `-PnoCoverage`, two runs
  each:

  | Program typed into bash | before | after |
  |---|---|---|
  | GraalJS, nearly empty (`e.mjs`) | 7.4–7.7 ms | 5.9–6.3 ms |
  | GraalJS, ES module with `util.defineCommand` + `console.log` (`t.mjs`) | 8.4–8.5 ms | 7.4–7.6 ms |
  | GraalJS, the same as CommonJS (`t.js`) | 9.1–9.5 ms | 8.2–9.7 ms (noise of the first GraalJS case) |
  | Rhino, CommonJS | 1.0 ms | 1.0–1.1 ms |

  What the time is (time stamps per step, a nearly empty program): no waiting between threads; the context and
  `runtime.js` ~1 ms; the launcher ~4 ms; the parent, from the child's end to the next child's start (reaping, the next
  command, `spawn` + `start`), ~2 ms. In the launcher every module costs about the same, ~0.2 ms, whatever its size
  (`inspect`'s 40 KiB like `engine`'s 0.6 KiB): the number of modules counts, not their code. A ROM module imported by
  name is two (its `@builtin` face and the file), a native module one more (its `@native` face). Changes:
  - `internal/tty` loads `parallel` and `async` (Rhino's green threads, `unwrap`) on first use: six modules fewer.
  - The `console` global is lazy like the web globals (`internal/globals`): `console`, the inspector and `callable`
    load when a program first uses `console`.
  - The faces of native modules are kept per computer (`GraalJSMachine.nativeFaces`), the faces of ROM ES modules
    imported by name in the `RomCache` (finding a `"module.exports"` export searched the source in every process), and
    `require.paths` is read from the guest only for a name that is no ROM core module or path.
  - Whether a file of the computer is an ES module (a CommonJS parse, ~0.5 ms) and a CommonJS file's face are kept per
    computer by path and content (`GraalJSMachine.fileFacts`, the 256 most recently used), not per process.

  Left (decided during the night run (2026-12-09), reviewed by the user on 2026-12-09: not done now): the remaining gap to Rhino is mostly
  structural. Truffle runs interpreted on a stock JDK (a GraalVM JDK would compile it); a context per process (~1 ms);
  the per-module cost of GraalJS's loader; the parent's ~2 ms per child. `util` still loads `dom`, `encoding`, `mime`
  and `types` on GraalJS (its lazy re-exports cannot be lazy in an ES module): four modules for every program that
  imports `defineCommand`; a `util/command` entry point would avoid them. Fewer faces would need ROM code to import
  ROM modules by path (`import * as fs from '/rom/lib/fs'`), against the module syntax rule (#49).
- **`emit` copies only for another process**: the host converts the arguments only when a process other than the
  emitter listens (`GraalJSMachine.othersListen`), as on Rhino; an uncloneable value then throws only when it would
  be sent. Same process: a small object 45 → 20 µs, a 1 KiB object 0.6 ms → 7 µs per emit
  (`crossing_processes_and_the_host`; test `GraalJSProcessTest.events_no_other_process_listens_to_are_not_copied`).
- **GraalJS tests failing on CI** (run 48234752790 attempt 1 on Windows, "Failed to shutdown ComputerContext in
  time"; runs 48241699850 and 48244742559 on Linux):
  - The shutdown error hid the real failure: `ensureClosed` in `ComputerBootstrap`'s `finally` threw over the test's
    assertion. Now the teardown only logs after a failed test, and the build prints the message and stack trace of
    failing tests (`exceptionFormat = FULL`; CI keeps no reports).
  - The real failure, in `GraalJSRomTest` and `GraalJSShellTest.services_run_as_processes_of_the_root`: **"Too long
    without yielding"**. The root process loads the ROM in one task (the test's import of every ROM module; the bios and
    the OS's imports), and the root's watchdog (`GraalWatchdog`, the kernel's 7 s soft limit) counts **wall time**
    while it holds the CPU permit. On a cold JVM (everything interpreted, the coverage agent instrumenting each class)
    with CI's parallel test JVMs that went past 7 s. Locally the whole cold `GraalJSRomTest` takes 7.5 s on two pinned
    cores, later runs 0.5–1.5 s; 30 runs in a row never failed.
  - `ComputerThread.stop` never gets its `shutdown` condition signalled when the last worker ends (upstream code), so
    every stop sleeps out its timeout (1 s per `ComputerBootstrap` test). Signalling it made the tests run back to back,
    while the last computer's GraalJS contexts were still being closed, and both tests failed twice in a row on Linux:
    reverted; the 1 s between tests stays for now.
  - **Fixed: the root's boot has its own budget** (decided during the night run (2026-12-09), reviewed by the user on 2026-12-09: kept, plus a
    warm-up). The root's
    work that began before the OS is up (`internal/kernel.endBoot()`, root only, called by the OS's init when it hands
    off to the shells; `Kernel.bootingAt`) may hold the CPU for `GraalWatchdog.BOOT_TIMEOUT` (60 s, then the usual
    1.5 s to the hard abort) instead of 7 s. Without an OS (a test bios) the root boots as long as it runs. The root runs
    only the bios and the OS, so no program gains time. Not chosen: CPU time instead of wall time (virtual threads have
    no reliable CPU clock), warming the shared `Engine` with the ROM at mod start (costs every server start and memory
    for a computer that may never boot). **Added in the review:** `IMachine.Factory.warmUp()`, called by
    `ServerContext` when the server starts: on GraalJS `GraalJSLoader.warmUpInBackground()` loads GraalJS and builds the
    shared `Engine` on a daemon thread and runs a little modern JS in a throwaway context (`GraalEngine.warmUp`; no ROM,
    so it costs no memory per computer); Rhino's factory does nothing. The boot budget stays as the safety net. Child processes keep 7 s: a cold `bash` start is far
    below that. `GraalJSMachineTest.a_slow_module_load_during_the_boot_is_not_cut_short` reproduces it (a module whose
    file takes 600 ms to open, watchdog soft limit 100 ms) and fails without the budget; the tests next to it check
    that work after `endBoot` and the boot itself still have limits.
- **`RomCache` keys by the ROM mount serving a path** (`FileSystem.romMounts()`, an immutable snapshot by location):
  several ROM mounts may lie inside `/rom` (the test API mounts `rom/lib/test`), so caching every `rom/…` path under
  the main ROM's mount could mix up files of different mounts.
- **`require` of an ES module that throws throws**, each time (`a_module_that_throws_fails_each_require_of_it`
  re-enabled). `js.esm-eval-returns-exports` is now off: `importSync`'s wrapper (`import * as ns from …; export { ns };
  ns;`) returns its last expression, and the nested `Context.eval` throws the module's error synchronously. GraalJS
  still throws it once more from the evaluation's rejected promise (a promise job, after the current task's other jobs
  ran); the binding remembers the errors `importSync` threw and `classify` drops that copy (`FailureKind.HANDLED`).
  A graph with top-level await returns its promise: `require` throws `ERR_REQUIRE_ASYNC_MODULE`, as in Node (it used
  to return a namespace whose bindings could still be unset); the module still finishes evaluating, so a later
  `import()` gets it (test `require_of_a_module_with_top_level_await_throws`). Edge: GraalJS rethrows only the last
  error of a job queue drain, so a dropped copy can hide an earlier job's error (only module evaluations throw from
  jobs; the runtime catches everything else).

- [x] Resource limits mapped onto GraalJS options (some are experimental) and `CoreConfig` (above).
- [x] Size and publishing (found in the 18.2 review): the mod jars grew to ~34 MB (Forge / Fabric) for the 12 GraalJS
  jars (67 MiB uncompressed). The published `:core` POM pulled GraalJS (`implementation(polyglot)` + `runtimeOnly`
  of the bundle) into every addon that depends on it; on Fabric the jars were on the class path, where another mod
  bundling Truffle / GraalJS of a different version clashes. Decided above: bundled, `compileOnly` in `:core`, the
  isolating loader on both loaders.
- [x] Re-baseline the engine tests, `JSSandboxTest`, the TS stdio suites and the gametests (18.6b): `:core:test` 938
  tests (8 skipped: benchmarks and the Windows / disabled ones), `runGametest` 145 on NeoForge and Fabric,
  `runGametestGraal` on both. Benchmarks re-measured (`GraalJSStartBenchmark`, `ProgramStartBenchmark` on the real
  bios and ROM in the terminal harness). Not done: a measurement in a running game server with many computers.
- [x] A performance guide (loader, JDK, GraalVM version matching); part of #51. Plus one for program authors.
- [x] AGENTS.md, JS_API_REDESIGN.md and the man pages describe the process model (18.5).
- What remains of 18.6: a measurement on a real server (many computers, the JIT on a GraalVM); the structural part of
  a program's start on GraalJS (6–8 ms in bash vs. Rhino's 1 ms, see 18.6c); a production Fabric server with the
  extracted jars next to a second GraalJS mod (untested).

#### Engine per computer (2026-12-09, for comparing the engines before 18.7)

The user wants to compare Rhino and GraalJS side by side in one world, so the engine is chosen per computer (decided
with the user: a server command and a program on the computer):

- The server's default: `default_engine` in `cc_rhino-server.toml` (`execution`, `rhino` or `graaljs`, world restart);
  `-Dcc-rhino.engine` overrides it (the dev runs, the GraalJS gametests). `ServerContext.machineFactory` is only set
  by tests.
- A computer's choice: `<world>/cc_rhino/computers.json` (`ComputerSettings`, the server's general per-computer
  settings, `{ "<id>": { "engine": "graaljs" } }`; decided by the user: later also the Phase 20 boot target and the
  persistent `/dev` names; no entry: the default; moving device ids and dropping `ids.json` is #89), read at every
  boot through `ComputerEnvironment.engine()` (`ServerComputer` → `ServerContext.computerSettings()`).
  `ComputerExecutor.chooseFactory` picks the factory at `turnOn`, so the bios, the ROM build (`js` / `js-graal`) and the
  machine follow the choice from the next boot on; `IMachine.Factory.name()` names the engine.
- `/ccrhino engine <computers>` shows the engine each runs on and the one it chose; `/ccrhino engine <computers>
  rhino|graaljs|default` chooses (permission `engine`, owner op).
- On the computer: `system.getEngine()` (`{ running, selected, serverDefault }`) and `system.setEngine(engine)`
  (`'rhino' | 'graaljs' | 'default' | null`); the program `engine [rhino|graaljs|default] [-r]` (`-r` reboots).
- Choosing GraalJS warms it up at once (`Factory.warmUp`, once per server); the server also warms up every engine a
  computer of the world chose when it starts.
- Tests: `EngineChoiceTest` (the harness computer boots Rhino, switches to GraalJS and back with `engine … -r`),
  `ComputerSettingsTest`.
- **Since 18.7b** GraalJS is the only value: a stored or configured `rhino` boots GraalJS with a warning, and choosing
  it is refused (see 18.7b).

### 18.7 — Rhino leaves
- [x] **18.7a — the tests run on GraalJS.**
  - **Mechanism:** `ComputerBootstrap.ENGINE`, system property `cc-rhino.test-engine`, default `graaljs`;
    `-PtestEngine=rhino` switches back until 18.7c.
    - `ComputerBootstrap.run` imports `/test.js` in the root process of a GraalJS computer over GraalJS's ROM.
      `fixtures()` is `ts-fixtures-graal`.
    - `TerminalHarness.boot` boots the real GraalJS bios, OS and bash.
    - Gametests: `runGametestGraal` runs the whole suite, tags `common,graaljs`. `ManagedComputers` picks the engine
      from `-Dcc-rhino.engine`, and `startup.ts` imports the test program.
    - Engine tests: `@ParameterizedClass` over both engines (`JSMachineBuilder.build(engine)`).
  - **Suites now on GraalJS:**
    - `StdioLibraryTest` with every `stdio/*.ts` suite.
    - Terminal suites: `StdioShellTest`, `StdioShellLanguageTest`, `StdioTerminalTest`, `StdioCoreutilsTest`,
      `StdioGamesTest`, `StdioAudioTest`, `StdioReplTest`.
    - `WebGlobalsHttpTest`, `ComputerTest` and the API tests that boot a computer.
    - Engine tests, partly: the engine-neutral cases of `JSFsAPITest`, `JSTimersTest`, `JSEventEmitTest` and
      `JSPromisesTest`.
    - Every gametest.
  - **Test programs:**
    - They use top-level `await` and the `/promises` forms: `rednet/promises`, `audio/promises`,
      `service/promises`, `system/promises.sleep`.
    - On Rhino `babel-preset-rhino`'s `top-level-await.mjs` turns a top-level `await` into
      `require("async").unwrap(…)`.
    - The stdio tests run as the root process. A program they start that needs the root (the service manager, the
      echo service) is awaited with the async `spawn`, not `spawnSync`. The same holds for the gametest
      `net_test.repeater.r`, which runs `systemctl`.
    - `turtle_test.move_task_complete` / `move_dispatches_events` check that other work runs during a move: they
      await `turtle/promises`.
    - Inline JS in Java tests that uses a top-level `await` (`CodecAPITest`, `PeripheralAPITest`, `PtyAPITest`)
      cannot run on Rhino: `ComputerBootstrap.assumeTopLevelAwait()` skips it with `-PtestEngine=rhino`.
  - **Gaps fixed:**
    - **TTY input:** `pipe_data` of a TTY carries the TTY id. The GraalJS machine decides at arrival which processes
      may read it (`Kernel.acceptsInput`). Before, bash handled input queued for its foreground job once the job ended.
    - **Background jobs:** a subshell's jobs inherit `background` (`shell.ts`). Before, `a && b &` took the terminal
      and turned off the shared stdin flow.
      - A job keeps its `background` once the kernel forgot it.
      - `kernel.isBackground` is `undefined` for an unknown pid.
    - **Stopping:**
      - `SIGSTOP` to oneself parks the process at once (`holdIfStopped` yields).
      - A background pager parks between its stop and its continue.
    - **Cancellation:** a cancelled context seen through a host call's exception is `CANCELLED`, not an internal
      error. Before, a broken pipe printed "Internal error in native method".
    - **Native events:** the core events are registered on GraalJS as well (`GraalJSBinding`). Before,
      `system.emit('timer')` was allowed there. The `ERR_RESERVED_EVENT` message is now the same on both engines.
    - **Lost events on a busy GraalJS computer:** the machine handled one queued event per slice, and a slice lasts as
      long as its processes work. A root waiting in `spawnSync` for pipelines let `process_start` / `process_end` /
      `pipe_data` events pile up until the computer's queue (256) dropped them. A pipe's EOF was then lost, and the
      pipeline hung after about 90 programs.
      - Now `MachineEnvironment.events` gives the machine the queue. Every slice first routes the waiting events of
        the process machinery (`process_start` / `process_end`, ticks, `pipe_drain`, `pipe_data` of a pipe), and it
        ends early once new ones wait.
      - A TTY's input and everything behind it stay queued: whom input reaches depends on what the processes did
        before (the foreground group).
      - 300 pipelines in a row run in 12 s.
    - **A stopped GraalJS process that gets SIGTERM** is woken, as on Linux. The signal is spent once its `'exit'`
      listeners start, so a blocking call in them (`system.sleep`) waits as on Rhino. Before, the listener either
      hung forever (the process stayed stopped) or was cut off at once.
    - `internal/kernel.foreground` / `pgid` return `undefined` on GraalJS too, not `null`.
    - **A tick storm on a GraalJS computer whose process blocks:** the tasks a parked process queues (listeners,
      immediates) counted as work, so every slice asked for the next tick at once. The computer was never idle,
      and the gametest server, which ticks only once every computer is idle, hung.
      - Now a parked process has work only once its call can return, or a signal it catches ends the wait.
      - The `runGametest*` tasks also fail after 20 minutes instead of hanging (a whole run takes a few minutes).
    - The GraalJS machine asks for at most one `cc:js-tick` until it runs again, as Rhino's does: the computer's
      queue is bounded (256), and an event it drops, such as a TTY's `pipe_data`, is never acknowledged, so the pipe
      waits forever.
    - A background job ended by a signal is reported by the shell at its next prompt (`[1]+ Terminated`), not on the
      TTY by its parent at once, which on GraalJS landed after the prompt.
    - `TerminalHarness` adds the machine state to a timeout (queue, the kernel's TTYs and processes, the GraalJS
      processes, the input pipe), for failures seen only on CI.
    - Optional chaining into an index, `a?.b[c]` with `a` undefined, throws on Rhino (the chain does not short-circuit).
      `config`'s change listener avoids it.
    - **Structured clones between GraalJS processes** keep cycles and a nested `null` (`GraalValues.CLONED_NULL`). Before, a
      property holding `null` was dropped, so `systemctl list` printed `undefined` for a stopped unit's pid.
    - **`fs` callback forms** (`fs.readFile(path, cb)` & co.) are built on the promise forms on GraalJS. The native
      callback variants need Rhino's scheduler.
    - **Library fixes:**
      - `util.inspect` and `console.trace` drop the header line of a V8-style stack.
      - `kernel.info` of an unknown pid is `undefined`.
      - `/dev` names resolve in every process (`internal/devices.infoOf` reads `/dev` when the registry is not in
        this process).
      - A `config` change from a process without the schema gets the local defaults.
      - `config list <name>.` shows stored values of a configuration the process has no schema for
        (`config.rawKeys`).
      - The `js` REPL's Ctrl+C ends the children its input started.
    - **Test bios:** the GraalJS test bios ends the boot (`endBoot`) and imports the test on the next tick. A runaway
      test gets the normal watchdog budget, not the boot's.
    - **Tests that waited a fixed number of ticks** for another process now wait for the condition (`prelude.until`).
      A new process needs longer without a JIT. Affected: the cloned events in `kernel.ts`, `processEnd` in
      `processes.ts`, the restarted service in `services.ts`, and paint's status line in `StdioGamesTest`.
  - **Decided in 18.7a, to review:**
    - The sync wrappers built on `async.unwrap` throw `ERR_RHINO_ONLY` on GraalJS: `rednet.*`, `audio.*`, readline's
      `question()` without a callback. ROM programs and tests use the promise forms.
    - A blocking timer callback or REPL input blocks its whole process. On GraalJS, Ctrl+C in the REPL only cuts off
      pending promises and children.
    - Owner-dead hooks of `internal/loop.handle` run in the dying process on GraalJS, and not after `SIGKILL`.
    - `kernel.info` on GraalJS is a plain copy, not frozen.
    - The foreground of TTY input is decided when the input arrives. A process that turns foreground later does not
      get input that was queued before.
    - On GraalJS a process knows only the `config` schemas it defined. Other configurations are reached through the
      raw functions, and `config list <prefix>` shows their stored values without defaults.
    - Unlabelled gametest computers on GraalJS boot the real bios.
    - A namespace import of a one-object module (`import * as p from 'process'`, `console`, `events`) holds only
      `default` on GraalJS: its builtin face cannot list the object's keys statically. Use the default import.
    - Native argument errors on GraalJS do not name the function (`bad argument #1 (…)`). Rhino's say
      `system.startTimer: …`.
  - **Gaps left:**
    - No green threads or blocking unwrap on GraalJS (by design). Their tests stay Rhino-only.
    - `fireNow` (Java delivering an event synchronously inside the machine) exists only on Rhino.
    - A structured clone between GraalJS processes goes through Java tables: cycles and `null` survive, but a `Date`,
      `Map`, `Set` or class instance arrives as a plain object. Phase 19's neutral value model is the place to fix it.
      On Rhino the ROM's `structuredClone` keeps them.
    - Unhandled rejections in the root process fail the process on GraalJS, as in Node. On Rhino they go to the
      `unhandled_rejection` event.
  - **Rhino-only, delete in 18.7c:**
    - Whole classes: `JSRhinoFeatureTest`, `JSParallelTest`, `JSTypeScriptAsyncTest`, `JSAbortTest`,
      `JSSafePointTest`, `JSEventLoopTimingTest`, `JSKernelModuleTest`, `JSMachineTest`, `JSSandboxTest` (GraalJS has
      `GraalJSSandboxTest`), and the Rhino side of `GraalJSRomTest`.
    - Cases marked `rhinoOnly()` in the parameterised classes:
      - `JSEventEmitTest`: threads, #38 and `fireNow`.
      - `JSFsAPITest`: the native callback variants.
      - `JSPromisesTest`: `unwrap`, `parallel`, #38, `tslib`, unhandled rejections of the root.
      - `JSTimersTest`: threads, `waitIdle`, stopped contexts.
    - The `RHINO` branches of `kernel.ts`, `encoding.ts`, `interop.ts`, `readline.ts`, `turtle_test.move_promises` and
      `turtle_test.terminate_command`, and `StdioReplTest`'s Rhino inputs.
    - `ComputerBootstrap.runRhino`, `TEST_BIOS` and the `-PtestEngine` switch.
- [x] **18.7b — GraalJS is the only engine for users and the ROM.** Rhino's Java code and build stay (18.7c, 18.7d).
  - **Default engine:** `MachineEngines.DEFAULT` and `NAMES` are `graaljs` only; `default_engine`, the run
    configurations, the gametests and the core tests use it.
    - A `rhino` in `computers.json`, `default_engine` or `-Dcc-rhino.engine` logs a warning and boots GraalJS
      (`MachineEngines.byName`, `ComputerSettings`). An unknown name logs an error and boots GraalJS.
    - `system.setEngine('rhino')`, `engine rhino` and `/ccrhino engine … rhino` are refused; `getEngine` reports a
      stored `rhino` as `graaljs`.
    - Tests reach Rhino only through `MachineEngines.rhinoForTests()` (`ComputerBootstrap.runRhino`, `-PtestEngine=rhino`).
    - User projects compiled with `compile-ts.mjs` default to `graaljs`; a tsconfig with `graaljsOutDir` keeps Rhino's
      build in `outDir` (the ROM and the fixtures, until 18.7d).
  - **The ROM has no engine branches:** `internal/engine` is gone, and with it every Rhino path:
    - `internal/tty` (the job body on a thread, `waitForJob`, `supervise`, the `kernel.onSignal` / `onStateChange`
      hooks, `infoOf`, `signalOf`), `child_process` (`waitCollected`), `internal/services` (the Rhino manager thread,
      `boot`, `request`, `call`), `internal/repl` and `js` (the Rhino evaluator), `internal/rednet` (state per job
      context), `globals` (`setCloner`), `pager`, `startup.ts` of the gametests.
    - `parallel` and `parallel/promises` are removed (module, types, man page, `ROM_CORE_MODULES`, the GraalJS
      stand-ins in `runtime.js` and `GraalJSBinding.ENGINE_MODULES`).
    - `async` keeps only `run`; `unwrap` is gone.
    - The sync `rednet.send` / `broadcast` / `receive` / `lookup` and `gps.locate` are removed: use
      `rednet/promises` / `gps/promises`. `rednet` keeps `host`, `unhost`, `on`, `off`.
    - `audio.playNote` / `playSound` / `stop` call the speakers directly (`peripheral.call`; the speaker methods
      return at once), sharing `noteCall` / `soundCall` / `speakersOf` / `firstFailure` with `audio/promises`.
    - readline's `question()` without a callback blocks through `questionSync` (as on GraalJS before).
    - The `fs` callback forms are built on the promise forms only.
  - **Tests:** `GraalJSRomTest` checks GraalJS's build alone (Rhino's no longer boots); `EngineChoiceTest` checks that
    only `graaljs` / `default` can be chosen and that a computer that chose Rhino boots GraalJS; `ComputerSettingsTest`
    reads a stored `rhino` as no choice. `runGametestGraal` is folded into `runGametest` (`GraalJS_Test` is tag
    `common`), and CI drops its separate step.
  - **`-PtestEngine=rhino` no longer works for anything that boots the ROM:** Rhino's build of the ROM fails in its
    first module (`internal/tty` calls `internal/kernel.pid()`, which Rhino's `JSKernelModule` lacks), so
    `StdioLibraryTest`, `WebGlobalsHttpTest`, every `TerminalHarness` suite (`Stdio*Test`, `GraalJSShellTest`) and
    `EngineChoiceTest` fail on Rhino. The engine tests (`JSMachineBuilder`, no ROM) still run on both engines.
  - **Decided in 18.7b, to review:**
    - `/ccrhino engine`, the `engine` program and `system.getEngine` / `setEngine` stay, with the one value `graaljs`
      plus `default`; 19.6 retires them in favour of `os`.
    - A stored or configured `rhino` is a warning and GraalJS, not an error: worlds from before 18.7b keep booting.
    - `parallel` is removed rather than emulated: GraalJS has a process per program, and `Promise.all` covers what
      programs used it for.
    - The sync `rednet` / `gps` wrappers are removed rather than built on a blocking receive: they waited for modem
      events, which a blocked GraalJS process cannot see. Node-style callback forms (as `dns.lookup`) could follow if
      wanted.
    - `audio`'s sync forms stay, as direct speaker calls.
    - `os.arch()` still returns `'rhino'` (the mod's name, not the engine).
    - The `.d.ts` of `internal/kernel` / `internal/loop` lost their Rhino-only members (`attach`, `onSignal`,
      `onStateChange`, `setCloner`, `engine`, `waitIdle`, …); their Java stays until 18.7c.
  - **For 18.7c (Rhino's Java side):** `MachineEngines.rhinoForTests` and `RHINO_ROM`, `ComputerBootstrap.runRhino`,
    `TEST_BIOS` and the `-PtestEngine` switch; `JSParallel` / `JSTaskGroup` and the `internal/parallel` registration;
    `JSKernelModule` (`attach`, `onSignal`, `onStateChange`, `setCloner`, `signalOf`) and `GraalKernelModule.engine()`;
    `internal/loop`'s Rhino members (`waitIdle`, `setContext`, `exitContext`, `failContext`, `stopContext`,
    `continueContext`, `postRoot`, `handleSignals`); `IMachine.Factory` defaults naming Rhino; the Rhino-only test
    classes listed under 18.7a.
  - **For 18.7d (Rhino's build):** `babel-preset-rhino`'s top-level `await` → `require("async").unwrap(…)` now fails
    at run time (the ROM's `async` has no `unwrap`); `internal/repl` builds `AsyncFunction` / `import()` with `eval`
    and `internal/tty.runChild` imports through `internal/process.importModule` only because the ROM is still compiled
    for Rhino; the "exports object on Rhino" / lazy re-export comments in `path`, `peripheral`, `service`, `rednet`,
    `system`, `dns`, `util`, `readline`, `timers`; `JSModules` still lists `async` as a ROM core module (fine: it has
    `run`).
- [x] **18.7c — Rhino's Java side is gone** (the Rhino machine, the continuation code, the Rhino fork dependency and
  the `rhinoGit` build setting).
  - **Removed (main):** `JSMachine` (with its context factory), `RhinoProcess`, `EventLoop`, `Waiter`, `Strand`,
    `JSMethodBridge`, `JSCallShim`, `JSScheduler`, `JSThread`, `JSParallel`, `JSTaskGroup` (`internal/parallel`),
    `JSKernelModule`, `JSLoopModule`, `JSTimers`, `JSRequire`, `JSValues`, `JSArguments`, `JSObjects`, `JSErrors`,
    `JSAbort`, `JSAPIBuilder`, `JSPromises` (Rhino's `tslib` and `internal/async`), `JSEventEmitter` (`fireNow`),
    `JSBabelHelpers` and `core/apis/EventsAPI`. About 8,800 lines of Java.
    - `MachineEngines.rhinoForTests` and `RHINO_ROM`; `IMachine.Factory`'s defaults name GraalJS. `RHINO` stays as
      the removed engine's name: a stored or configured `rhino` still boots GraalJS with a warning (18.7b).
    - `GraalKernelModule`'s `engine()`; `Kernel.signalsHandled()` (only Rhino asked).
    - The server option `js_max_stack_depth` (Rhino's interpreter frames; GraalJS is bounded by the thread stack):
      `CoreConfig`, `ConfigSpec`, the language entry, the guides.
    - Build: the Rhino dependency (`libs.rhino`, core, the Forge jar-in-jar, the Fabric bundle), `rhinoGit` /
      `rhinoBranch` in `gradle.properties` and the source dependency / `-PrhinoDir` substitution in
      `settings.gradle.kts`, `-PtestEngine` and `cc-rhino.test-engine`. The jars carry GraalJS only.
  - **Kept and moved:** `JSModules` (ROM core modules, hardware gate; used by `GraalJSBinding`), `JSTable` /
    `ArrayTable` (`GraalValues`), `MachineEnvironment` / `MachineResult` / `MachineTimers` / `IMachine`. `IMachine.ownsThreads()`
    stays `false` by default for the test machines (`MockMachine`, `KotlinMachine`), which run on the caller's thread.
    - `internal/events` is typed by hand (`types/internal_events.d.ts`, `EventsAPI` / `EventsAPIPromises`): its
      generated declaration came from Rhino's `EventsAPI`. On GraalJS only `emit` of `internal/events/promises`
      returns a promise.
    - `types/tslib.d.ts` is gone (no engine has a `tslib` module any more).
  - **`FSAPI`'s native callback variants** (`readFile(path, cb)` & co.) needed Rhino's scheduler. They stay as
    declarations, because the binding derives `fs/promises` from the `fooSync` + `foo` pairs and the ROM's `fs` takes
    the callback forms' types from them, and throw `ERR_METHOD_NOT_IMPLEMENTED` ("use the callback form of
    require('fs')"). The ROM's `fs` builds the callback forms on the promise forms (18.7a). 19.3b removes the pairs.
  - **Tests:**
    - Deleted: `JSRhinoFeatureTest`, `JSParallelTest`, `JSTypeScriptAsyncTest` (and its fixtures `async.ts`,
      `async-generators.ts`), `JSAbortTest`, `JSSafePointTest`, `JSEventLoopTimingTest`, `JSKernelModuleTest`,
      `JSMachineTest`, `JSSandboxTest` (its `BIOS_GLOBALS` moved to `GraalJSSandboxTest`).
    - The `rhinoOnly()` cases of `JSEventEmitTest`, `JSFsAPITest`, `JSPromisesTest` and `JSTimersTest` are deleted.
      The parameterised engine tests run on GraalJS alone (`JSMachineBuilder.build()` builds a `GraalJSMachine`);
      their Rhino branches are gone (`JSResourceLimitTest`, `JSRequireTest`, `JSConcurrentEventTest`).
    - `ComputerBootstrap`: `ENGINE`, `TEST_BIOS`, `runRhino` and `assumeTopLevelAwait` are gone; `StdioReplTest`
      and `StdioShellTest` lost their Rhino inputs.
    - The `RHINO` branches of the TS test programs had already left with 18.7b.
  - **Decided in 18.7c, to review:**
    - `FSAPI`'s callback variants throw instead of being removed (see above): removing them changes the binding's
      naming rule, the doclet and the `fs` types, which is 19.3b's design.
    - `js_max_stack_depth` is removed rather than kept as an inert option; an existing config file keeps the key,
      which the config loader ignores.
    - The core-api's "may block" markers (`IFunction.nonYielding`, `IDynamicObject.isNonYielding`,
      `NamedMethod.nonYielding`) stay: public API for addons, and Phase 19's declared signatures decide what replaces
      them.
  - **Left for 18.7d (Rhino's build):** besides the list below: the `ts-fixtures` (Rhino) copy in
    `processTestResources`, the `features/` fixtures' Rhino comments, `GraalJSBinding`'s `babel-helpers` (for
    CommonJS compiled for Rhino) and `:core:generateBabelHelpers` once nothing compiled for Rhino remains.
  - **Left for 18.7e (docs and cleanup):** the "as on Rhino" comparisons in `engine/graal` and `runtime.js`
    (`GraalEngine`, `GraalValues`, `GraalProcess`, `GraalJSMachine`, `GraalJSBinding`, `GraalKernelModule`);
    `GraalJSLoader.createWithOwnBios` with `GraalJSMachine.withOwnBios` and `graal/bios.js`, unused since 18.5; the
    `JS*Test` class names of the engine tests; `benchmarks/graaljs` (a standalone build that still builds Rhino for
    the engine comparison, `RhinoEngine`, `INVENTORY.md`); the rest of `AGENTS.md` (the TypeScript build's Rhino
    parts go with 18.7d).
- [x] **18.7d — Rhino's TypeScript build is gone** (the second half of 18.4's two builds).
  - **Removed:** `babel-preset-rhino` (with `modules.mjs`, `top-level-await.mjs`, `parameter-holes.mjs`,
    `external-helpers.mjs`, `helpers.mjs`, `build-helpers.mjs`), `:core:generateBabelHelpers` and the native
    `babel-helpers` module (`GraalJSBinding`, `GraalJSMachine.BABEL_HELPERS`), the Babel plugins only that preset used
    (`package.json`), `ExecToDir.extraOutput`, and the `internal/process.importModule` stand-in for `import()`.
    (`JSRhinoFeatureTest` and the Rhino side of `GraalJSRomTest` had already left in 18.7c / 18.7b.)
  - **One build, plain names (decided by the user):** GraalJS's build took over the names of Rhino's: the ROM
    `build/generated/js` → jar `data/cc_rhino/js/` (`MachineEngines.ROM_DIRECTORY`, was `GRAALJS_ROM` = `js-graal`),
    the engine fixtures `testJs` → test resources `ts-fixtures/`, the gametest programs `testModJs`. The `-graal`
    outputs are gone. `-Dcc-rhino.rom-dir` still names `projects/core/build/generated`, whose `js/` holds the build;
    `IMachine.Factory.romDirectory()` stays (Phase 19's languages may want their own).
  - **`compile-ts.mjs`:** one Babel worker, `babel-preset-graaljs` only, output in `outDir`. `ccRhino.engine` and
    `ccRhino.graaljsOutDir` are gone; decided by the user: `engine: "graaljs"` is accepted silently, `engine: "rhino"`
    and `graaljsOutDir` fail the build with a message saying Rhino's build was removed.
  - **ROM:** `internal/tty.runChild` imports the program with `import()` (a computer path without a leading slash gets
    one), and so does the gametests' `startup.ts`; `internal/repl` builds `AsyncFunction` and its `import` without
    `eval`. The comments about Rhino's build (exports objects, lazy re-exports, the catch binding
    Babel's lowering lost in `wget` / `curl` / `gps`, CommonJS in `internal/shell/metadata`) are gone, and so are the
    Rhino notes of the `features/` fixtures.
  - **Tests:** `JSRequireTest.programs_cannot_patch_the_helpers_rom_code_uses` and the `babel-helpers` checks of
    `JSRequireTest`, `GraalJSModulesTest` and `stdio/modules.ts` are deleted; the `__esModule` getter test now uses a
    module with Babel's interop helper inlined, as `babel-preset-graaljs` compiles CommonJS.
  - **Verified:** `:core:test` (763, 7 skipped benchmarks), `:common:test` (78), `assemble` (the jars carry
    `data/cc_rhino/js/` only), `runGametest` 163/163 on Fabric and Forge.
  - **Decided by the user:** CommonJS that a user compiled for Rhino before 18.7b (`require("babel-helpers")`) no
    longer loads; there was no release, so no users had any.
  - **Left for 18.7e:** the Rhino comparisons that are about the engine, not the build: `os.arch()` returns
    `'rhino'`, "Rhino has no Intl" (`system`), Proxy detection / promise states (`util`, `internal/util/inspect`,
    `internal/util/types`), `console.trace`'s stack, `web.d.ts`'s "the runtime has (Rhino)", `stdio/modules.ts`'s
    native error regex and `stdio/repl.ts`'s import note; `wget` / `curl` / `gps` could use `try` / `catch` around
    `await` again; the older Phase 18 sections that describe the two builds (history).
- [ ] Close #38, #39, #40 and #14.

Accept:
- All ROM programs and gametests work on GraalJS on NeoForge and Fabric.
- Killing / stopping a process is reliable, and a runaway process does not end the computer.
- Heap and tick numbers are at least as good as today's on a stock JDK.
- The JIT works on a matching GraalVM.

---

## Phase 19 — Language-neutral runtime: pluggable languages, replaceable main language

Requested by the user on 2026-12-08. Builds on Phase 18 and starts after it. The constraints below already apply to
the 18.2 fixes and to 18.3 / 18.5 (see "Already in Phase 18"). Sharpened on 2026-12-09 against the code after 18.7, with
the user's decisions: see "Decisions (2026-12-09)", "State after 18.7" and "Order, parallelism, size" below the
layers.

**Scope (decided by the user, 2026-12-08): only one language is implemented, JavaScript on GraalJS.** Phase 19 cuts
the architecture so that more languages can follow, but builds no second runtime, binding or type backend. The
acceptance criterion below is a design rule that the architecture test (19.1) and the structure of the conformance
suite (19.8) check. Phase 20 then adds the second language (Lua on Cobalt).

Linked with **#82** (declared, auto-validated arguments for `@ScriptFunction`): #82 becomes part of layer 4. Its
declared signatures, overloads, constraints and error structure are written against the neutral value model, not
against JS.

**Goal.**
- More languages can be added as plug-ins.
- Even the main language can be replaced: the language of the OS, the shell and the system programs.
- No layer below the language binding knows a concrete language.

**Acceptance.** Adding a language means only these five things; the kernel, the host, the native APIs and the shell
stay unchanged:
- the runtime contract;
- the binding;
- a type output backend;
- an entry in the registry;
- a green conformance suite.

### Layers and contracts

1. **Kernel** (language-free). It owns:
   - the process table, groups, sessions, signals and the foreground per TTY;
   - pipes and event delivery;
   - the CPU budget and the watchdog.

   It knows only processes and runtimes, never a language. *Today (after 18.7):* `core.kernel` imports no polyglot
   type, but still the machine interfaces of `core.engine`, and its Javadoc speaks of JS. `internal/kernel` is one
   module (`GraalKernelModule`), on raw `IArguments`. Cross-process copies go through plain Java values
   (`GraalValues`); Rhino's `setCloner` hook leaves with 18.7.
2. **Runtime contract** (one implementation per language). It can:
   - start a process;
   - deliver a signal;
   - stop / continue, interrupt and hard-end it;
   - report the exit code;
   - apply resource limits.

   The kernel talks only through it. *Today:* `ProcessRuntime` has `terminate`, `stop` / `resume`, `signal`,
   `interrupt` and `close`. Missing: start (today the ROM's `internal/tty` names the JS launcher `/rom/os/process.js`
   and passes its stream descriptors in JS-shaped `data`), the exit code report (today `exit(pid)` from the ROM) and
   limits (today GraalJS context options).
3. **Shared engine host** (language-neutral). It holds:
   - a thread per process, and parking in blocking calls;
   - the CPU permit, the watchdog and the heap guard;
   - isolated loading of the engine, and the startup diagnostic.

   All runtimes on the same engine platform share it (on Truffle: GraalJS, GraalPy, …). *Today:* these parts sit in
   `engine/graal` next to the JS-specific code, already as classes of their own (18.2): see "State after 18.7".
4. **Native API description** (today's `@ScriptFunction`), language-neutral:
   - **A neutral value model:** absent, boolean, integer, float, text, bytes, list, map / record, callable function,
     and a handle with methods and properties.
   - **Semantics instead of language terms.** "null means absent" instead of a language's own variant;
     `undefinedIfNull` goes. Optional parameters and options records (`@cc-r.options`) stay.
   - **One definition for sync and async.** Each binding derives its own async form. Today the `/promises` modules
     are already derived, but `foo` / `fooSync` / callback pairs are written by hand (#82).
   - **Errors as a neutral structure:** message, code and extra fields. Internal class names and messages never get
     out.
   - **Names:** one canonical name. The binding maps it onto its language's convention, with an optional override per
     language.
   - **Events:** neutral records, as today (`@Event`).
5. **Language binding** (the only new thing per language):
   - It translates values between the neutral model and the language, both ways, always on the process's thread.
   - It wraps host functions as native functions of the language.
   - It maps errors and names, and creates the language's async form.
   - The helper code that has to run in the guest stays minimal and is protected against mutated built-ins.
6. **Program resolution.** A registry maps a program to a runtime:
   - by a header line (like a shebang), a file extension or an explicit registration;
   - the shell and `child_process` stay language-free;
   - the kernel decides which runtime a program gets, through the registry.
7. **Process boundary:**
   - Only values of the neutral model cross between processes, always copied, never shared.
   - Pipes carry bytes, events carry neutral records, exit codes are numbers.
   - So processes of different languages are fully interoperable (pipelines, signals, job control).
8. **Replaceable OS and main language:**
   - The boot chain is firmware → init → services → shell. Each link is just a program started through the registry.
   - Which language init and the system programs use is configuration, not architecture.
   - The standard library exists once per language, as a thin layer over the same native APIs.
   - *Today:* `ComputerExecutor` loads `bios.js` directly, and the JS bios holds the boot menu. Decided: a Java
     firmware with the menu (D8), the boot target as configuration (D6).
9. **Types and docs:**
   - The generator works on a neutral type model derived from the API description.
   - Each language has an output backend for type stubs and docs.
   - Language-specific type information is only an optional override per backend. Today's `@cc-r.*` tags become
     overrides of the TypeScript backend.
10. **Security and tests:**
    - Every runtime meets the same sandbox requirements: no access to host classes, no leaks of internals, limits,
      watchdog, heap guard.
    - A conformance suite is parametrised over all runtimes, with the same cases for:
      - value translation and errors;
      - blocking / async and signals;
      - escape attempts.
    - A new language counts as done only when it passes the suite.

**Namespaces.** Each language lives in a namespace of its own, starting with JS:
- **Java:**
  - The runtime, the binding and the type backend of a language are in `<root>.lang.<language>` (`lang.js` for
    GraalJS; `<root>` is the package root after the rename in 19.0a, today `dev.averagewebdev.ccrhino`).
  - Language-neutral code is never placed there and never imports it.
  - The registry finds a runtime through a provider (`ServiceLoader`), not by naming its class.
  - No language imports another one.
- **Resources:** a language's guest helpers (today `runtime.js`) are under `lang/<language>/` next to its Java
  package; its ROM is in the mod's data under `lang/<language>/` (see the ROM below).
- **ROM (decided 2026-12-09, D5):** every language has a directory of its own, also the main one:
  `/rom/lang/<id>/` with `lib/` (its standard library, on its module path), `bin/` (its programs, on `PATH`),
  `os/` (the OS written in it, if any) and `games/`. Language-free data stays directly under `/rom`: the programs' man
  pages, `motd.txt`, the service units in `/rom/services`. `PATH` lists the `bin` directories of every language;
  the registry still decides the runtime per file, so a program's directory does not decide its language.
- **Types and docs:** each backend writes into a directory of its own (`build/types/<language>`).
- **Configuration and the registry:** a language is named by its id (`js`), and its own settings are under that id.
- **Tests:** a language's binding tests are in its namespace. The conformance cases are shared.

### Already in Phase 18

The rules the Phase 18 steps followed (written 2026-12-08). What they left behind is checked in "State after 18.7"
below.

- **18.2 (the review fixes)** do not build anything new here, but must not add new language dependencies:
  - The kernel talks to a process only through `ProcessRuntime`. `core.kernel` gets no polyglot or JS types and no
    JS-specific hooks.
  - Language-neutral host parts are separate classes from the JS binding: the virtual thread and loop, parking,
    permit, watchdog, heap guard, loader and diagnostic go one way; `GraalValues`, `GraalBridge` and `runtime.js` the
    other. Then 19.2 is a move, not a rewrite.
  - Arguments are converted from guest values into plain Java values on the process's thread, before a main-thread
    call. No polyglot `Value` reaches another thread.
  - Errors have one mapping point: `Throwable` → message, code and fields → the language's error.
  - Values between processes (events, `system.emit`, modem payloads) are copied as plain values. Functions are
    refused, and no `Value` of another context is handed on.
  - `runtime.js` stays minimal and does not use built-ins that a program can replace.
  - No new JS-specific flags on `@ScriptFunction`.
- **18.3:** the module loader sits inside the JS binding. Program resolution (which runtime) is the registry's job.
- **18.5:** ROM process code calls the kernel through one `internal/kernel` description, not one per engine.

### Decisions (2026-12-09)

Planned in the session of 2026-12-09, against `phase18` as it will be after 18.7 (Rhino gone). Asked and answered
by the user:

- **D1 — Rename first.** The mod gets its engine-neutral name *before* 19.1, as step 19.0a, so that Phase 19 moves
  each file only once, into its final package. The user picks the name before 19.0a starts (proposals were made on
  2026-12-09).
- **D2 — Value model: hybrid.** Java authors keep writing records, `Map`, `List`, `String`, … (typed parameters as
  today). At the boundary `ScriptValue.from(…)` turns them **once** into a sealed, immutable `ScriptValue` hierarchy
  (`Absent`, `Bool`, `Int`, `Float`, `Text`, `Bytes`, `ListValue`, `MapValue`, `Callable`, `Handle`). Bindings, the
  process boundary, events and the conformance suite only see `ScriptValue`. Where an API takes *any* value
  (`emit`, modem payloads, `peripheral.call`) it receives a `ScriptValue`.
- **D3 — Sync / async: one Java definition.** Java defines each operation once, under its canonical name
  (`readFile`). The JS binding derives the promise form (`fs/promises`) by itself, as today. Node's conventions
  (the `Sync` suffix, the callback form `readFile(path, cb)`) are made by the ROM wrapper (`fs.ts`) with a helper
  (`callbackify`), so no JS terms reach Java.
- **D4 — #82 entirely in 19.3.** The mechanism (overloads, unions, optional middle arguments, rest, callbacks,
  constraints, errors) and the migration of every `IArguments` method; 19.3c closes #82.
- **D5 — ROM per language:** `/rom/lang/<id>/{lib,bin,os,games}` (see Namespaces). This replaces the earlier
  "program directories on `PATH` stay shared".
- **D6 — Boot target: the mechanism in 19.6, the controls in 20.8.** 19.6 adds the key `os` to `computers.json`
  (`ComputerSettings`), the server default `default_os` (`cc_rhino-server.toml`, renamed with 19.0a) and the firmware
  that picks the init through it. The server command (`/ccrhino os`) and the program (`bootos`) come with CraftOS in
  20.8, when there is a second value.
- **D7 — Program resolution order:** an explicit registration, then the shebang line, then the file extension, then
  the main language (a file with neither). Shebang forms: `#!/usr/bin/env <name>`, `#!<name>` and
  `#!/rom/lang/<id>/bin/<name>`, where `<name>` is a language id or an interpreter name a provider declares (JS and Lua
  both skip a first line starting with `#!`). A shebang wins over the extension: `tool.js` with `#!/usr/bin/env lua`
  runs as Lua.
- **D8 — Java firmware with the boot menu.** The firmware is language-free Java: it reads the boot target, offers
  the boot menu over the TTY when there are alternatives (`/boot.*` on disks or the computer, later other OSes), and
  starts the chosen init through the registry. The menu is also the way back in 20.8 when an OS does not boot. The
  JS bios keeps only the JS part of today's `bios.ts` (globals, module paths) as the JS OS's init.
- **D9 — Outcomes of world actions (2026-12-09).** `Result` / `success: false` leave the JS API; how an outcome
  reaches a program depends on what it means. Java keeps one definition (`Result`, `InspectResult`, `@Nullable`), and
  each binding renders it:
  - *Nothing to do* is a value, never an error: `inspect*()` → the detail or `null` ("No block to inspect"),
    `dig*()` / `attack*()` / `place*()` → `true` / `false` ("Nothing to dig here", "No items to place"),
    `suck*()` / `drop*()` → the number of items moved, `0` when none. Mining loops need no `try`.
  - *The action failed in the world* is an error with a `code`: the call throws (blocking form) or its promise rejects
    (`/promises`), at the call site, and an unhandled one ends the program like any error. Codes group CC's messages:
    `ERR_TURTLE_OBSTRUCTED` (Movement obstructed / failed), `ERR_TURTLE_NO_FUEL`, `ERR_TURTLE_WORLD_LIMIT` (leave the
    world / loaded world, world border), `ERR_TURTLE_PROTECTED`, `ERR_TURTLE_UNBREAKABLE`, `ERR_TURTLE_TOOL` (no tool,
    wrong tool), `ERR_TURTLE_NO_SPACE`, `ERR_TURTLE_NO_RECIPE`, `ERR_TURTLE_NOT_FUEL` (nothing / not combustible),
    `ERR_TURTLE_UPGRADE`. The message stays CC's.
  - *Programming errors* (bad arguments, a turtle module on a computer, termination) throw as today.
  - Java declares which kind each failure is (a "nothing to do" result vs. a failure with a code), so no binding has
    to parse messages. The Lua binding (Phase 20) renders all three as CC does: `false, "Nothing to dig here"`.
  - The same rule then applies to every `Result` API (`pocket.equipBack`, peripherals): 19.3a describes it, 19.3c
    migrates the APIs, including the ROM programs and gametests that read `.success` (29 places today: `tunnel`,
    `excavate`, `refuel`, `craft`, `equip`, …). No `attempt` helper: what still throws is a reason to stop.

Defaults taken without asking (change them in review if needed):
- **The architecture test** is a plain JUnit test that reads the compiled classes with ASM (already a dependency of
  `:core`), not ArchUnit.
- **A test-only runtime** (`lang.test` in the test source set, programs written as Java lambdas registered by path)
  is the second runtime of the conformance suite and the other half of the "pipeline across two languages" test.
  It ships in no jar. Phase 19 still builds no second *language*.
- **Errors:** a neutral error has a kind (`ARGUMENT_TYPE`, `ARGUMENT_VALUE`, `ARGUMENT_RANGE`, `STATE`, `IO`,
  `PERMISSION`, `NOT_FOUND`, `INTERNAL`, …), a code, a message and fields. POSIX error codes (`ENOENT`, `EPERM`) are
  neutral; Node's `ERR_*` codes and messages and the JS error classes (`TypeError`, `RangeError`) are made by the JS
  binding from the kind and the fields (argument name, expected type, received value). A Lua binding renders the
  same error as `bad argument #1 to 'x' (number expected, got nil)`.
- **Names:** the canonical name is the Java method name (camelCase, which is also CC's Lua style); an override per
  language is an annotation attribute keyed by the language id.
- **pid 0** stays the root: the init of the boot target, started by the firmware.
- **Engine choice:** 18.7b keeps the `engine` key, `/ccrhino engine` and `system.getEngine` / `setEngine` with the
  single value `graaljs`; 19.6 retires them in favour of `os` (a language decides its engine; there is one per language).

### State after 18.7 (checked against `phase18` on 2026-12-09)

What the plan assumed, compared with the code (assuming 18.7 a–e remove Rhino as planned):

| Plan item | State | What Phase 19 still does |
|---|---|---|
| Kernel language-free (layer 1) | `core.kernel` imports no engine or polyglot type, but `Kernel` imports `core.engine.IMachine` / `MachineEnvironment` / `MachineResult`, `Watchdog` imports `core.computer.TimeoutState`, and the Javadoc speaks of JS | 19.1 moves the machine interfaces to a neutral package and cleans the Javadoc |
| One `internal/kernel` | After 18.7c only `GraalKernelModule` is left; it takes raw `IArguments` and reads options as polyglot `Value`s | 19.4 makes it a declared, neutral API (`KernelAPI` in `core.apis`) |
| Cross-process copies | GraalJS already copies through Java (`GraalValues.toJava(…, clone)` → `JSTable` / `ArrayTable`); `setCloner` is Rhino-only and leaves with 18.7c | 19.5 switches to `ScriptValue` (immutable, so shared instead of copied per process) |
| `ProcessRuntime` (layer 2) | `terminate`, `stop`, `resume`, `signal`, `interrupt`, `close`. Start is `internal/kernel.start(pid, { program: '/rom/os/process.js', env, data })`: the ROM picks the JS launcher and passes stream descriptors in JS-shaped `data`; the exit code comes from the ROM's `exit(pid)`; limits are GraalJS context options (`GraalEngine`) | 19.1 declares start / exit / limits; 19.5 moves the stdio descriptors into the kernel's spawn request |
| Host vs binding split (18.2 rules) | Done in spirit: `GraalJSMachine` (1025 lines), `GraalProcess` (961), `GraalWatchdog`, `HeapGuard`, `GuestRuntime` and `NativeError` import no polyglot type; the machine names its binding only in `newGuest` and `bios()`. JS side: `GraalJSBinding`, `GraalBridge`, `GraalValues`, `GraalKernelModule`, the module loader (`ModuleFileSystem`, `ModulePath`, `ModuleFormat`, `ModuleSources`, `RomCache`), `runtime.js`. Truffle platform: `GraalEngine` (shared `Engine` *plus* the `js.*` options), `GraalJSLoader` (in `core.engine`) | 19.2 is a move plus the `GraalEngine` split, as hoped |
| Errors, one mapping point | `NativeError` exists (name, message, fields), but its names are JS classes (`TypeError`, `RangeError`) | 19.3a: a neutral kind; the class names move to the JS binding |
| Arguments converted on the process thread | `GraalArguments` keeps the guest `Value`s and converts lazily; `escape()` copies them before a main-thread call | 19.4: eager conversion into `ScriptValue` / declared parameters |
| No new JS flags on `@ScriptFunction` | Held; `undefinedIfNull` is used 7 times | 19.3a replaces it |
| Value model | Implicit: `JSTable` / `ArrayTable` (a `Map` with 1-based `Long` keys) in `core.engine`, `ScriptTable` (Lua heritage, `double` keys) in `core-api`, `ScriptValues.getType` answers with JS names (`"Uint8Array"`) | 19.3a: `ScriptValue`; `ListValue` is a real list (0-based in Java; a Lua binding maps to 1-based tables) |
| `IArguments` methods (#82) | `FSAPI` 24, `GraalKernelModule` 4, `HTTPAPI` 2, `PipeHandle`, `PeripheralAPI.call`, `EventsAPI.emit`, `CommandAPI.list`; plumbing in `ApiMethod`, `PeripheralMethod`, `SaturatedMethod` | 19.3b / c |
| Engine-coupled APIs | `FSAPI`'s callback forms use Rhino (`JSScheduler`, `JSValues`, `JSErrors`, `instanceof org.mozilla…Function`): on GraalJS `fs.readFile(path, cb)` fails with `ERR_INVALID_ARG_TYPE` today. `EventsAPI` is Rhino-only (GraalJS has `internal/events` in `runtime.js`). `IAPIEnvironment` / `SystemAPI` know `MachineEngines` | 18.7 has to close the `fs` callback gap (an interim `callbackify` in `fs.ts` is what 19.3b keeps); 19.1's architecture test then forbids `core.engine` in `core.apis` |
| Boot chain (layer 8) | `ComputerExecutor` reads `<romDirectory>/bios.js` (resource or `-Dcc-rhino.rom-dir`) and hands it to `IMachine.Factory.create`; `bios.ts` sets up globals, `require.paths`, finds boot entries (disks, `/boot.js`), shows the GRUB-style menu, then runs `/rom/os/index.ts` (init: services, a shell per console). Program resolution: bash / `child_process` find a file on `PATH` and run it as JS | 19.6 |
| Types (layer 9) | `projects/tsdoclet`: one doclet (`TypeScriptDoclet`, 901 lines) writing `common/build/tsTypes`; `@cc-r.*` tags | 19.7 |
| Engine choice per computer | `MachineEngines`, `ComputerSettings` (`engine`), `default_engine`, `/ccrhino engine`, `system.setEngine`, program `engine` | See "Engine choice" above; `ComputerSettings` stays (D6) |

### Order, parallelism, size

Sizes in sessions of the size of an 18.x step. Each step ends CI-green and is merged into the phase branch before the
steps that depend on it start.

| Step | Depends on | Runs in parallel with | Size |
|---|---|---|---|
| 19.0a Rename the mod | the user's name choice, 18.7 merged | — (touches everything) | M (mechanical, huge diff) |
| 19.0b ROM per language | 19.0a | — (touches every ROM import) | M |
| 19.1 Contracts and boundaries | 19.0b | — | M |
| 19.2 Shared engine host | 19.1 | 19.3a | M |
| 19.3a Value model, errors, names | 19.1 | 19.2 | L |
| 19.3b Declared signatures (#82) + `fs` | 19.3a | 19.2 (if still running) | L |
| 19.3c Remaining migrations, close #82 | 19.3b | 19.4, 19.7 | M |
| 19.4 JS binding on the model | 19.2, 19.3b | 19.3c, 19.7 | L |
| 19.5 Process boundary and registry in the kernel | 19.4 | 19.7 | L |
| 19.6 Firmware, boot target, main language | 19.5 | 19.7 | L |
| 19.7 Types and docs | 19.3b | 19.3c – 19.6 | M |
| 19.8 Conformance suite | 19.5 (19.6 for the boot cases) | — | M |

Critical path: 19.0a → 19.0b → 19.1 → 19.3a → 19.3b → 19.4 → 19.5 → 19.6 → 19.8, nine sessions; 19.2, 19.3c and 19.7
run beside it. In all about twelve sessions. 19.0a and 19.0b go first because they rewrite paths that every other
step touches; nothing else may be in flight while they run.

### 19.0 — Rename and ROM layout (mechanical)

**19.0a — Rename the mod** (D1):
- [ ] The new mod id, display name, package root (`<root>`), Maven group, jar names, command, save folder and config
  names; `AGENTS.md`, `REUSE.toml`, the docs. The same rules as #76: nothing shared with CC: Tweaked.
- [ ] Decide with the rename whether worlds of the old id are migrated (pre-release, so probably not).
- Risks: open branches of other sessions conflict on every file, so run it when nothing else is open; `-Dcc-rhino.*`
  system properties and `CC_RHINO_*` env variables of the tools change too (`tools/gradle-agent.sh`).
- Accept: `assemble`, `test`, `runGametest` (NeoForge and Fabric) and `runGametestWithCCTweaked` green; no mention
  of the old id outside the history docs.

**19.0b — ROM per language** (D5):
- [ ] Move `projects/core/src/ts/rom/{lib,bin,os,games}` to `rom/lang/js/…` (source and output): `/rom/lib` →
  `/rom/lang/js/lib`, `/rom/bin[/<device>]` → `/rom/lang/js/bin[/<device>]`, `/rom/os` → `/rom/lang/js/os`,
  `/rom/games` → `/rom/lang/js/games`. Language-free files stay at the top (`man/`, `motd.txt`, `services/`,
  `commands.json` for now).
- [ ] Rewrite the absolute imports (`/rom/lib/internal/…`), `require.paths`, `PATH` (`internal/path`),
  the JS loader's ROM core-module paths (`ModulePath`, `GraalJSBinding`), `compile-ts.mjs` (`outDir`, `commandManifest`, `copyJson`), the mod
  resources (`data/<modid>/lang/js/…`), `-Dcc-rhino.rom-dir`, the tests (`StdioLibraryTest` mounts, `ts-fixtures`),
  the man pages and `AGENTS.md`.
- Risks: the shell's command metadata and Tab completion read paths from the manifest; user scripts that import
  `/rom/lib/…` by path break (pre-release: accepted, noted in the changelog).
- Accept: every test green; `grep` finds no `/rom/lib`, `/rom/bin`, `/rom/os` or `/rom/games` outside the history
  docs.

### 19.1 — Contracts and boundaries

- [ ] **Neutral packages.** `IMachine`, `MachineEnvironment`, `MachineResult`, `MachineException`, `MachineTimers`
  leave `core.engine` for `core.machine`; the kernel's Javadoc stops speaking of JS. `core.host` is created for 19.2.
- [ ] **The runtime contract.** `LanguageRuntime` (one per language and computer): `newGuest(HostProcess)` (19.2),
  `start(StartRequest)` → `ProcessRuntime`. `StartRequest`: pid, program path, argv, cwd, environment, stdio
  (`Stdio`: a TTY id, a pipe end, a file with its mode, or none), opaque `data` (a `ScriptValue`) and the
  `ResourceLimits` (from `CoreConfig`). `ProcessRuntime` gains nothing for the exit code: the runtime reports it to the
  kernel (`Kernel.exited(pid, code)`), which replaces the ROM's `exit(pid)` in 19.5.
- [ ] **The provider and the registry.** `LanguageProvider` (`ServiceLoader`): `id()`, `extensions()`,
  `interpreterNames()` (for the shebang), `create(MachineEnvironment)`. `LanguageRegistry.resolve(path, firstLine)`
  follows D7; explicit registrations are kept per computer (`register(path, id)`). The JS provider (`lang.js`,
  id `js`, extensions `.js` `.mjs` `.cjs`, names `js` `node`) is the only one.
- [ ] **The architecture test** (`ArchitectureTest`, ASM over the compiled classes of `:core` and `:common`):
  `core.kernel`, `core.machine`, `core.host` (except `core.host.truffle`) and `core.apis` import no `org.graalvm`,
  no `core.engine`, no `lang.*`; `core.host.truffle` imports no `lang.*`; no `lang.<a>` imports a `lang.<b>`. Known
  violations sit in an allow-list in the test, which must be empty at the end of 19.5.
- Risks: small; the allow-list must not grow.
- Accept: the architecture test green (with the allow-list), the registry unit-tested (extension, shebang forms,
  shebang over extension, explicit registration, fallback), no behaviour change.

### 19.2 — Shared engine host

- [ ] Move the host into `core.host`: `GraalJSMachine` → `HostMachine` (gate, quiescence, operation routing; asks
  the registry for the guest instead of `newGuest`), `GraalProcess` → `HostProcess` (virtual thread, loop, parking,
  `ProcessRuntime`), `GuestRuntime` → `Guest` (public; `settle` takes a host type), `GraalWatchdog` →
  `HostWatchdog`, `HeapGuard`, `NativeError` (19.3a moves the error structure into `core-api`).
- [ ] Split `GraalEngine`: `core.host.truffle.TruffleEngine` (the shared `Engine`, sandbox policy, the
  language-neutral limits) and the JS context options (`js.*`), which go to `lang.js` in 19.4. `GraalJSLoader` →
  `core.host.truffle.TruffleLoader` (isolated loading, startup diagnostic).
- [ ] The host is not Truffle-specific: only `core.host.truffle` is. A non-Truffle runtime (Cobalt in Phase 20) can
  reuse `HostMachine` / `HostProcess` with its own `Guest`.
- Risks: program start is still 6–8 ms on GraalJS (18.6c); the move must not add indirection on the hot path
  (`ProgramStartBenchmark` before / after).
- Accept: all tests green unchanged; the allow-list shrinks; benchmark within noise.

### 19.3 — Neutral API description (with #82)

**19.3a — Value model, errors, names** (D2):
- [ ] `ScriptValue` in `core-api` (`api.scripting.value`): the sealed, immutable hierarchy; `ScriptValue.from(Object)`
  for records, `Map`, `List`, `String`, numbers (integral → `Int`, else `Float`), `ByteBuffer` / `byte[]`,
  `IFunction`, handles; limits for depth and size; cycles refused. `toJava()` the other way for APIs that want plain
  values.
- [ ] `JSTable` / `ArrayTable` go; `ScriptTable` / `ObjectTable` become views over `MapValue` / `ListValue` (or go, if
  nothing outside needs them); `ScriptValues.getType` names neutral types.
- [ ] The neutral error (`ScriptError`: kind, code, message, fields) in `core-api`; `ScriptException` carries one.
  `NativeError` becomes the single `Throwable` → `ScriptError` mapping.
- [ ] Absent replaces `undefinedIfNull` (7 uses): a `@Nullable` return that means "nothing" is `Absent`; the JS
  binding chooses `undefined` vs `null` from the declaration (`@Nullable` return = `null`, `Optional`/`void` =
  `undefined`).
- [ ] Canonical names and the per-language override attribute.
- [ ] Outcomes of world actions (D9): a neutral way for Java to say "nothing to do" (a value) vs. "failed" (a
  `ScriptError` of kind `STATE` with a code); `Result` / `InspectResult` map onto it. The JS binding returns the value
  or throws / rejects; the `.d.ts` loses `Result` for those methods.
- Risks: allocation per converted value (benchmark modem / `emit` payloads); addon code returning odd Java types
  (arrays, `Character`) needs clear `from` rules.

**19.3b — Declared signatures (#82) and `fs`** (D3, D4):
- [ ] In `core/asm/Generator` (and `ApiMethodSupplier`): several Java methods with one script name tried in order,
  sealed-interface / union parameters, optional middle parameters, a typed trailing `ScriptCallback`, varargs as rest,
  constraint annotations (`@Range`, `@OneOf`, `@NonEmpty`, `@MaxLength`, `@IntegerValued`). Failures are neutral
  argument errors (kind + argument name + expected + received).
- [ ] `FSAPI`: one definition per operation (the `fooSync` + callback pairs go); `fs.ts` makes `fooSync` and
  `foo(cb)` with `callbackify` (D3); `fs/promises` stays derived by the binding.
- [ ] The JS binding renders argument errors as Node's (`ERR_INVALID_ARG_TYPE` & co., Node's messages, the public
  module name), matching `internal/validators`.
- Risks: overload ambiguity (`string | options`), the generator's bytecode; Node messages pinned by the stdio tests.

**19.3c — The rest of #82:**
- [ ] Migrate `HTTPAPI.request` / `websocket`, `PipeHandle.write`, `EventsAPI.emit` (rest of `ScriptValue`),
  `CommandAPI.list`, `GraalKernelModule` (with 19.4), the peripheral path (`GenericMethod`, `PeripheralMethod`,
  `SaturatedMethod`) and the addon documentation in `core-api`.
- [ ] D9 across the APIs: turtle (`TurtleAPI`, the codes), `pocket`, peripherals returning `Result`; the ROM
  programs, `internal/turtle_work`, the gametest programs and the docs (`man`, `JS_API_REDESIGN.md`) stop reading
  `.success`.
- [ ] `IArguments` stays only where a call is forwarded unchanged (`PeripheralAPI.call`), with the reason in its
  Javadoc.
- [ ] Close #82.
- Accept (19.3 as a whole): #82's acceptance; `IArguments` only in justified places; behaviour and messages unchanged
  or more Node-like; the generated `.d.ts` unchanged or more precise; tests for the parsing and error paths.

### 19.4 — JS binding on the model

- [ ] `lang.js` gets the JS code from `engine/graal`: `GraalJSBinding` → `JsGuest`, `GraalBridge` → `JsBridge`,
  `GraalValues` → `JsValues` (`ScriptValue` ⇄ polyglot `Value`, converted eagerly on the process's thread, by the
  declared signature), the module loader → `lang.js.modules`, the `js.*` context options, `runtime.js` →
  `lang/js/runtime.js`, the test bios → test resources. `JsProvider` registers it.
- [ ] `internal/kernel` becomes a declared API in `core.apis` (`KernelAPI`), without polyglot types.
- [ ] Node terms live only here: `Uint8Array` for `Bytes`, `ERR_*` and the error classes from the kinds, the
  `/promises` form, `undefined` vs `null`, getter properties of handles.
- [ ] `core.engine` is gone.
- Risks: the eager conversion changes when arguments are read (a main-thread call already escapes them today);
  `GraalJSSandboxTest`'s "conversion ignores what scripts patch" must stay green.
- Accept: all tests green; only `lang.js` and `core.host.truffle` import `org.graalvm`; `.d.ts` unchanged.

### 19.5 — Process boundary and registry in the kernel

- [ ] `Kernel.spawn` takes the program and the stdio descriptors (`Stdio`); `Kernel.start(pid)` resolves the runtime
  through the registry and calls `LanguageRuntime.start`; the runtime reports the exit code (`Kernel.exited`).
- [ ] The ROM: `internal/tty` passes `{ program, argv, cwd, env, stdio, data }` to `internal/kernel.start`; the JS
  launcher (`/rom/lang/js/os/process.ts`) is chosen by the JS runtime, not named by the ROM; `data` keeps only JS
  state (an opaque `ScriptValue`).
- [ ] Events, `system.emit`, messages (`send` / `receive`) and modem payloads cross processes as `ScriptValue`s:
  immutable, so shared instead of cloned per listening process; functions are refused (`DataCloneError` in JS).
- [ ] The test runtime (`lang.test`) and a test of a pipeline across JS and it (`js-prog | test-prog | js-prog`),
  signals, Ctrl+C / Ctrl+Z, `ps`, exit codes.
- [ ] The architecture test's allow-list is empty.
- Risks: the job model in `internal/tty` (streams bridged through pipes, `waitChild`) is delicate; the gametests
  that type into bash cover it.
- Accept: the cross-runtime pipeline test; all tests and gametests green.

### 19.6 — Firmware, boot target, main language

- [ ] **Firmware** (D8): `core.computer.Firmware` (Java). It reads the boot target (`ComputerEnvironment.os()` →
  `ComputerSettings.os(id)`, else `default_os`, else the JS OS), collects the boot entries (`/boot.*` on disks and on
  the computer, resolved through the registry), shows the menu on the screen console when there is a choice (keys
  through `EventComputerInput`, drawn into the TTY with ANSI, countdown as today), and starts pid 0 with the chosen
  init through the registry. `ComputerExecutor` stops reading `bios.js`; `IMachine.Factory.create(env, bios)` takes
  the boot entry instead.
- [ ] **Boot target** (D6): `os` in `computers.json` (`ComputerSettings`), `default_os` in the server config
  (`ConfigSpec`, `CoreConfig`); the only value is the JS OS. The engine choice is retired (see Defaults).
- [ ] **The JS OS's init**: what is left of `bios.ts` (globals, module paths) becomes
  `/rom/lang/js/os/init.ts`, followed by today's `os/index.ts`.
- [ ] **Thin standard library**: each `/rom/lang/js/lib` module that only passes a native API on stays a thin
  wrapper; OS services (service manager, jobs, `/dev` names, `netd`, config) belong to the JS *OS*, not to what
  another language must rebuild. Documented in `JS_API_REDESIGN.md`.
- Risks: the boot menu in Java must match today's (gametest `boot_menu_lists_bootable_disks`); `-Dcc-rhino.rom-dir`
  for ROM development keeps working.
- Accept: boot unchanged for the player; a disk with `/boot.js` still offers its entry; a computer whose `os`
  names an unknown target falls back with a message; the boot tests and gametests green.

### 19.7 — Types and docs

- [ ] The tsdoclet builds a neutral type model (modules, functions with their declared signatures, records, events,
  handles) from the Javadoc and the declarations of 19.3; TypeScript is its first backend.
- [ ] The `@cc-r.*` tags become overrides of the TypeScript backend (documented as such; the hidden-tag list in
  `cc-tweaked.java-convention.gradle.kts` stays); `@cc-r.params` / `@cc-r.overload` go where the declaration says
  the same.
- [ ] Output in `build/types/js`; the module man pages (`man/lib/<module>.md`) come from the same model.
- Risks: `.d.ts` drift; compare the generated files before / after (golden diff in the test).
- Accept: the `.d.ts` unchanged or more precise; `generateTsTypes` still fails on `unknown`.

### 19.8 — Conformance suite

- [ ] `ConformanceSuite`, parametrised over every provider the registry knows in the test (JS and `lang.test`): a
  shared list of case ids (value round trips per `ScriptValue` kind, errors per kind, blocking / async, signals and
  job control, limits, the watchdog, the heap guard, escape attempts); each language supplies a program per case
  id; a missing case fails.
- [ ] `GraalJSSandboxTest`'s `SandboxSuite` becomes the escape part of it.
- [ ] Not in this phase: a second language. Phase 20 adds Lua (Cobalt) for CraftOS compatibility.
- Accept: JS and the test runtime pass; the acceptance criterion of Phase 19 holds for the test runtime (it needed
  only a contract implementation, a binding, a registry entry and the suite; no type backend).

### Left ready for Phase 20

- The provider SPI and the registry: Lua registers `lua`, `.lua` and the shebang names; `lang.lua`,
  `/rom/lang/lua/`.
- `core.host` without Truffle assumptions: Cobalt can reuse `HostMachine` / `HostProcess` with its own `Guest`
  (Phase 20 decides; its text so far assumes a host of its own).
- `ScriptValue` with `Int` vs `Float` and `ListValue` vs `MapValue`: the Lua binding maps lists to 1-based tables,
  `Result` records to `true` / `false, reason`, errors to CC-style messages; canonical names are camelCase, as in CC.
- The boot target (`os`, `default_os`) and the Java firmware with its menu: 20.8 adds `craftos` as a value, the
  server command and `bootos`, and uses the menu as the way back.
- The ROM layout: CraftOS's ROM can live under `/rom/lang/lua/` and be shown to the CraftOS process as `/rom`
  (Phase 20's open question, per-process view vs a path of its own).
- The conformance suite takes Lua as its next parameter.

---

## Phase 20 — CraftOS compatibility on Cobalt

Requested by the user on 2026-12-08. Builds on Phase 19 and starts after it. This is the second language. It is
also the first check of the Phase 19 acceptance criterion, with one deviation: a Lua type backend is not needed.
What Phase 19 leaves ready for it (registry, host, value model, boot target `os` / `default_os`, the Java firmware
and its menu, `/rom/lang/<id>/`) is listed in Phase 19's "Left ready for Phase 20" (2026-12-09).

**Goal.** Scripts and programs from CC: Tweaked run unchanged in a CraftOS environment. That environment starts as a
normal program in our OS. It works like DOSBox: the whole CraftOS world runs in one process.

This does not change the rule in AGENTS.md that the *core runtime* is not compatible with the Lua API. CraftOS is a
guest environment beside it.

**Usage.**
- `craftos` starts an interactive CraftOS shell on the current TTY.
- `craftos -s <script> [args…]` runs the script in the CraftOS environment.
  - When the script ends, `craftos` ends too and passes the exit code on.
  - Further options (e.g. a working directory) are decided during the work.
  - The command line is described with `defineCommand` (#79).

**Place in the architecture (Phase 19).**
- **A runtime of its own.** Cobalt is another runtime. It implements the kernel's runtime contract. It has its own
  host, because Cobalt does not run on Truffle.
- **Namespace.** It lives in `lang.lua` (Java) and `lang/lua/` (resources).
- **Nothing else changes.** The kernel, the shell and the native APIs stay unchanged. For them `craftos` is a process
  like any other: signals, job control, `ps`, pipes.
- **No single `.lua` processes.** Separate `.lua` files as processes of their own, through the registry, are not
  part of this phase. They may be added later.

**Out of reach, or not a goal:**
- exact error messages;
- exact timing;
- the quirks of `multishell`.

Lua methods of addon peripherals belong to #33. That issue is related, but it is a layer of its own.

### 20.1 — Runtime
- [ ] Cobalt as a dependency again. It was removed from this fork with the Lua ROM in #76.
- [ ] A host for the runtime:
  - watchdog and interrupt;
  - limits;
  - a sandbox with no access to host classes.
- [ ] The runtime contract: start, signals, stop / continue, interrupt, hard end, exit code.

### 20.2 — CraftOS environment in the process
- [ ] A Lua BIOS.
- [ ] The Lua parts of the old ROM, from the tag `lua-rom-last` (`projects/core/src/main/resources/data/computercraft/lua/`):
  `textutils`, `parallel`, `window`, `paintutils`, `colors`, `keys`, `cc.*`, the shell and the programs.
- [ ] Check the licences and the REUSE data first. Most of these files carry `LicenseRef-CCPL` (Daniel Ratcliffe):
  check that it allows shipping them here and how they are annotated. `help/**` and parts of
  `programs/fun/advanced/levels` were bulk-licensed in the old `REUSE.toml`.

### 20.3 — Translating the APIs onto our native APIs
- [ ] `fs` with CC handles.
- [ ] `os`: id, label, timers, `epoch` / `time` / `day`.
- [ ] `redstone` / `rs`.
- [ ] `peripheral`, also with side names.
- [ ] `turtle`, `pocket`, `commands`, `http`.
- [ ] Return values in CC style:
  - multiple return values;
  - `nil, msg` instead of thrown errors;
  - `Result` becomes `true`, or `false, reason`;
  - tables start at 1.

### 20.4 — Event loop
- [ ] `os.pullEvent` / `pullEventRaw` / `queueEvent`, and `parallel` as a coroutine scheduler.
- [ ] Blocking calls yield the coroutine, as in CC.

### 20.5 — Terminal
- [ ] `term` as a character grid with a cursor, `blit` and a palette. It is drawn into the TTY with ANSI, and the
  state is kept on our side.
- [ ] `term.redirect`.
- [ ] Monitors through `monitor.getTty()` and `setTextScale`.

### 20.6 — Input events from the TTY
- [ ] In raw mode with the kitty protocol, recover `key` / `key_up` / `char` / `paste` / `mouse_*` / `term_resize` /
  `monitor_touch` from the TTY's input.
- [ ] Ctrl+C (SIGINT) becomes `terminate`.

### 20.7 — Network
- [ ] `rednet` / `gps` in CC's format, over modems.
- [ ] Optional, decided later: interop with our `dgram`-based `rednet`.

### 20.8 — CraftOS as a boot target
Besides the program `craftos`, a computer can boot straight into CraftOS. Then no JS OS and no JS runtime start;
CraftOS takes over the whole computer.

**Where the setting comes from** (the first one that applies wins):
1. **Per computer.**
   - It is stored in the computer's state on the server, not in a file on the computer. If the chosen OS does not
     boot, you can still switch back.
   - Ways to set it:
     - a server command, e.g. `/ccrhino os <computer> craftos|default`;
     - a program in the running OS, e.g. `bootos craftos`, which takes effect at the next reboot;
     - its counterpart in CraftOS, to switch back.
2. **Server-wide.** A default in `cc_rhino-server.toml`, e.g. `defaultOs = "rhino" | "craftos"`. A second option says
   whether computers may switch at all.
3. **Fallback.** The JS OS.

**Boot chain.**
- The firmware reads the setting and starts the chosen OS's init through the registry.
- In CraftOS mode that init is the Lua BIOS itself, as the root process, with no JS context.
- The kernel stays the same language-free kernel in CraftOS mode. CraftOS runs as a process under it. Signals,
  watchdog, CPU budget and limits apply unchanged.

**What is different in CraftOS mode:**
- `/rom` is the CraftOS ROM.
- CraftOS owns the screen console directly, and the monitors through their TTYs.
- Ctrl+C becomes `terminate`.
- Reboot and shutdown work as in CC: Ctrl+R / Ctrl+S.
- The computer's file system (its drive, floppy disks) is the same, so data is kept when switching.

**To decide during the work:**
- Who may switch: the computer's owner, or only an operator?
- Where does the program `craftos` in the JS OS see the CraftOS ROM: through its own view of `/rom` per process, or
  under a path of its own?
- How can you tell from outside which OS a computer boots: the tooltip, a command?
- Can JS programs be started in CraftOS mode? Optional; otherwise later.

- [ ] The per-computer setting in the server state, the server command, `bootos` and its CraftOS counterpart.
- [ ] `defaultOs` and the switch permission in `cc_rhino-server.toml` (`ConfigSpec`, `CoreConfig`).
- [ ] The firmware picks the init by the setting, through the registry.
- [ ] CraftOS mode: the CraftOS ROM on `/rom`, the consoles and monitors to CraftOS, Ctrl+C / Ctrl+R / Ctrl+S.

### 20.9 — Tests
- [ ] The Phase 19 conformance suite gets the Lua runtime as a second parameter.
- [ ] Gametests with typical CC scripts:
  - turtle, monitor, redstone, `parallel`;
  - `craftos -s` with an exit code.
- [ ] Gametests for both boot targets and for switching between them.

Accept:
- Typical CC scripts run unchanged under `craftos` and `craftos -s`: turtle, monitor and redstone scripts, and the
  programs of the CC ROM.
- Ctrl+C and job control work.
- The kernel, the shell and the native APIs are unchanged.
- A computer set to CraftOS boots straight into the CraftOS shell after a reboot, without starting JS.
- Switching back works by command and by program, also when the chosen OS does not boot.
- The server default and the per-computer setting apply in the right order.

---

## Since the original plan (tracked as GitHub issues)

Work done after this plan was written, mostly from the code review in October 2026 (see the issues for details):

- **Engine:** catchable errors from failed blocking calls (`JSCallShim`, #23); cycle-safe Java⇄JS conversion and array
  round-trips (#20, #26); returned Java objects with script methods are wrapped (`JSObjects`); resource limits
  from the Rhino fork (#19, #37): stack depth, string length (every string, incl. `+`), `ArrayBuffer` size and `apply`
  argument count throw catchable errors (configurable), and native array loops reach the abort safepoint; memory that
  a script fills gradually is only bounded by the timeout and the out-of-memory net; uniform abort mapping
  (`JSAbort`, #30); `initSafeStandardObjects` + globals allow-list, no `Continuation`/`Script`/`With`/`Call` (#22).
- **Modules / loader:** module cached before execution (cycles, #28); `require.uncached` / `require.resolve`, bash runs
  programs uncached (#24); `getModuleName()` APIs are registered; `IFunction` return values are callable.
- **Concurrency:** native `parallel` with real green threads and cancellation (`JSParallel`/`JSThread`/`JSTaskGroup`,
  #29); Ctrl+T terminated the foreground program (#25) — since #50 it is Ctrl+C in cooked mode. No public
  `pullEvent`/`queueEvent` (decision in #29).
- **APIs:** Node-compatible `fs` with Node error codes, callbacks via the event loop (#27); `transferEnergy` /
  `absorbEnergy` exploit fixed (#21); alarms (#31).
- **Async model (#35):** Rhino promise jobs drained in the microtask phase; engine-generated
  `require('<module>/promises')` modules (with `.d.ts` from tsdoclet); `require('async')` (`run`, `unwrap`) and a
  native `tslib`, so TS `async` functions, async generators and `for await` work (since #49 compiled by Babel to
  generators driven by the `babel-helpers` module; `tslib` stays for code compiled elsewhere); blocking
  calls inside async code and native callbacks throw a clear error before running; promise reactions owned by the
  registering thread (`JSPromises`, `Waiter`); unhandled rejections fail the owning program (Node ≥ 15) or reach the
  `unhandled_rejection` event; promise-flavour types for every script object.
- **Events (#12 follow-up):** all events are queued through their `@Event` records (`queueEvent(Record)`), so
  `EventMap` cannot drift from what is queued; `computer_command` added.
- **Stdio (#34):** `print`/`write` globals replaced by Node's `process` and `console` (installed by the bios);
  `util`, `readline`, `readline/promises` as ROM core modules (resolved before `require.paths`, `node:` prefix);
  terminal driver with VT/ANSI output and cooked/raw stdin whose listeners belong to the calling thread; bash on
  `readline`, programs run as jobs (fresh stdin, argv, cwd restore, alive while reading stdin, `process.exit`).
- **TTYs (#50):** native TTYs, terminal emulator and virtual consoles replace the native `term`; see Phase 16.
- **Planned:** ROM completion (Phase 17, ending with the own namespace `cc_rhino`), then the compatibility layer for CC: Tweaked addons (#33).
- **Planned — engine (decided 2026-12-07):** the GraalJS evaluation (#83, branch `experiment/graaljs-eval`,
  `benchmarks/graaljs/REPORT.md`) ends in a go/no-go. **If GraalJS is not adopted, Rhino moves to compiled mode**
  through design (b) of #40: one context per process on its own virtual thread, blocking host calls park the thread
  instead of capturing a continuation (continuations only work in interpreted frames), no green threads. The ROM / OS /
  libraries are compiled **ahead of time** at build time (Rhino's `ClassCompiler`, shipped as classes; ~1.2 s build,
  ~10 MiB of uncompressed classes) and shared by every context; user programs (`require.uncached`) stay interpreted or
  are cached by content. Measured against today's interpreter (Ryzen 9 5900X, 200 computers): tick 48.9 → 17–19 ms
  (21–24 ms blocking on virtual threads), ROM code 2.4–4× faster on most workloads, context + prelude 6.4 → 1.9 ms,
  heap per context 970 → 415 KiB; cold start 0.60 → 0.74 s. Open for that path: the stack limit (compiled code has
  none: catch `StackOverflowError` on the virtual thread), the instruction observer in compiled code, the class
  loader under NeoForge / Fabric, and the 64 KiB method limit for user code.

