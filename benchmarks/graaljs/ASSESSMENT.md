# GraalJS evaluation — Phase 2: migration assessment

Branch `experiment/graaljs-eval`. **[V]** = verified (code read, or a probe in `probes/` run on this machine;
output in `probes/RESULTS.txt`), **[A]** = assumed (not tested here). Inventory: `INVENTORY.md`.

Tested: GraalJS **25.6.5.1** (`org.graalvm.polyglot:polyglot` + `js-community` from Maven Central, an innovation
release on JDK 25.0.5.1) on OpenJDK **25.0.5.1** (Ubuntu build), polyglot jars on the module path.
Run: `../../gradlew -p benchmarks/graaljs syncLibs`, then `benchmarks/graaljs/probes/run-probes.sh`.

## 1. Probe results (the facts the assessment rests on)

| Question | Result |
|---|---|
| Two threads in one context | A thread blocked **inside a host call** keeps the context entered; another thread's `eval` throws `IllegalStateException: Multi threaded access … not allowed for language(s) js`. **[V]** |
| Context handed between threads | Allowed one after the other (thread 1 sets, thread 2 reads). **[V]** |
| `context.interrupt(Duration)` on a busy loop | Returns after ~20–75 ms; the host always gets `PolyglotException(isInterrupted)`: the interrupt **cannot be swallowed**. A `catch` block may start (a plain assignment in it runs, even a `return` is reached) but the interrupt is raised again at its next safepoint (a call, a string concatenation, a loop) and the execution still ends; `finally` runs. The context stays usable afterwards. Same observable rule as today's `JSAbort`. **[V]** |
| `interrupt` / `close(true)` while blocked in a host call | Both return immediately and **interrupt the Java thread** (`Thread.sleep` in the host function got `InterruptedException`). `close(true)` ends the execution with `isCancelled`, ~2–3 ms. **[V]** |
| `close(true)` from inside the context's own host call (`process.exit`) | Cancels the execution, uncatchable, the thread ends. **[V]** |
| `ResourceLimits.statementLimit` | Counts work and can be reset (`resetLimits`), but exceeding it **cancels the context for good** (every later `eval` and `close()` throw `isResourceExhausted`). **[V]** |
| Shared `Engine` | All contexts of one engine need the **same host-access configuration** (else `IllegalStateException`). **[V]** |
| Sandbox | With `HostAccess.NONE` there is no `Java` global and no host class lookup; `ProxyExecutable` functions still work. Default extra globals `print printErr load loadWithNewGlobal console Graal` can be switched off by options (`js.polyglot-builtin` & co. are *experimental* and need `allowExperimentalOptions`). **[V]** |
| Promise jobs | Microtasks run automatically at the end of every host→guest call (`await` continued inside the host's `resolve.execute(42)`, before it returned). There is no polyglot API to own or hold that queue. **[V]** |
| Unhandled rejections | `js.unhandled-rejections` = `none` / `warn` / `throw` / `handler` (stable). **[V]** |
| Native syntax | async/await, async generators + `for await`, class fields / `#private` / static blocks, `extends Error/Map`, `let` per iteration, spread / destructuring / `new.target`, ES modules, iterator helpers, `Uint8Array.fromBase64`: all native. `using` and decorators: SyntaxError (also not supported today). **[V]** |
| `AsyncContext` | Behind the experimental option `js.async-context`: a `AsyncContext.Variable` survives native `await`, promises resolved by the host and `Snapshot.wrap`ped callbacks. **[V]** |
| Virtual threads | 200 contexts, each blocked in a host call on its own virtual thread, with 2 carrier threads: all 200 blocked at once, no pinning. **[V]** |
| Recursion depth (simple function) | Platform thread, default stack: **~850** frames; 16 MiB stack: ~16 000; virtual thread: ~2 200–2 500 (`RangeError`, catchable). Today: 2 000 (`jsMaxStackDepth`, heap frames). **[V]** |
| Resource-limit options | `js.string-length-limit`, `js.max-typed-array-length` (elements, not bytes), `js.max-apply-argument-length`, `js.function-arguments-limit`: all **experimental**. `sandbox.MaxHeapMemory`: "not supported on the current Truffle runtime". **[V]** |
| Pausing a busy context | An `ExecutionListener` (statements) that parks inside `onEnter` stops a `while (true)` at a statement (0 statements while paused) and continues it. Cost of the instrumentation: not measured yet (phase 3). **[V]** |
| Errors from host functions | A Java `RuntimeException` becomes a catchable JS `Error` **with the Java message** (must be wrapped to not leak internals). `Value.throwException()` throws a real JS `Error` with extra properties (`code`) at the call site, so `JSCallShim` is not needed. **[V]** |
| Binary data | `new Uint8Array(hostByteBuffer)` works with `allowBufferAccess` (a view, no copy, JS writes reach the host array); a JS `ArrayBuffer` can be read with `Value.readBuffer`. **[V]** |
| JIT | Stock OpenJDK: "fallback runtime that does not support runtime compilation … JVMCI is not enabled" — interpreter only; `engine.getImplementationName()` = `Interpreted`. **[V]** Enabling it needs `-XX:+EnableJVMCI` and the Graal compiler on the upgrade module path, i.e. JVM flags the server admin controls. **[A]** |
| Packaging | 14 artifacts, **68 MB** of jars (`js-language` 28 MB, `icu4j` 18.6 MB, `truffle-api` 17 MB, `regex` 3.9 MB, …) vs. Rhino 1.7 MB; the Fabric mod jar is 5.0 MB today. Truffle calls `System.load` (needs `--enable-native-access=org.graalvm.truffle`, else a warning now and a failure in a future JDK) and `sun.misc.Unsafe` (terminally deprecated warning). **[V]** |

## 2. What the green threads do today — beyond events and async

The user's assumption ("green threads only exist for events and async in Rhino") is **only half right**. They are
also the ROM's process model. **[V]** (`rom/lib/internal/tty.ts`, `internal/services.ts`, `child_process.ts`,
`JSThread`, `EventLoop`):

| Use today | How it works today | (a) one context, all async | (b) one context per process |
|---|---|---|---|
| A program = a job | `start()` spawns a thread; `loop.setContext(job)` makes the job the context of that thread tree; `process` means "the calling job" | Needs the current job across every `await` / callback: only with the experimental `AsyncContext` [V works], plus discipline for every host callback | The context **is** the process; `process` is a per-context global [A] |
| Ownership of listeners, timers, immediates, promise reactions; discarded at job end | Tagged by thread, killed with it; `then` wrapper | Host-owned work (listeners, timers) can be tagged via AsyncContext; **native `await` continuations cannot be discarded** (GraalJS runs them itself) — a dead job's code resumes until its next host call throws [A] | `context.close(true)` discards everything [V] |
| Kill / `process.exit` / signal default action from another thread, also while blocked | `loop.failContext`, `exitContext` unwind the blocked continuation | Only cooperative: reject the job's pending host promises, make its host calls throw [A] | `close(true)`: immediate, uncatchable, also while blocked in a host call [V] |
| Stop / continue (`SIGSTOP`, `SIGTSTP`, `SIGCONT`) | `stopContext` holds all of the thread tree's work | Hold host-delivered work; running microtask chains continue until their next host call [A] | Hold the process's task queue; park blocked host calls; a busy loop only stops via an `ExecutionListener` (works [V], cost unknown) [A] |
| Signal listeners (`process.on('SIGTERM')`) run in the job's thread and may block | `loop.post(job, …)` | A task tagged with the job [A] | A task in the process's queue [A] |
| Blocking calls: `sleep`, turtle, peripherals on the main thread, `readline.question`, `readSync`, `readKey`, `spawnSync` / `execSync` / `run` waiting for a child | Continuation parked until the event | **All become promises** (`await turtle.forward()`); `spawnSync`, `execSync`, `readSync`, blocking `question` disappear | **Keep working**: the process's thread parks in the host call [V mechanism] |
| `async.unwrap(p)` / `waitIdle` | Continuation parked until the promise settles / the job is idle | Gone (use `await`) | `waitIdle` becomes the per-process loop's exit condition (Node semantics). `unwrap` only works for host-settled promises (no JS runs while the thread is parked) → drop it [A] |
| `parallel.waitForAny/All/spawn` (structured concurrency with blocking functions) | Green threads | `Promise.all` / `Promise.race` + `AbortSignal` | Gone inside a process; `Promise.*` for async code, child processes / a `Worker`-like API for real parallelism [A] |
| Foreground / background jobs, process groups, sessions, Ctrl+C / Ctrl+Z routing | JS process table in the root context; jobs keep running because all green threads share one loop | Same table, async | Process table moves to Java (a "kernel"), each process runs its own loop; background processes run on their own thread anyway [A] |
| Services (manager thread, `loop.post` requests) | A thread of the root context; programs post closures into it | Same, async | Manager in Java (or an init process); requests become messages instead of shared closures [A] |
| Event bus listeners that block; `system.emit` to listeners of other jobs | Listeners are strands of their thread | Listeners cannot block | Per process. A custom event emitted to listeners of *another* process must be copied (structured clone) and runs asynchronously there [A] |
| Exit listeners (`process.on('exit')`) after a failure | Run in a fresh thread with the job's context | Run in the context, job-tagged | Run in the process's context before it is closed (not after `SIGKILL`) [A] |

## 3. The two designs

### (a) One context per computer, everything async

- **Breaks for user scripts:** every function that waits for an event or the main thread — 67 `mainThread`
  functions, 37 `MethodResult` returns, 34 `pullEvent`/`await`-style sites in Java [V count] — returns a promise.
  Every turtle/peripheral program needs `await`; a forgotten `await` is a silent bug (TS only warns with a lint rule).
  `spawnSync`, `execSync`, `readSync`, blocking `question`, `parallel`, `async.unwrap` go away.
- **Breaks in the ROM:** the process model above must be rebuilt on the experimental `AsyncContext`; 22 `spawnSync`,
  22 `unwrap`, 8 `execSync`, 7 `readSync`, 7 `readInput`, 6 `question`, 10 `sleep`, 10 `waitFor*` call sites [V count]
  plus everything calling blocking natives become async. Kill and stop become best-effort.
- **Memory:** one context per computer (lowest). **Isolation:** none between programs (as today).
- **Runaway scripts:** `interrupt()` aborts whatever runs — the current job's code, not the computer; but a pending
  `await` of that job still resumes later [A].
- **Effort [A]:** engine on polyglot 12–20 d, async API conversion + ROM rewrite 25–40 d, tests 10–15 d, packaging 3–6 d
  → **≈ 50–80 days**.

### (b) One context per process, each on its own virtual thread

- Each process (job, service, the shell) is a `Context` of one shared `Engine` (code sharing) running a Node-style
  loop on a virtual thread: take a task (event, timer, I/O completion, signal), run it, microtasks drain
  automatically. A blocking host call parks that virtual thread [V: 200 parked contexts on 2 carriers].
- A Java "kernel" per computer owns the process table, groups, sessions, foreground TTY, signals and the event
  routing; pipes and TTYs are already native. A permit per computer (the `ComputerThread` budget) keeps CPU use
  bounded: a process holds it while it runs JS, releases it in blocking calls [A, to prototype].
- **Breaks for user scripts:** little for straight-line programs (sync APIs stay); `parallel` and `async.unwrap` go;
  objects can no longer be shared between programs (only copied events / pipes). Blocking now also works inside
  callbacks and async functions (#38 and the "cannot be used inside async code" errors disappear).
- **Breaks in the ROM:** `internal/tty` (process table, signals), `child_process`, `services`, `bash` job control,
  `system` events become kernel calls; programs mostly unchanged.
- **Memory:** one context **per running process** (shell + each command + each service) plus the ROM libraries
  (`process`, `console`, `util`, `tty`, …) loaded again in every process — the decisive phase-3 measurement
  (context creation + ROM prelude per process, heap per context at 1/50/200). No heap snapshots on the JVM [A].
- **Isolation:** real per-process globals; kill / stop are reliable. **Runaway scripts:** a watchdog `interrupt()`s
  or `close(true)`s only the offending process (today the whole computer dies).
- **Effort [A]:** kernel + per-process loop + bridge 25–40 d, ROM process model 15–25 d, module loader (custom polyglot
  `FileSystem` for native ESM, or keep the CJS loader) 4–8 d, tests 10–15 d, packaging / loader integration 3–8 d,
  startup tuning 5–10 d → **≈ 60–105 days**.

Note: design (b) is **engine-independent**. The same process model works with Rhino on virtual threads (issue #40):
one Rhino context per process, blocking host calls park the thread, no continuations — which also allows Rhino's
compiled mode. The GraalJS-specific gains are native modern syntax, spec conformance, `AsyncContext`, and
`interrupt`/`close(true)` that also wake host-blocked threads.

## 4. The other phase-2 items

- **Continuations:** none in GraalJS [V: no API; multi-thread probe]. Replaced by (a) promises or (b) parked threads.
- **Persisted continuations:** not used (Phase 1) → **no blocker**.
- **Threading:** one thread per context at a time, also while blocked in a host call [V] → a green-thread-per-virtual-
  thread design *inside one context* (the original #40 idea) is **impossible** with GraalJS; only one stack per
  context. This is what forces the choice between (a) and (b).
- **Runaway scripts:** `interrupt()` = today's soft abort without killing the context (uncatchable, `finally` runs,
  context reusable) [V]; `statementLimit` = a hard per-context budget that destroys the context [V] (usable as the
  hard abort in (b), unusable in (a)). Busy-loop safepoints are inside Truffle; interruptibility of long built-ins
  (e.g. `indexOf` on a huge array-like) [A, phase 3].
- **Sandbox:** `HostAccess.NONE` + `ProxyExecutable`/`ProxyObject` for our functions is stricter than `EXPLICIT`
  (no reflection-based exposure at all) [V partly]; disable `print`/`load`/`console`/`Graal`/`Polyglot` via options;
  `JSSandboxTest` must be re-pinned. No heap limit in the community edition [V].
- **JIT:** interpreter only on a stock JDK [V]; performance in phase 3.
- **Packaging:** +68 MB [V]; module/class-loader integration with NeoForge (`jarJar` → module layer) and Fabric
  (Knot) not tried [A]. Existing "Graal" / "GraalJS" mods on CurseForge/Modrinth ship it for Fabric, Forge and
  NeoForge, so it is possible [A]; two mods bundling Truffle can clash on its native library ("already loaded in
  another classloader", openHAB report) [A].
- **Build pipeline:** with native syntax, `babel-preset-rhino`'s lowering (async → generators, classes, fields,
  block scoping, spread, destructuring, `new.target`), the `babel-helpers` native module, `tslib`/`async` modules and
  the `Symbol.asyncIterator` polyfill become unnecessary [V for the syntax]. Still needed: stripping TypeScript
  (Babel's TS preset or tsc emit) and, unless the ROM switches to native ESM, the ESM → CJS step [A].
- **Stack depth:** ~850 frames on a 1 MiB platform thread [V] — the `ComputerThread` workers would need larger stacks
  in (a); virtual threads give ~2 200 in (b) [V].

## 5. Result

- **Difficulty: high** for both designs.
- **Effort [A]:** (a) ≈ 50–80 days, (b) ≈ 60–105 days, each including the ROM/test rewrite.
- **Top risks:**
  1. Interpreter-only performance on stock JDKs (no JIT for typical server setups) — phase 3.
  2. (b): memory and start-up per process (a context + the ROM libraries per `ls`) — phase 3.
  3. Packaging: +68 MB, native access / `Unsafe` warnings, class-loader integration with NeoForge/Fabric, clashes
     with other mods bundling Truffle.
  4. Limits and `AsyncContext` only via **experimental** options; no heap limit.
  5. (a): every blocking API becomes `await`; kill/stop only best-effort.
  6. Re-baselining 181 engine tests and the TS/gametest suites, which pin today's blocking semantics.
- **Recommendation:** **No-go for design (a).** It throws away the synchronous API (and with it most user programs) and
  still cannot kill or stop jobs reliably. **Conditional go for design (b)**, decided by phase 3: it is the
  model the user is after (no green threads; async/await inside a process; signals map to `close`/`interrupt`/a paused
  loop), and sync APIs keep working. Phase 3 has to show that GraalJS in interpreter mode is acceptable against
  today's Rhino and that a process context (+ ROM prelude) is cheap enough in heap and start-up. If it is not, the
  same design (b) on Rhino (#40) is the fallback with far less migration risk.
