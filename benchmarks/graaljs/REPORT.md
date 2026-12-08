# GraalJS evaluation — Phase 3: Rhino vs. GraalJS benchmark

Branch `experiment/graaljs-eval`. Phase 1: `INVENTORY.md`, phase 2: `ASSESSMENT.md`. All numbers below were
measured on this machine on 2026-12-07; raw rows in `results/` (`results-run1.tsv`, `results-run2.tsv`,
`results-instr.tsv`). Statements not backed by a measurement are marked **[A]** (assumed).

## Run it

```sh
benchmarks/graaljs/bench.sh            # prepare + every default variant; ~15 min of benchmark JVMs here (estimated from the runs)
```

`bench.sh` runs `npm ci` (if needed), `:core:transpileTypeScript` (the shipped, Rhino-lowered ROM),
`prepare-js.mjs` (babel-helpers, lowered workloads, a ROM compiled *without* the Rhino lowering) and
`gradlew -p benchmarks/graaljs syncLibs` (GraalJS + the project's Rhino fork, harness classes), then `run-bench.sh`.
Every variant × section runs in its own JVM, one at a time, each holding `/tmp/cc-rhino-gradle.lock`. Output:
`build/results/REPORT-data.md` (`report.py`), `results.tsv`, `load.log` (load average + Gradle JVMs every 10 s).
`run-bench.sh graal-native-limit graal-native-listener` with `SECTIONS="workloads tick" COLD_RUNS=0` gives the
instrumentation costs. The default variants since the addendum below: `rhino rhino-shared rhino-compiled rhino-aot
rhino-opt9 graal graal-native`, sections `workloads context suspend tick tickblock heap` (+ `cold` × `COLD_RUNS`, and
a `precompile` JVM before `rhino-aot`).

## Setup

| | |
|---|---|
| CPU | AMD Ryzen 9 5900X, 12 cores / 24 threads, 64 MiB L3; driver `amd-pstate-epp`, governor `powersave`, boost on |
| Memory / OS | 32 GiB; Ubuntu 26.04.1 LTS, kernel 7.0.0-44 |
| JDK | OpenJDK 25.0.5.1+2 (Ubuntu build), the same for both engines |
| JVM flags | `-Xmx4G`, defaults otherwise (G1 chosen ergonomically, 1 MiB thread stacks). The repository's run configurations set no heap flags (only `-ea` in the gametest configs), so `-Xmx4G` is an assumption for a typical server [A]. GraalJS additionally: `--enable-native-access=org.graalvm.truffle`, jars on the module path. |
| Rhino | the project's fork `average-web-dev/rhino@rhino_1_9_backports` at `52300a84d` (1.9.3-SNAPSHOT), built from source by Gradle as the mod does; 1.7 MiB jar |
| GraalJS | `org.graalvm.polyglot:polyglot` + `js-community` **25.6.5.1** (Maven Central); 68 MiB of jars; runs **interpreter-only** (stock JDK, no JVMCI) |
| JS | the ROM from `:core:transpileTypeScript` (Babel 8.0.10 + `babel-preset-rhino`), workloads compiled the same way; `graal-native`: ROM and workloads compiled without the lowering (TS stripped, ESM → CJS only) |

### Variants

| Variant | Engine | Code |
|---|---|---|
| `rhino` | **Today's setup**: Rhino interpreter (`optimizationLevel -1`), configured like `JSMachine.CCContextFactory` (instruction observer every 10 000, stack depth 2 000, string/ArrayBuffer/apply limits, deny-all ClassShutter, safe standard objects in a `TopLevel`), context entered per call, modules compiled per context like `JSRequire` | ROM as shipped |
| `graal` | GraalJS, one shared `Engine`, one `Context` per computer/process, `HostAccess.NONE`, `ProxyExecutable` host functions, module `Source`s shared by all contexts | ROM as shipped (Rhino-lowered) |
| `graal-native` | as `graal` | ROM + workloads **without** the Rhino lowering (what a migration would ship) |
| `rhino-opt9` | Rhino compiled mode (reference for #40; cannot capture continuations) | ROM as shipped |
| `graal-native-limit` / `-listener` | `graal-native` + a statement limit reset before every call (design (b)'s hard abort) / + a statement `ExecutionListener` (design (b)'s SIGSTOP hook) | as `graal-native` |

### Workloads (real ROM code; `workloads/*.js`)

`util` (`util.format` with `%o` + `util.inspect` of an item-detail object), `shell` (bash lexer + parser on six
realistic command lines), `vi` (vi core: word motions over 300 lines, edits with undo/redo, regex search), `games`
(falling-blocks and worm rules with a seeded bot), `geometry` (`Vector` / `Color` arithmetic), `path` (POSIX `path`),
`args` (`util.defineCommand(...).parse`), `emitter` (the ROM `EventEmitter`), `json` (JSON round trips of inventory
data), `async` (three async chains of 200 awaits), `cpu` (synthetic sieve + string building, no ROM code).
`tick` = one event handled by a small program (worm step + one shell parse + one `util.format`). The *prelude* of a
context = `util`, `path`, `geometry`, `color`, `internal/emitter`, `internal/shell/syntax` (and what they require).

## Results

Values are the median over two complete runs (each section in its own JVM); run-to-run reproducibility is below.

### Throughput per workload after 3 s warm-up (ms per iteration, median / p95; ratio of medians vs. `rhino`)

| workload | rhino | graal | graal-native | rhino-opt9 | graal ÷ rhino | graal-native ÷ rhino | opt9 ÷ rhino |
|---|---|---|---|---|---|---|---|
| util | 46.7 / 48.5 | 34.0 / 37.1 | 37.1 / 38.3 | 18.5 / 21.1 | 0.73 | 0.79 | 0.39 |
| shell | 51.9 / 54.7 | 26.4 / 27.4 | 28.1 / 29.4 | 17.8 / 19.3 | 0.51 | 0.54 | 0.34 |
| vi | 16.7 / 17.9 | 16.2 / 17.0 | 9.5 / 9.8 | 6.6 / 7.4 | 0.97 | 0.57 | 0.39 |
| games | 6.3 / 6.8 | 4.9 / 5.3 | 3.1 / 3.1 | 2.7 / 2.9 | 0.78 | 0.48 | 0.43 |
| geometry | 179.3 / 182.9 | 162.7 / 165.9 | 67.9 / 69.1 | 42.7 / 47.1 | 0.91 | 0.38 | 0.24 |
| path | 65.4 / 68.4 | 48.8 / 50.6 | 47.9 / 50.8 | 21.8 / 23.4 | 0.75 | 0.73 | 0.33 |
| args | 55.3 / 60.3 | 50.3 / 53.0 | 39.8 / 41.4 | 40.8 / 43.9 | 0.91 | 0.72 | 0.74 |
| emitter | 31.2 / 31.8 | 28.2 / 29.6 | 28.3 / 29.0 | 9.4 / 9.8 | 0.90 | 0.91 | 0.30 |
| json | 3.6 / 4.0 | 6.1 / 6.4 | 5.9 / 6.1 | 3.5 / 3.8 | **1.70** | **1.64** | 0.97 |
| async | 9.4 / 9.7 | 5.5 / 6.0 | 2.9 / 3.1 | 13.1 / 13.9 | 0.59 | 0.31 | 1.40 |
| cpu (synthetic) | 22.3 / 23.0 | 25.1 / 25.6 | 30.6 / 31.4 | 2.2 / 2.5 | **1.13** | **1.37** | 0.10 |

### CPU time per iteration (ms): script thread / whole process

| workload | rhino | graal | graal-native | rhino-opt9 |
|---|---|---|---|---|
| util | 46.9 / 48.2 | 34.4 / 34.8 | 37.2 / 37.8 | 18.7 / 26.1 |
| shell | 52.2 / 52.9 | 26.5 / 29.0 | 28.1 / 30.2 | 17.7 / 19.9 |
| vi | 16.8 / 17.2 | 16.3 / 16.6 | 9.5 / 9.7 | 6.7 / 7.0 |
| games | 6.4 / 6.5 | 4.9 / 5.3 | 3.1 / 3.2 | 2.8 / 3.3 |
| geometry | 179.2 / 180.6 | 162.5 / 164.8 | 67.7 / 68.9 | 43.1 / 47.5 |
| path | 65.7 / 66.3 | 49.0 / 49.3 | 48.1 / 48.4 | 21.0 / 29.7 |
| args | 56.1 / 57.5 | 50.6 / 51.3 | 39.8 / 40.5 | 41.0 / 42.7 |
| emitter | 31.0 / 31.3 | 28.3 / 28.5 | 28.3 / 28.6 | 9.4 / 9.6 |
| json | 3.6 / 3.7 | 6.1 / 6.3 | 5.9 / 6.0 | 3.5 / 3.6 |
| async | 9.4 / 9.5 | 5.5 / 5.6 | 3.0 / 3.1 | 13.1 / 13.3 |
| cpu | 22.5 / 22.5 | 25.2 / 25.2 | 30.7 / 31.0 | 2.3 / 2.3 |

Process CPU per JVM (s, median): workloads section rhino 70.5, graal 79.6, graal-native 75.7, rhino-opt9 93.9 —
the difference is mostly warm-up (JIT compiler threads), as the steady-state rows above show process ≈ thread CPU.

### Cold start: fresh JVM, median of 14 runs (ms)

| step | rhino | graal | graal-native | rhino-opt9 |
|---|---|---|---|---|
| JVM start → `main` | 4.5 | 96.8 | 97.6 | 4.6 |
| engine creation | 18.7 | 131.1 | 132.1 | 18.6 |
| first context | 253.2 | 382.0 | 382.5 | 298.3 |
| first prelude load | 119.4 | 328.6 | 319.1 | 343.6 |
| first `util` workload run | 189.5 | 408.1 | 427.7 | 235.3 |
| **JVM start → first result** | **602** | **1 358** | **1 376** | **920** |
| second context + prelude (same JVM) | 42.8 | 11.1 | 8.5 | 163.7 |

### Context creation, warm (median / p95, ms)

| context | rhino | graal | graal-native | rhino-opt9 |
|---|---|---|---|---|
| bare | 0.62 / 0.94 | 0.58 / 0.87 | 0.58 / 0.90 | 2.31 / 3.04 |
| with prelude | 6.74 / 10.34 | 1.81 / 3.44 | **1.43 / 2.10** | 65.96 / 83.91 |

### Retained heap per context after full GC (KiB)

| contexts | rhino | graal | graal-native | rhino-opt9 |
|---|---|---|---|---|
| 1 bare | 216 | 332 | 338 | 221 |
| 50 bare | 211 | 77 | 77 | 216 |
| 200 bare | 211 | 74 | 74 | 215 |
| 1 with prelude | 969 | 413 | 405 | 1 459 |
| 50 with prelude | 973 | 120 | 122 | 1 454 |
| 200 with prelude | 970 | **116** | **117** | 1 450 |

Peak heap / GC time per JVM (MiB upper bound / ms): heap section rhino 529 / 1 317, graal 108 / 764,
graal-native 100 / 757, rhino-opt9 579 / 1 956; tick section rhino 660 / 116, graal 221 / 94, graal-native 223 / 68,
rhino-opt9 777 / 704.

### Suspend / resume round trip (µs; median / p95 of 30 batches of 2 000)

| mechanism | rhino | graal | graal-native | rhino-opt9 |
|---|---|---|---|---|
| continuation (today's blocking call) | 2.01 / 2.43 | – | – | – |
| `await` of a promise the host resolves in a later call | 4.15 / 7.46 | 6.04 / 6.40 | 3.38 / 4.42 | 4.20 / 5.07 |
| virtual thread parked in the host call (design (b)) | 0.46 / 0.92 | 0.64 / 0.90 | 0.89 / 1.06 | 0.84 / 1.64 |

### Time per server tick: N computers each handle one event, sequentially on one thread (ms)

`computer_threads` defaults to 1 (`ConfigSpec`). Budget: 50 ms per tick.

| computers | metric | rhino | graal | graal-native | rhino-opt9 |
|---|---|---|---|---|---|
| 10 | median / p95 / max | 2.6 / 4.2 / 7.3 | 2.3 / 4.3 / 5.9 | 2.3 / 4.2 / 5.7 | 4.8 / 9.9 / 14.4 |
| 50 | median / p95 / max | 11.4 / 18.4 / 19.2 | 6.7 / 12.1 / 14.6 | 6.8 / 11.9 / 14.8 | 25.8 / 45.0 / 54.5 |
| 200 | median / p95 / max | **48.7** / 75.0 / 80.3 | **27.2** / 47.2 / 50.9 | **27.4** / 46.6 / 52.9 | 105.3 / 182.0 / 235.0 |
| 200 | median as % of 50 ms | 97 % | 54 % | 55 % | 211 % |

Thread CPU per tick at 200 computers: 50.7 / 28.9 / 28.9 / 113.0 ms.

### Cost of design (b)'s instrumentation on GraalJS (ratio of medians vs. graal-native = 1.00)

The instrumented variants ran once (`results-instr.tsv`), the baseline is the median of the two full runs.

| workload | + statement limit | + execution listener |
|---|---|---|
| util / shell / vi / games | 1.17 / 1.26 / 1.16 / 1.14 | 1.10 / 1.15 / 1.12 / 1.12 |
| geometry / path / args / emitter | 1.14 / 1.11 / 1.12 / 1.11 | 1.12 / 1.08 / 1.11 / 1.04 |
| json / async / cpu | 1.02 / 1.07 / **1.53** | 1.06 / 1.09 / **1.42** |
| tick, 200 computers (median ms) | 32.6 (+19 %) | 32.7 (+20 %) |

### Total runtime (wall time of all JVMs, s; mean of the two runs)

| rhino | graal | graal-native | rhino-opt9 |
|---|---|---|---|
| 104.5 | 98.0 | 93.7 | 170.4 |

Most sections run for fixed time budgets (warm-up 3 s, ≥ 2 s / 40 samples per workload), so this total is only a
rough figure; the fixed-work sections (tick 22.8 / 13.6 / 13.6 / 66.4 s, heap 11.4 / 9.8 / 9.6 / 27.3 s) carry the
real difference.

### Reproducibility and load

- Run 1 vs. run 2 (129 medians compared: workloads, cold-start steps, context creation, suspend, tick, heap): median
  deviation **2.1 %**; workloads ≤ 9.4 % (`rhino` path), tick ≤ 8.4 %, heap ≤ 1.3 %, context creation ≤ 15 %, cold
  start ≤ 14 %. Only the virtual-thread hand-off is noisy (0.40–1.14 µs across variants and runs, up to 81 % apart):
  treat it as "about 0.5–1 µs".
- Load average (1 min, sampled every 10 s, `results/load-*.log`): run 1 (20:22–20:30) ≤ 2.27 on 24 hardware threads;
  its Gradle counter was broken (it matched itself). Run 2's (20:30–20:38) load log was not kept. The
  instrumentation run (20:38–20:41) ≤ 2.82, with one Gradle process in its first sample only; whether that was M11
  (which builds in parallel) or a daemon still stopping is unknown. Another Gradle build can only run *between* two
  benchmark JVMs, as both hold the same lock. Run 2's numbers agree with run 1's (above).

## What the numbers say

1. **Throughput.** GraalJS in interpreter-only mode on a stock JDK is **not slower than today's Rhino** on ROM code:
   9 of 10 ROM workloads run in 0.51–0.97× the time; with the ROM compiled natively (no Babel lowering), class-,
   generator- and async-heavy code gains most (`geometry` 0.38×, `async` 0.31×, `games` 0.48×, `vi` 0.57×).
   Slower: `json` (1.6–1.7×, `JSON.stringify`/`parse` builtins) and the synthetic numeric loop `cpu` (1.1–1.4×).
   Rhino's compiled mode is the fastest at raw CPU work (up to 10×) but cannot do continuations, needs 66 ms and
   1.45 MiB per context with the prelude (it generates classes per context), and is 2× slower than today in the tick
   test. Native `async`/`await` on GraalJS (3 µs per await round trip) beats the lowered form on both engines.
2. **Memory per context.** GraalJS shares parsed code between the contexts of an engine: **~75 KiB bare and
   ~117 KiB with the prelude per context**, against 211 / 970 KiB for Rhino (which compiles every module per
   context). 200 process contexts with the prelude: ~23 MiB on GraalJS, ~190 MiB on Rhino. This is the measurement
   design (b) (a context per process) depended on, and it comes out clearly in its favour.
3. **Starting a process (design (b)).** A warm context with the prelude costs **1.4 ms** on GraalJS (graal-native,
   p95 2.1 ms) vs. 6.7 ms on Rhino.
4. **Cold start.** GraalJS needs ~1.36 s from JVM start to the first result vs. 0.60 s for Rhino (engine creation
   0.13 s, module-path boot ~0.1 s, first parse of the ROM). On a server this is paid once per JVM, at the first
   computer that boots [A: the engine would be created lazily or at server start].
5. **Suspend/resume.** All mechanisms are in the 0.5–6 µs range — negligible against a 50 ms tick. A virtual thread
   parked in a host call (design (b)) is the cheapest (≈ 0.5–1 µs), a continuation ~2 µs, an `await` 3–6 µs.
6. **Per tick.** With 200 computers each handling one event, today's Rhino needs ~49 ms of the 50 ms tick (one
   computer thread); GraalJS ~27 ms (54 %). With design (b)'s statement limit or execution listener it is ~33 ms
   (65 %), still well below Rhino.
7. **Instrumentation.** A statement limit or a statement `ExecutionListener` costs ~2–26 % on ROM code and ~40–55 % on
   tight numeric loops — affordable for the hard abort; for SIGSTOP the listener should only be attached while a
   process is being stopped [A].

## Limitations

- **Synthetic host, not the real machine.** Both engines run in a minimal host (`src/main/java/bench`): the same JS
  `require`, stubs for `process`/`fs`/`peripheral`, no `EventLoop`, no `JSMachine` wrappers (`then` wrapper,
  generator wrappers, `JSCallShim`), no Java ⇄ JS value conversion of native API results, no ComputerThread
  scheduling. Workloads are pure-JS ROM code; native APIs (fs, peripherals, turtle) are not exercised. Today's real
  Rhino machine has extra per-call overhead that is not included [A: it would make Rhino slightly slower].
- **One host design per engine** (main tables): Rhino as configured today (per-context compilation); GraalJS with a
  shared engine. The addendum measures Rhino with shared scripts, interpreted and compiled.
- **Heap = Java heap only** (`MemoryMXBean` after repeated `System.gc()`); Truffle's off-heap/metaspace use is not
  included; the first GraalJS context carries shared engine state (~330–410 KiB). Peak heap is the sum of the heap
  pools' peaks (an upper bound).
- **GraalJS options:** defaults (no experimental string / typed-array limits, print/load/console globals not
  removed); `js.async-context` not enabled. Interpreter-only throughout; no JIT variant was measured (needs JVMCI
  flags a mod cannot set).
- **Warm-up:** 3 s per workload; steady state looked reached (p95 within ~10 % of the median), but long-running
  servers may differ. Two full runs only; cold start 14 JVMs per variant.
- **Machine:** a desktop under light load (`powersave` governor with boost, other applications open); not isolated
  cores; M11's Gradle builds may have run between benchmark JVMs (see load). Results are for this CPU only.
- **Not measured:** packaging in NeoForge/Fabric (class loaders, native access), memory of virtual-thread stacks for
  blocked processes, `interrupt()` latency under load, real programs with blocking native calls, many processes per
  computer at once.

## Addendum: precompiled Rhino (#83)

Question: does GraalJS's advantage survive against Rhino running the ROM as compiled bytecode instead of in the
interpreter? Measured on 2026-12-07 (21:05–21:24), two more full runs (`results/results-run3.tsv`,
`results-run4.tsv`), with `rhino` and `graal-native` re-measured in the same runs as the baseline. Same machine, JDK,
flags and harness as above; every Rhino variant runs the shipped, Rhino-lowered ROM.

### New variants

| Variant | Mode | Scripts |
|---|---|---|
| `rhino-shared` | interpreter (continuations still possible) | every module and the loader compiled **once per JVM** (`compileString`) and executed in each context's scope: only scopes and function objects are per context |
| `rhino-compiled` | compiled mode (JVM bytecode) | as `rhino-shared`, compiled to classes on first use |
| `rhino-aot` | compiled mode | the whole ROM + workloads compiled **ahead of time** by Rhino's `ClassCompiler` into class files (a `precompile` JVM, `build/rhino-aot/`), loaded from disk through a `URLClassLoader` once per JVM |

**Optimization levels (verified):** on `rhino_1_9_backports` `Context.setOptimizationLevel(n)` only calls
`setInterpretedMode(n < 0)`, and `getOptimizationLevel()` returns −1 or 9 (`Context.java`); the `precompile` JVM
records that levels 0, 1 and 9 all report 9. So "opt 1" and "opt 9" are the same code generator; there is one compiled
mode, measured here (`rhino-opt9` in the main tables is the same mode with per-context compilation).

The compiled variants keep today's instruction observer (`generateObserverCount` is taken from the context, so the
generated code counts instructions as in the interpreter) and the other `CCContextFactory` limits except the
interpreter stack depth, which compiled code does not have (it uses the Java stack) **[verified: Rhino throws when it
is set in compiled mode]**.

### Results (median of runs 3 + 4)

Throughput after warm-up (ms per iteration; last column: GraalJS time ÷ compiled-Rhino time, > 1 = GraalJS slower):

| workload | rhino (interpreter) | rhino-shared | rhino-compiled | rhino-aot | graal-native | graal-native ÷ rhino-compiled |
|---|---|---|---|---|---|---|
| util | 45.5 | 48.9 | 18.3 | 17.5 | 36.2 | 1.98 |
| shell | 49.9 | 55.1 | 17.3 | 16.5 | 27.6 | 1.60 |
| vi | 16.9 | 17.2 | 6.5 | 6.3 | 9.2 | 1.41 |
| games | 6.4 | 6.6 | 2.6 | 2.5 | 3.1 | 1.18 |
| geometry | 170.6 | 180.3 | 42.1 | 40.8 | 67.1 | 1.59 |
| path | 61.4 | 65.9 | 21.6 | 20.9 | 46.2 | 2.14 |
| args | 54.8 | 57.1 | 41.1 | 38.7 | 39.3 | 0.96 |
| emitter | 30.6 | 31.9 | 9.3 | 8.8 | 28.2 | 3.02 |
| json | 3.6 | 3.6 | 3.5 | 3.4 | 6.2 | 1.76 |
| async | 9.4 | 9.5 | 12.9 | 12.8 | 3.0 | **0.23** |
| cpu (synthetic) | 21.7 | 22.1 | 1.95 | 2.41 | 30.4 | 15.6 |

| | rhino (interpreter) | rhino-shared | rhino-compiled | rhino-aot | graal-native |
|---|---|---|---|---|---|
| tick, 200 computers, one thread: median / p95 (ms) | 48.9 / 74.3 | 45.0 / 70.8 | **17.2** / 30.7 | 19.2 / 33.2 | 27.0 / 45.7 |
| design (b) tick, 200 computers each blocking on its own virtual thread: median / p95 (ms) | 52.6 / 79.1 | 49.1 / 77.7 | **21.2** / 34.8 | 23.9 / 37.1 | 29.1 / 48.1 |
| … process CPU per tick (ms) | 57.4 | 54.2 | 26.6 | 28.0 | 33.4 |
| heap per context, bare, 200 contexts (KiB) | 211 | 206 | 206 | 206 | **74** |
| heap per context with prelude, 200 contexts (KiB) | 970 | 431 | 415 | 415 | **117** |
| warm context + prelude: median / p95 (ms) | 6.42 / 10.17 | 1.82 / 2.34 | 1.87 / 2.70 | 1.88 / 2.71 | **1.35** / 2.22 |
| warm bare context: median (ms) | 0.62 | 0.35 | 0.36 | 0.35 | 0.57 |
| cold: JVM start → first result (ms) | **595** | 601 | 918 | 737 | 1 375 |
| cold: first prelude load (ms) | 115 | 117 | 342 | 192 | 323 |
| cold: second context + prelude (ms) | 38.8 | 7.9 | 7.8 | 7.4 | 9.1 |
| peak heap of the tick JVM (MiB, upper bound) | 658 | 460 | 457 | 456 | **224** |
| process CPU of the workloads JVM (s) | 69.9 | 70.7 | 95.1 | 93.1 | 75.5 |
| suspend: continuation (µs) | 2.03 | 2.05 | – | – | – |
| suspend: virtual thread parked in a host call (µs) | 0.47 | 0.43 | 0.87 | 1.00 | 0.57 |

One-time cost of the ahead-of-time build (`precompile`, one JVM): **1.17 s** for 205 modules (the whole ROM, the
workloads, the helpers, the loader), none failed (no method over the 64 KiB limit); 3 898 class files, 10.2 MiB of
bytecode for 1.3 MiB of ROM JavaScript (`du --apparent-size`; the ROM figure includes `bios.js`).

The design (b) tick (`tickblock`): each computer is a script `while (__wait()) n += m.run()` on its own virtual
thread; the tick hands one event to each computer in turn and waits until it blocks again in `__wait()` (a host call
parking on a `SynchronousQueue`), so per computer and tick there are two thread hand-offs plus the handler. With the
interpreter it is ~4 ms slower than the plain tick at 200 computers, compiled ~4 ms, GraalJS ~2 ms.

Reproducibility: run 3 vs. run 4, 177 medians: median deviation 2.0 %; workloads ≤ 16 % (`rhino-shared` shell),
ticks ≤ 12 %, heap ≤ 1.4 %; virtual-thread hand-offs up to 28 %. The `rhino` and `graal-native` baselines of runs 3+4
are within −6 % … +4 % (median −0.6 %) of runs 1+2. Load ≤ 2.56 (1 min), no Gradle process in any sample.

### What it means

- **Throughput: the advantage does not survive.** Compiled Rhino needs 0.25–0.41× the interpreter's time on 7 of the
  10 ROM workloads (2.4–4× faster; `args` 0.75×, `json` 0.96×, `async` 1.38×; the numeric loop 0.09×) and is faster than interpreter-only
  GraalJS on 9 of 11 workloads (GraalJS needs 1.2–3.0× the time, the numeric loop 15×). GraalJS wins only where the
  Rhino build lowers the code: `async` (native `async`/`await` vs. generators: 4.3× faster), and ties on `args`. Per
  tick with 200 computers compiled Rhino needs 17–19 ms (21–24 ms blocking on virtual threads), GraalJS 27 ms (29 ms).
- **Memory: the advantage survives.** Sharing the compiled scripts halves Rhino's heap per process context with the
  prelude (970 → ~415 KiB) but GraalJS stays 3.5× lower (117 KiB) and 2.8× lower bare (74 vs. 206 KiB); 200 processes
  with the prelude: ~81 MiB on compiled Rhino vs. ~23 MiB on GraalJS. Peak heap of the tick JVM: 457 vs. 224 MiB.
- **Process start:** a warm process context with the prelude costs ~1.9 ms on shared Rhino (any mode) vs. 1.35 ms on
  GraalJS — both far below today's 6.4 ms.
- **Cold start:** AOT classes make compiled Rhino start in 0.74 s (vs. 0.92 s compiling on first use, 0.60 s for the
  interpreter, 1.38 s for GraalJS). The 1.2 s compilation happens at build time; the jar would grow by ~10 MiB of
  classes **[A: uncompressed; jar compression not measured]** against GraalJS's +68 MiB.
- **Sharing scripts in the interpreter** (`rhino-shared`) is a cheap win on its own: context + prelude 6.4 → 1.8 ms,
  heap 970 → 431 KiB, continuations unaffected; it costs 0–10 % throughput in this harness **[verified numbers; cause
  not investigated]**.
- **The catch — continuations.** Rhino captures continuations only in interpreted frames. Compiled Rhino therefore
  cannot run today's blocking model (continuation per blocking call, `EventLoop`, green threads); it is usable only
  with design (b) on Rhino too: one context per process on a virtual thread, blocking host calls park the thread
  (#40). That is the same architectural migration as for GraalJS (phase 2), minus the engine change: the ROM build
  (`babel-preset-rhino`), the sandbox (`ClassShutter`, instruction observer) and the Java ⇄ JS bridge stay
  **[A: effort not estimated in this phase]**. Mixed setups (interpreted where a continuation is needed) are possible
  in principle because the mode is per `Context` **[A: not tested]**.
- **Compiled-mode costs not covered here [A]:** user programs are loaded fresh on every run (`require.uncached`), so in
  compiled mode each run generates classes (the per-context `rhino-opt9` numbers show the scale: 66 ms and 1.45 MiB
  for the prelude; JIT CPU in the workloads JVM is ~25 s higher than with the interpreter); a host would compile user
  code in the interpreter or cache it by content. There is no interpreter stack limit, so deep recursion ends in a
  Java `StackOverflowError` on the (virtual) thread's stack, which must be caught. Generated classes need a class loader
  that the mod loaders allow (not tested in NeoForge/Fabric).

## Consequence for the phase 2 recommendation

Phase 2 left design (b) ("a context per process on a virtual thread") conditional on two measurements. Both came out
in its favour on this machine: interpreter-only GraalJS is at least as fast as today's Rhino on ROM code (except
JSON and tight numeric loops), and a process context with the ROM prelude costs ~117 KiB and ~1.4 ms to create,
about 8× less memory and 4–5× faster than a Rhino context today. The remaining risks are not performance: the +68 MiB
download and the class-loader / native-access integration with NeoForge and Fabric (untested), the experimental
options for resource limits, and the migration effort itself (phase 2: ≈ 60–105 days).

**Update after the addendum (#83):** compiled Rhino (shared or ahead of time, same JDK) is faster than
interpreter-only GraalJS on most ROM code and per tick, so the performance argument for GraalJS is gone; what remains
for GraalJS is ~3.5× less heap per process, native `async`/`await` and a maintained engine. Since compiled Rhino also
requires design (b), the decision is now design (b) on Rhino (#40: compiled + shared scripts, smaller change) vs.
design (b) on GraalJS (memory, larger change) **[A: which one is cheaper overall is not measured]**.

**Update after the JIT addendum (#83):** on the matching Oracle GraalVM (bundled GraalJS = the JDK's Graal release),
GraalJS with its JIT is 7–48× faster than compiled Rhino on ROM code and needs 1.2 ms per tick for 200 computers, at
the cost of background compilation CPU, ~20 MiB more code cache and a version lock between the mod and the server's
JDK. On every other JDK the stock-JDK numbers apply.

## Addendum: JIT on Oracle GraalVM (#83)

Question (from the user): is switching the server's Java runtime to a GraalVM JDK (e.g. the `java25-graalvm` image of
itzg/docker-minecraft-server) enough for GraalJS to run with its JIT compiler, and how does that compare with Rhino
interpreted, Rhino compiled and interpreter-only GraalJS?

**Short answer (verified): only if the bundled GraalJS matches the GraalVM release exactly, and then GraalJS is in a
different league.** Truffle only uses a GraalVM JDK's compiler if it has the same version as the bundled polyglot /
Truffle jars:
- With GraalJS 25.6.5.1 (what the prototype bundles) on the current Oracle GraalVM for JDK 25 (25.0.4), the engine
  silently falls back to its interpreter.
- With GraalJS 25.0.4 (`-PgraaljsVersion=25.0.4`) the JIT works, in the benchmark and in the mod on a Fabric server.
  After warm-up GraalJS + JIT needs 1–5 % of the Rhino interpreter's time on the ROM workloads and 7–48× less than
  compiled Rhino. `json`, which runs in the engines' built-in `JSON` code, is the exception.
- The price: about 2.5× the process CPU of interpreter-only GraalJS while compiling (Truffle's compiler threads), a
  larger code cache (44 vs. 25 MiB) and metaspace (40 vs. 33 MiB), and a slower cold start (1.55 vs. 1.38 s).

### Setup

- **GraalVM:** Oracle GraalVM `graalvm-jdk-25_linux-x64_bin.tar.gz` from `download.oracle.com/graalvm/25/latest/`
  (GraalVM Free Terms and Conditions), 380,509,826 bytes, SHA-256
  `76007c309f821aaf435bce63162ea0395587fc77350801c81643fe7feea37276`, which matches Oracle's published `.sha256`.
  It reports `java version "25.0.4" 2026-07-21 LTS`, `Oracle GraalVM 25.0.4+7.1 (build 25.0.4+7-LTS-jvmci-b01)`,
  `GRAALVM_VERSION="25.0.4"`. Unpacked into a scratch directory, not installed.
- **Runs:** the same harness, machine and flags as above, with the five variants `rhino rhino-shared rhino-compiled
  rhino-aot graal-native`.
  - Stock JDK (OpenJDK 25.0.5.1): run 5, `results/results-run5.tsv`, 2026-12-08 01:27–01:44. Columns "stock JDK" are
    the median of runs 3, 4 and 5; the new metrics below exist only in run 5.
  - GraalVM: two runs, `results/results-gvm-run1.tsv` and `results-gvm-run2.tsv`, 01:44–02:58.
  - GraalVM + JIT: `graal-native` with GraalJS **25.0.4** (`org.graalvm.polyglot:polyglot` + `js-community`, resolved by
    Gradle from Maven Central on 2026-12-08, 62 MiB of jars in `build/libs-graal-25.0.4`). Two runs,
    `results/results-jit-run1.tsv` and `results-jit-run2.tsv`, 07:13–07:19, each held the Gradle lock for the whole run
    (`BENCH_LOCK=`).
- **New in the harness:**
  - Section `warmup`: each workload from cold for 8 s, median per 1 s / 2 s / 4 s window.
  - Per JVM: JIT compilation time (`CompilationMXBean`), metaspace, code cache, compiler-thread CPU (`/proc/self/task`)
    and whether Truffle has an optimizing runtime (`Engine.getImplementationName()`, "Interpreted" without a JIT).
  - `-Dbench.warnInterpreterOnly=true` to let Truffle warn.
  - `GRAAL_LIBS` / `RESULTS_TSV` / `BENCH_LOCK` for `run-bench.sh`.
  - `-PgraaljsVersion=<v>` (jars into `build/libs-graal-<v>`) for the benchmark build. The same switch exists for the
    mod build on `experiment/graaljs-mod` (`buildSrc`, `cc-tweaked.java-convention`).
  - The tables: `jit_report.py stock=… graalvm=… graalvm-jit=…`.
- **Reproducibility:**
  - GraalVM run 1 vs. run 2: median deviation 1.5 % over 192 medians, 5 above 10 % (worst: virtual-thread hand-off
    35 %, `cpu` of `rhino-compiled` 33 %).
  - Stock run 4 vs. run 5: 1.7 % over 137 medians.
  - JIT run 1 vs. run 2: 1.1 % over 38 medians, 6 above 10 % (worst: `geometry` warm-up steady state 20 %, tick with 10
    computers 20 %, warm context with prelude 18 %).
  - Load and builds: run 5 had load ≤ 2.55 and no Gradle JVM. During GraalVM run 1 a Gradle JVM existed in 283 of 330
    samples and the 1-min load peaked at 6.5. My own Fabric build, server runs and probes held the lock in between,
    and other sessions' builds waited on the same lock, so no build ran *at the same time* as a measuring JVM. An idle
    Gradle daemon may have [A]. GraalVM run 2 had a Gradle JVM in 14 of 112 samples. The JIT runs: no Gradle JVM, load
    ≤ 4.1 (Truffle's own compiler threads).

### Is the JIT active? (verified)

| Check | Stock JDK 25.0.5.1 | Oracle GraalVM 25.0.4 + GraalJS 25.6.5.1 | Oracle GraalVM 25.0.4 + GraalJS 25.0.4 |
|---|---|---|---|
| `Engine.getImplementationName()` | `Interpreted` | `Interpreted` | **`Oracle GraalVM`** (all 28 JVMs of both JIT runs) |
| `engine.WarnInterpreterOnly=true` | "fallback runtime … JVMCI is not enabled for this JVM" | "fallback runtime … Version check failed. Your Java runtime '25.0.4+7-LTS-jvmci-b01' with compiler version '25.0.4' is incompatible with polyglot version '25.6.5.1'." (all 14 GraalJS JVMs of both runs) | no warning |
| `-Dpolyglotimpl.DisableVersionChecks=true` (libgraal, the default) | – | engine creation fails: `UnsatisfiedLinkError: …TruffleToLibGraalCalls.getCompilationId(JJ)J` | – |
| … plus `-XX:-UseJVMCINativeLibrary` (jargraal) | – | the runtime is "Oracle GraalVM", but "Systemic Graal compilation failure detected: 26 of 26 (100%) of compilations failed", then `NoClassDefFoundError: …OptimizedTruffleRuntime$FrameVisitor` | – |
| `-Dpolyglot.engine.TraceCompilation=true`, one `cold` JVM (`results/trace-compilation-jit.log`) | – | – | 68 × `opt done`, 0 × `opt failed` (e.g. `Array Iterator.prototype.next` Tier 1 / Tier 2) |
| Truffle compiler threads CPU (workloads JVM) | 0 s | 0 s | 109 s |

So the "GraalJS interpreter fallback, GraalVM" column is Truffle's **interpreter**, compiled by the GraalVM JDK's
own JIT (Graal instead of C2); only "GraalJS + JIT" is Truffle's partial evaluation. Polyglot versions on Maven
Central (`maven-metadata.xml`, read 2026-12-08) include `25.0.4` besides `25.6.5.1`. Which GraalVM JDK, if any,
carries compiler 25.6.5 was not checked.

### Results (median ms; ratio vs. the Rhino interpreter on the stock JDK)

| workload | Rhino interpreter, stock | Rhino interpreter, GraalVM | Rhino compiled (AOT), stock | Rhino compiled (AOT), GraalVM | GraalJS interpreter-only, stock | GraalJS interpreter fallback, GraalVM | GraalJS + JIT, GraalVM |
|---|---|---|---|---|---|---|---|
| util | 45.6 | 43.4 (0.95) | 17.5 (0.38) | 16.9 (0.37) | 36.1 (0.79) | 30.2 (0.66) | 2.33 (0.05) |
| shell | 50.3 | 48.1 (0.96) | 16.4 (0.33) | 16.6 (0.33) | 27.4 (0.55) | 26.2 (0.52) | 1.17 (0.02) |
| vi | 16.8 | 16.5 (0.98) | 6.2 (0.37) | 6.7 (0.40) | 9.3 (0.55) | 8.2 (0.49) | 0.13 (0.01) |
| games | 6.4 | 6.1 (0.96) | 2.5 (0.40) | 2.8 (0.44) | 3.1 (0.49) | 2.7 (0.42) | 0.08 (0.01) |
| geometry | 171.9 | 179.4 (1.04) | 40.1 (0.23) | 45.7 (0.27) | 66.6 (0.39) | 63.8 (0.37) | 4.63 (0.03) |
| path | 61.9 | 60.8 (0.98) | 21.0 (0.34) | 21.3 (0.34) | 46.5 (0.75) | 42.7 (0.69) | 2.98 (0.05) |
| args | 55.5 | 52.3 (0.94) | 39.4 (0.71) | 42.5 (0.77) | 39.1 (0.70) | 33.7 (0.61) | 1.43 (0.03) |
| emitter | 30.7 | 30.3 (0.99) | 9.1 (0.30) | 10.9 (0.36) | 28.0 (0.91) | 26.0 (0.85) | 0.40 (0.01) |
| json | 3.65 | 3.32 (0.91) | 3.41 (0.93) | 3.37 (0.92) | 6.10 (1.67) | 4.54 (1.24) | 3.83 (1.05) |
| async | 9.3 | 9.5 (1.01) | 12.8 (1.37) | 12.9 (1.38) | 2.95 (0.32) | 2.88 (0.31) | 0.11 (0.01) |
| cpu (synthetic) | 21.9 | 20.6 (0.94) | 2.27 (0.10) | 2.13 (0.10) | 31.0 (1.41) | 28.3 (1.29) | 0.16 (0.01) |
| tick, 50 computers | 11.1 | 10.6 (0.95) | 6.8 (0.61) | 4.0 (0.36) | 6.8 (0.61) | 6.1 (0.55) | **0.75** (0.07) |
| tick, 200 computers | 47.7 | 44.4 (0.93) | 20.0 (0.42) | 16.3 (0.34) | 26.9 (0.56) | 24.4 (0.51) | **1.20** (0.03) |
| design (b) tick, 200 computers | 53.5 | 49.3 (0.92) | 23.2 (0.43) | 19.6 (0.37) | 28.9 (0.54) | 26.1 (0.49) | **2.77** (0.05) |
| cold: JVM start → first result | 599 | 644 | 730 | 752 | 1 376 | 1 445 | 1 548 |
| heap per context with prelude, 200 contexts (KiB) | 970 | 970 | 415 | 416 | **117** | **117** | 119 |

Cost per JVM (workloads section, median): JIT compilation time (`CompilationMXBean`, s) / process CPU (s) / metaspace
(MiB) / code cache (MiB):

| | Rhino interpreter | Rhino compiled (AOT) | GraalJS (interpreter) | GraalJS + JIT |
|---|---|---|---|---|
| stock JDK | 7.4 / 69.9 / 9 / 14 | 36.6 / 93.5 / 12 / 26 | 16.9 / 75.4 / 33 / 25 | – |
| GraalVM | 13.2 / 75.7 / 10 / 19 | 22.4 / 79.6 / 13 / 35 | 24.0 / 81.7 / 37 / 36 | 22.6 / **189.9** / 40 / 44 |

The JIT JVM's process CPU includes 109 s of Truffle's background compiler threads; the workloads section takes about
the same wall time in every variant (the harness measures for a fixed time). In the tick JVM (200 computers) Truffle
compiled for 14 s of CPU, and the process used 28.0 s CPU in total, against 26.0 s for compiled Rhino and 32.3 s for the
Rhino interpreter on the stock JDK.

Warm-up of compiled Rhino (median ms per iteration in the first second of each workload, stock → GraalVM):

- Faster on GraalVM: `util` 85.0 → 37.1, `shell` 58.2 → 19.4, `args` 64.1 → 47.2.
- Slower on GraalVM: `cpu` 1.87 → 9.11, `async` 12.4 → 19.3.
- From the second second on, both are within the steady-state values above.
- Interpreters (Rhino and GraalJS) are flat from the first second on both JDKs.
- The per-workload "time to steady state" in `build/results/JIT-REPORT-data.md` is noisy (one late outlier resets it)
  and is not used here.
- GraalJS + JIT (median ms per iteration, 0–1 s → 1–2 s → 4–8 s): most workloads are at or near their steady state
  within the first second (`vi` 0.22 → 0.16 → 0.13, `geometry` 4.53 → 4.64 → 4.64, `cpu` 0.16 throughout); the slowest
  are `shell` 10.6 → 1.33 → 1.18 and `emitter` 1.67 → 0.97 → 0.40 (steady after 2 s). Already the first second is 3–190×
  faster than interpreter-only GraalJS (`json` 1.6×). The workloads run one after another in one context, so later ones find shared ROM code
  (e.g. `util.format`) already compiled.
- Truffle's compiler threads used 0 s in every GraalJS JVM without the JIT.
- Compiler-thread CPU from `/proc` missed GraalVM's libgraal threads ("JVMCI-native Co"); the harness is fixed for
  later runs, and the table uses the `CompilationMXBean` time instead.

### What it means

- **Rhino gains a little from GraalVM, GraalJS without its JIT too.**
  - The Rhino interpreter is 1–9 % faster (`geometry` 4 % slower).
  - Compiled Rhino is about the same or slower per workload: −6 % … +20 % (`emitter` +20 %, `geometry` +14 %).
  - Compiled Rhino is clearly better per tick: 16.3 vs. 20.0 ms with 200 computers, 4.0 vs. 6.8 ms with 50. The tick
    section warms up for only 100 ticks, so faster warm-up counts there [A: likely the cause; the warm-up numbers are
    mixed, ROM-heavy workloads warm faster on GraalVM, `cpu` and `async` slower].
  - Compiled Rhino spends less JIT time on GraalVM: 22 vs. 37 s in the workloads JVM, for 14 s less process CPU.
  - The price is about +5–11 MiB of code cache and +1–4 MiB of metaspace per JVM, and a 20–70 ms slower cold start.
  - Interpreter-only GraalJS is 2–26 % faster on GraalVM (`json` 26 %). Graal compiles Truffle's interpreter better
    than C2 does [A: the cause is assumed]; this is not Truffle's partial evaluation.
- **GraalJS with its JIT is a different league.**
  - After warm-up it needs 1–5 % of the Rhino interpreter's time on the ROM workloads, 7–48× less than compiled Rhino
    (`util` 7.5×, `geometry` 8.7×, `shell` 14×, `vi` 48×), and 116× less on `async`.
  - Per tick with 200 computers: 1.2 ms vs. 20 ms (compiled Rhino) and 48 ms (today), i.e. 2.4 % of the 50 ms tick.
    With each computer blocking on its own virtual thread (design (b)): 2.8 ms.
  - `json` is the exception: 3.8 ms, between compiled Rhino (3.4) and the Rhino interpreter (3.65). `JSON.parse` /
    `stringify` are built-ins in both engines, so there is little JavaScript to compile.
  - Heap per process context is unchanged (119 KiB with the prelude). The first context of the heap JVM costs more
    (1 563 KiB vs. 405 KiB without the JIT) [A: profiling data / compiled-code bookkeeping, not investigated].
- **The costs of the JIT:**
  - Compiling: Truffle's compiler threads took 109 s CPU in the workloads JVM (process 190 s vs. 75–94 s for the
    others) and 14 s in the tick JVM. On a server that is background CPU after every start and whenever new code gets
    hot.
  - Memory: code cache 44 MiB and metaspace 40 MiB in the workloads JVM, vs. 25–36 and 33–37 MiB without the JIT.
  - Cold start: 1.55 s to the first result (1.38 s interpreter-only, 0.6 s Rhino interpreter); the first `util` run is
    no faster (416 vs. 433 ms), because nothing is compiled yet.
  - Warm-up: the first second of a workload is already 3–190× faster than interpreter-only GraalJS (`json` 1.6×), and
    steady state is reached after 1–2 s (see above).
- **What this does to the ranking:**
  - On a stock JDK, i.e. for most servers, nothing changes: compiled Rhino is fastest, and GraalJS needs ~3.5× less heap
    per process and is fastest on `async`.
  - On the matching GraalVM, GraalJS is by far the fastest option for everything except `json`.
  - The decision therefore depends on whether the mod may require a specific GraalVM build for the fast path
    (see below) [A: a product decision, not measured].

### What would have to change for the JIT to work in the mod

All points are verified unless marked [A].

1. **A GraalVM JDK alone is not enough.** The bundled polyglot / Truffle version must match the server JDK's Graal
   compiler release exactly. Otherwise:
   - with the default libgraal, the engine silently falls back to the interpreter;
   - with the version check disabled, it crashes or compiles nothing.

   Verified in the mod itself (Fabric 0.18.4 production server, Oracle GraalVM 25.0.4):
   - The prototype jar (GraalJS 25.6.5.1) logs `GraalJS engine 25.6.5.1 started in 34 ms (Truffle runtime:
     Interpreted)` and runs `/startup.js`, without any warning, because the mod sets `WarnInterpreterOnly=false`.
   - The jar built with `-PgraaljsVersion=25.0.4` (all 12 bundled jars 25.0.4, 33,354,703 B) logs `GraalJS engine
     25.0.4 started in 31 ms (Truffle runtime: Oracle GraalVM)`. With `-Dpolyglot.engine.TraceCompilation=true`, a
     1.5 s loop in `/startup.js` was compiled on stack (`opt done … WhileNode$WhileDoRepeatingNode … /startup.js:5 …
     <OSR> |Tier 2`; 3 × `opt done`, 0 × `opt failed`). It ran 28,085 outer iterations in 1.5 s.
   - The same jar on the stock JDK 25.0.5.1 ran the loop 2,713 times (interpreter, 10.4× fewer) and logged
     `GraalJS engine Development Build started in 40 ms (Truffle runtime: Interpreted)`. GraalJS 25.0.4 reports
     "Development Build" as its version on a stock JDK (observed, cause not investigated).

   For a release that means pinning the bundled GraalJS to one GraalVM release (`-PgraaljsVersion=25.0.4` builds
   that), and telling server owners which GraalVM build to use. Every other JDK runs the interpreter.
2. **NeoForge on a GraalVM JDK does not start with the jars bundled today.** Module resolution fails with
   "Module jzlib reads more than one module named org.graalvm.truffle.compiler": the jar-in-jar `truffle-compiler`
   collides with the JDK's own system module of the same name.
   - The GraalVM JDK also has `org.graalvm.collections`, `org.graalvm.word` and `org.graalvm.nativeimage`, which the
     mod bundles too (verified with `java --list-modules`).
   - Update: a second NeoForge jar without these four modules (`-PgraaljsForGraalVM=true`) starts on GraalVM with the
     JIT and fails on a stock JDK (`Module org.graalvm.word not found`). Verified; details and the single-jar idea in
     `MODLOADER.md`, user guide in `doc/guides/performance.md` on `experiment/graaljs-mod`.

   Fabric is not affected (class path).
3. **NeoForge 21.1.9 cannot run on Java 25 at all in production.** Its ASM 9.5 rejects Java 25 classes (see
   `MODLOADER.md`). A GraalVM 25 server therefore needs a NeoForge build with Java 25 support, or Oracle GraalVM for
   JDK 21 with the GraalJS release matching that compiler [A: not tested].
   - Update: with ASM 9.9.1 swapped into 21.1.9's launch arguments, the GraalVM build ran on Oracle GraalVM 25.0.4 with
     `Truffle runtime: Oracle GraalVM` (verified). NeoForge 21.1.185+ ships ASM 9.8 per its changelog [A: not tested].
4. **On Fabric the class path is fine.** With the version check disabled, Truffle created the optimizing runtime
   ("Oracle GraalVM") from the class path as well as from the module path. It then failed only because of the version
   mismatch. With matching versions it does: see the Fabric server in point 1.
5. **Docker images [A, reported, not checked here]:**
   - The itzg Oracle Linux GraalVM images are said to break the Forge/NeoForge installer (zlib-ng), so the server
     would have to be installed on another image first.
   - Changing the image also changes the JDK; the bundled GraalJS version has to follow it (point 1).

### Reproducing the JIT column

```sh
./gradlew -p benchmarks/graaljs syncGraal -PgraaljsVersion=25.0.4             # → build/libs-graal-25.0.4
flock /tmp/cc-rhino-gradle.lock env BENCH_LOCK= JAVA_HOME=<graalvm> GRAAL_LIBS=$PWD/benchmarks/graaljs/build/libs-graal-25.0.4 \
    BENCH_OPTS=-Dbench.warnInterpreterOnly=true RESULTS_TSV=$PWD/benchmarks/graaljs/build/results/results-jit-run1.tsv \
    benchmarks/graaljs/run-bench.sh graal-native                               # twice
python3 -I benchmarks/graaljs/jit_report.py stock=<run3,4,5 tsv> graalvm=<gvm runs> graalvm-jit=<jit runs>
./gradlew :fabric:assemble -PgraaljsVersion=25.0.4                             # the mod with the matching GraalJS
```
