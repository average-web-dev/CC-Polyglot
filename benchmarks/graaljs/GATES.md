# Phase 18.0 — go / no-go gates for GraalJS (#83)

The gates of `JS_MIGRATION.md`, Phase 18.0, checked on 2026-12-08, as far as they need no downloads. Every claim is
marked **[V]** (observed in a run here: a log line, a number, a test result) or **[A]** (assumed, not tested). Raw
output is in `results/gates-*`, the probes in `probes/`.

| Gate | Verdict | In short |
|---|---|---|
| 1. Sandbox | **go, with conditions** | Nothing reached the host. The prototype bridge has two bugs, and the fixes are verified. Memory is a shared heap, as with Rhino today. A guard can stop the process that allocates most. |
| 2. NeoForge on GraalVM | **go** | One jar for both JDKs, through our own class loader. The JIT is active on GraalVM, on a production NeoForge server too. |
| 3. Packaging | **go**, one decision left for the user | The isolating loader on NeoForge, the class path on Fabric, and a startup diagnostic (done). Open: which GraalJS version to ship. The version rule is looser than "equal" (see below). |
| 4. Per-process cost | **go** in the harness | A new context with a prelude per process: 2–3 ms per start, about 175 KiB per process. It is not measured in the mod yet. |

Setup: Ryzen 9 5900X, OpenJDK 25.0.5.1 ("stock"), Oracle GraalVM 25.0.4+7.1 ("GraalVM"). GraalJS 25.6.5.1 on the stock
JDK; GraalJS 25.0.4 on GraalVM, so that the JIT is active (for the version rule, see gate 3).

## How to run the probes

```sh
probes/run-sandbox.sh                                 # gate 1: SandboxSuite.java, exit code = number of FAILs
probes/run-sandbox.sh MemoryProbe.java guard          # gate 1, memory: none | guard | leak
JVM_OPTS=-Xmx256m probes/run-sandbox.sh MemoryProbe.java none
JAVA_HOME=<GraalVM> GRAAL_LIBS=../build/libs-graal-25.0.4 probes/run-sandbox.sh
SECTIONS=process ./run-bench.sh rhino rhino-aot graal-native   # gate 4 (section "process" of the harness)
```

Every probe JVM holds `/tmp/cc-rhino-gradle.lock`, like the benchmark. The probes use the mod's context options
(`modBuilder()` in `SandboxSuite.java`, the same as `GraalJSMachine`): `HostAccess.NONE`, no host lookup, no IO,
threads, processes, native access or polyglot access, no environment, `js.print` / `js.load` / `js.console` /
`js.graal-builtin` off, and the bios deletes `Java`, `Packages` and similar globals.

## Gate 1 — Sandbox

**Verdict: go, with conditions.** No attempt reached a host class, a host object or the file system [V]. The leaks
found are in the prototype's bridge (`GraalBridge`), not in GraalJS, and the fixes were checked in the suite [V].
There is no limit on the heap of a single context. That is the same as with Rhino today (#19) [A: #19 describes Rhino;
not measured here]. A heap guard can stop the process that allocates most, with limits (see below) [V].

### Globals [V]

- A process context has 63 globals after the bios. Beyond `JSSandboxTest.BIOS_GLOBALS` (ECMAScript) there are
  `Atomics`, `FinalizationRegistry`, `Float16Array`, `Intl`, `SharedArrayBuffer`, `WeakRef` and `arguments`. None is
  missing.
- `Java`, `Packages` and `java` exist until the bios deletes them. `Java.type('java.lang.System')` is refused ("Access to
  host class … is not allowed"). `Polyglot` and `Graal` are absent.
- `js.java-package-globals=false` removes `Packages` and `java`, but not `Java`, so the bios still has to delete it.
- These JS options are on by default: `js.agent-can-block`, `js.polyglot-builtin`, `js.polyglot-evalfile`.
  `Polyglot` is undefined anyway, and `Atomics.wait` throws (see below). 18.2 should turn all three off explicitly [A:
  harmless today, but cheap to pin].

### Host values and escapes [V]

Checked on every value type the bridge hands out: a module object (`ProxyObject`), a function (`ProxyExecutable`), the
objects and arrays it returns, and a raw host object. For each one, the suite read the prototype chain, `constructor`,
`getClass`, `toString` / `valueOf`, the keys and the getters. No host class name and no Java method was visible.

Leaks found, all in the prototype's bridge:

| Finding | Where | Fix (verified in the suite) |
|---|---|---|
| `new` on a raw `ProxyExecutable` throws `TypeError: instantiate on SandboxSuite$$Lambda/0x…@…`: the Java lambda's class name and identity hash. | `GraalBridge` today | Hand out host functions wrapped in a JS arrow function: `new` then gives "… is not a constructor". |
| A `RuntimeException` from a host function reaches JS with the name `java.lang.IllegalStateException` and the Java message. | any bridge without a catch | `GraalBridge` already catches `RuntimeException` → `Error("Internal error")` (PASS). 18.2: catch `Throwable`. |
| Recursion through host frames (JS → host → JS …) ends in a *catchable* error named `java.lang.StackOverflowError`, at depth 166–186, and flaky. A `RangeError` prepared in advance does not help: the overflow happens inside Truffle's interop frames. | `GraalBridge` | Limit the nesting of host calls per thread (64 in the suite): `RangeError: Maximum call stack size exceeded` at depth 65, and the context stays usable. |

The remaining checks:

- **Stack traces** show no host frames. `Error.captureStackTrace`, `prepareStackTrace` and `stackTraceLimit` are
  absent [V].
- **The `Function` constructor and `eval`** reach the same global object and nothing new (`typeof Java` there:
  `undefined`, after the bios). The async-function and generator constructors behave the same [V].
- **Module loading** is refused: `import()`, a static `import` and `require` all fail with "Operation is not allowed" [V].
- **`WeakRef` / `FinalizationRegistry`** exist. Cleanup callbacks run on the process's own (virtual) thread, after a
  GC and the next eval [V]. 18.2 has to route them through the process loop [A].
- **`SharedArrayBuffer` / `Atomics`**: they exist, but `Worker` is absent, so memory cannot be shared with anything.
  `Atomics.wait` throws `TypeError: Unsupported operation` and does not block [V].
- **`Intl`** exposes the host's locale (`de-DE`) and time zone (`Europe/Berlin`) [V]. 18.2: pin them with `js.locale`
  and `js.timezone`.
- **Timers**: `Date.now()` has a resolution of 1 ms; `performance` is absent [V].
- **`SandboxPolicy.CONSTRAINED`** works with the mod's options plus `HostAccess.CONSTRAINED` on both JDKs [V]. Without
  `HostAccess.CONSTRAINED` it is refused ("allows host object mappings of mutable target types"). Engine and context
  need the same policy. 18.2 should use it: Truffle then validates the options [A: it adds no check that the suite
  does not already do].
- **`ISOLATED` / `UNTRUSTED`** need Oracle's `truffle-enterprise` and `js-isolate` artifacts, under Oracle's license
  [V: the error message]. Not tested (they would be downloads).

### Runaway code [V]

- `Context.interrupt()` from another thread stops each of these on a virtual thread, and the context stays usable:
  - a busy loop: 4–14 ms;
  - a host call in `Thread.sleep`: 0 ms;
  - exponential regex backtracking: 1–2 ms;
  - a long builtin (sorting 3 M strings): 0 ms.
- `close(true)` cancels a busy loop in 1–2 ms. The context is dead afterwards.
- `statementLimit` (5 M) ends a loop and the backtracking regex with `resourceExhausted`. The context is dead
  afterwards: it suits the hard kill, not a soft limit.

Experimental limits (each throws a *catchable* error and the context stays usable):

| Option | Effect |
|---|---|
| `js.string-length-limit` | `RangeError` from `repeat`, `+=`, `join`, `JSON.stringify` and `padEnd` (all 7 attempts). |
| `js.max-typed-array-length` | Also limits `ArrayBuffer`, `SharedArrayBuffer` and resizable buffers. |
| `js.max-apply-argument-length` | Limits `apply`, `Reflect.apply` and spread calls. |
| `js.function-arguments-limit` | Limits spread calls and `new Function` parameters, but not `apply`. |
| `js.max-prototype-chain-length` | Not enforced when the chain is built (`Object.create`, `setPrototypeOf`). |

Without the options, a single call can still request about 1 GiB: `'x'.repeat(2**30)` is the first refused string
length, and typed arrays are refused only from 2 Gi elements on. So 18.2 must set the string and typed-array limits.

Deeply nested `JSON.parse`, `JSON.stringify` and `RegExp` throw catchable errors [V].

### Recursion depth [V]

All runs end in a catchable `RangeError` and the context stays usable:

| Thread | Stock JDK | GraalVM (JIT) |
|---|---|---|
| platform thread, 1 MiB stack | 1,233–1,264 | 2,053 |
| virtual thread | 1,148–1,266 | 6,518–9,776 |

Today's Rhino limit is configurable (`CoreConfig`). With GraalJS the depth depends on the JDK and the JIT, so ROM code
must not rely on a fixed depth [A].

### `sandbox.*` resource limits [V]

| Option | GraalJS 25.6.5.1 community, stock JDK | GraalJS 25.0.4 community jars |
|---|---|---|
| `sandbox.MaxHeapMemory` | "not supported on the current Truffle runtime" | option does not exist |
| `sandbox.MaxCPUTime` | works on platform threads (stopped at 1,007 ms); on virtual threads: "ThreadMXBean.getThreadCpuTime() is not supported" | does not exist |
| `sandbox.MaxStackFrames` | works, also on virtual threads; cancels the context | does not exist |
| `sandbox.MaxASTDepth` | accepted, a `RangeError` | does not exist |

So nothing from `sandbox.*` can be relied on in a release that ships GraalJS 25.0.x for the JIT.

### Memory exhaustion (separate JVM, `-Xmx256m` / `-Xmx1g`, G1) [V]

The setup: 10 bystander processes (one eval every 50 ms) and an attacker, each a context on its own virtual thread.

- **No guard** (3 runs at 256 MiB):
  - After about 1.8 s the attacker gets `PolyglotException[resourceExhausted]: Java heap space`.
  - The bystanders keep running, and a new process can still start.
  - The heap stays full (254 of 256 MiB after GC) until the attacker's context is closed, so the kernel must
    `close` a process that hit `resourceExhausted`.
  - An earlier version of the probe once saw the OOM land in `main` instead ("thrown from the
    UncaughtExceptionHandler in thread main"). Which thread gets the OOM is luck.
- **`ThreadMXBean` cannot account per process:** the allocated bytes and the CPU time of a virtual thread are `-1`,
  queried from inside or outside.
- **Heap guard** (`MemoryProbe.installGuard`), in three parts:
  - Accounting: JFR `jdk.ObjectAllocationSample` events (throttled to 1000/s), summed per process thread (the events
    name the virtual thread).
  - Trigger: a G1 Old Gen collection-usage threshold at 60 % of `-Xmx`. A full GC confirms it, and kills are 2 s
    apart.
  - Victim: the biggest sampled allocator since the last check, if at least 16 MiB were sampled. Otherwise the process
    that has been running JS the longest. It is killed with `close(true)`.

  | Run | Result |
  |---|---|
  | busy attacker, 256 MiB | killed at 1.55 s by the longest-running fallback (the JFR samples were not flushed yet) |
  | busy attacker, 1 GiB | killed at 2.68 s as the biggest allocator (125 of 205 MiB sampled) |
  | slow leak + an innocent churner, 256 MiB | the churner was killed first (8.1 s), then the leaker (10.8 s) |
  | slow leak + an innocent churner, 1 GiB | the churner was killed first (32.5 s), then the leaker (37.9 s) |

  In every run the heap was back at 22–29 MiB after GC, the bystanders kept running (about 590 beats in 3 s), and a new
  process started.
- **Limits of the guard:**
  - Allocation is not retention. A process that allocates a lot of short-lived garbage can be killed instead of the
    one that leaks, and in the leak runs it was.
  - Retained size per context cannot be measured cheaply [A: a heap walk per check is too slow for a server].
  - JFR has to be available. It is in the stock JDK and in GraalVM [V]. Inside NeoForge or Fabric it is not tested
    [A], and its overhead in the game is not measured [A].

### Conditions for 18.2 (what "go" requires)

1. Hand out host functions wrapped in JS arrow functions, never a raw `ProxyExecutable`.
2. Catch `Throwable` in every host call, and map it to a JS error without a Java name or message.
3. Limit the nesting of host calls per thread (64 is enough for the ROM [A]).
4. Use `SandboxPolicy.CONSTRAINED` + `HostAccess.CONSTRAINED`, and turn off `js.agent-can-block`,
   `js.polyglot-builtin`, `js.polyglot-evalfile` and `js.java-package-globals`. Pin `js.locale` and `js.timezone`.
5. Set `js.string-length-limit` and `js.max-typed-array-length` (and `js.max-apply-argument-length`) from `CoreConfig`.
6. Watchdog: `interrupt()` as the soft step, `close(true)` as the hard one. Close a process whose context reported
   `resourceExhausted`.
7. Heap guard as above, documented as best effort (#19).

### Open (gate 1)

- `ISOLATED` / `UNTRUSTED` and `sandbox.MaxHeapMemory` (Oracle `truffle-enterprise`, `js-isolate`): needs a download
  and the user's approval; it is probably not redistributable in a mod either [A].
- The heap guard in the real mod (JFR under the mod loaders, overhead, false positives with real ROM programs).
- The suite runs the escapes against the prototype's options. The real 18.2 bridge has to pass it again (add
  `SandboxSuite` to CI) [A].

## Gate 2 — NeoForge on GraalVM

**Verdict: go.** One NeoForge jar runs on both kinds of JDK, with the JIT on GraalVM [V].

The problem (see `MODLOADER.md`): NeoForge puts jar-in-jar libraries into module layers, and a GraalVM JDK already has
`org.graalvm.collections`, `.word`, `.nativeimage` and `.truffle.compiler` as system modules. So the default jar does
not start on GraalVM, and the GraalVM build (`-PgraaljsForGraalVM`) does not start on a stock JDK [V, earlier].

How the new build works (`-PgraaljsIsolated=true`, branch `experiment/graaljs-mod`):

- The GraalJS jars are stored as plain resources under `META-INF/cc-rhino/graaljs/`, plus an `index.txt`, and not as
  jar-in-jar. NeoForge ignores them [V].
- `GraalJSLoader` copies them into a new, private directory in `java.io.tmpdir`. It then loads GraalJS with its own
  `URLClassLoader` below the mod's loader:
  - a GraalJS package (`org.graalvm.*`, `com.oracle.truffle.*`, `com.oracle.svm.*`) that a module of the boot layer
    has comes from the JDK, so a GraalVM JDK's own modules win, as on Fabric's class path;
  - every other GraalJS package comes from our jars, even if another mod's GraalJS is visible to the mod's loader;
  - `META-INF/services/` files come only from our jars, so Truffle does not see another mod's languages;
  - everything else comes from the parent.
- Only the machine's own package (`dan200.computercraft.core.engine.graal`) is defined by that loader (from the
  parent's class files), so that it links against this GraalJS.
- `ServerContext` creates the machine through `GraalJSLoader::create`.
- Without the resources, for example on Fabric or with the default build, the loader is the mod's own: "GraalJS from
  the mod's class path".

Results:

| Run | Result |
|---|---|
| Dev `:forge:runGametestGraal -PgraaljsIsolated=true`, stock JDK | passes; `class loader cc-rhino-graaljs`, `Truffle runtime: Interpreted` [V] |
| the same with `-PgraaljsVersion=25.0.4`, on GraalVM 25.0.4 | passes; `Truffle runtime: Oracle GraalVM` [V] |
| the same with GraalJS 25.6.5.1 on GraalVM 25.0.4 | passes; the mismatch warning (below) [V] |
| Production NeoForge 21.1.9 (ASM swapped, see `MODLOADER.md`), one jar (GraalJS 25.0.4), stock JDK 25.0.5 | runs; interpreter; 33,802 / 34,273 loop iterations in 1.5 s (2 runs) [V] |
| the same jar on Oracle GraalVM 25.0.4 | runs; JIT, the `/startup.js` loop compiled (`<OSR> \|Tier 2\|`); 280,864 / 315,333 iterations, 8.3× / 9.2× [V] |
| default build: `:forge:runGametestGraal`, `:fabric:runGametestGraal` (stock JDK) | both pass, "GraalJS from the mod's class path" [V] |
| dev runs of the first two rows again, after the loader became child-first for GraalJS packages | both pass, the same log lines [V] |

Other observations:

- Copying the jars takes 216–226 ms at the first GraalJS start of a JVM, and the directory (62 MiB) is deleted when the
  JVM exits (Linux) [V]. On Windows the jars stay locked while loaded, so the directory may be left behind [A].
- A first version reused a fixed directory named after the jars' hash. On a shared host, another user could plant jars
  there that the next start would load. The loader now copies into a fresh directory, readable by its owner only
  (`Files.createTempDirectory`) [V: the code; the permissions come from the JDK [A]].
- With the 25.0.4 jars on a stock JDK, `Engine.getVersion()` reports "Development Build" instead of 25.0.4 [V]. The
  diagnostic therefore cannot rely on it.

### Open (gate 2)

- **A current NeoForge (≥ 21.1.185, ASM 9.8) on Java 25 without the ASM swap.** It needs a new installer (a download
  that needs the user's approval). All production runs so far used 21.1.9 with ASM swapped by hand.
- **Clash with other mods that bundle GraalJS.** The loader is child-first for GraalJS packages now (see above), so
  another mod's GraalJS should neither win over ours nor see our classes [A: not tested with a real second mod; that
  needs the other mods' jars from Modrinth, a download that needs approval]. The other mods can still clash with each
  other (see "Existing solutions" below).
- Truffle's warning about `System.loadLibrary` (native access) under NeoForge: not looked at for the isolated loader.

## Gate 3 — Packaging decision

**Verdict: go, with one decision for the user (the version policy).**

| Option | Jars per release | Size (NeoForge) | JIT on GraalVM | Stock JDK | Clash risk | Effort |
|---|---|---|---|---|---|---|
| **A. Jar-in-jar (today's default)** | 1 per loader | 34.5 MB (GraalJS 25.6.5.1: 29.3 MB of it) [V] | Fabric: yes, if the versions match [V]. NeoForge: does not start [V] | runs [V] | NeoForge: two mods with jar-in-jar GraalJS in different versions → the loader picks one, so Truffle's jars may mix [A] | done |
| **B. Two NeoForge jars** (`-PgraaljsForGraalVM`) | 2 for NeoForge, 1 for Fabric | about the same | yes, with the GraalVM jar [V] | the GraalVM jar does not start (`FindException`) [V] | as A | done; users must pick the right jar, and a wrong pick does not start |
| **C. Isolating loader** (`-PgraaljsIsolated`, NeoForge) + class path (Fabric) | 1 per loader | 32.8 MB (GraalJS 25.0.4); 62 MiB copied to tmp per start [V] | yes [V, production] | runs [V, production] | none in the module layers: ours is invisible to other mods, and the loader prefers our jars over theirs [A: not tested with a real second mod] | prototype done (≈ 200 lines + build) |
| **D. Separate "GraalJS library" mod** | 1 + the library | our mod about 29 MB smaller [A] | as the library does it [A] | as the library does it [A] | the library owns the problem. Mods that relocate `org.graalvm` (Integrated Scripting, "Graal"/graalmc) cannot share it anyway [V: their builds relocate, from the earlier research] | high: a second project, releases in step with GraalVM, users install two mods [A] |

**Recommendation: C.** It is one jar per loader, and it needs no choice from the user. The JIT works where the versions
match, and the prototype runs on both JDKs [V]. D only pays off if other mods adopt the library [A].

**Startup diagnostic (done, `GraalJSMachine.diagnose`) [V].** At the first GraalJS start the machine logs:

```
GraalJS engine 25.0.4 started in 30 ms (Truffle runtime: Oracle GraalVM) on Java 25.0.4+7-LTS-jvmci-b01 (Oracle GraalVM 25.0.4+7.1), class loader cc-rhino-graaljs
```

Plus, when there is no JIT, one of two lines:

- an INFO on a stock JDK: "GraalJS runs without a JIT: this JDK is not a GraalVM";
- a WARN on a GraalVM with a different version: "GraalJS runs without its JIT: this JDK is GraalVM 25.0.4, but the mod
  bundles GraalJS 25.6.5.1 … use a build of the mod with GraalJS 25.0.4 (-PgraaljsVersion=25.0.4)".

The GraalVM version comes from `GRAALVM_VERSION` in `$JAVA_HOME/release`, or else from `java.vendor.version`.

**The version rule (read from Truffle's bytecode, `HotSpotTruffleRuntimeAccess.createRuntime`) [V: the code].** With
libgraal (Oracle GraalVM and GraalVM Community have it), Truffle uses the JDK's compiler when all of these hold,
comparing versions as major.minor:

- `MIN_COMPILER_VERSION ≤ compiler version ≤ polyglot version`;
- the JDK's feature version is in the supported range.

| Polyglot | `MIN_COMPILER_VERSION` | JDK range | So the JIT works with |
|---|---|---|---|
| 25.0.4 | 23.1.2 | 21 – 25 | GraalVM compilers 23.1.2 … 25.0.x, e.g. GraalVM for JDK 21 / GraalVM 25.0.x [A: only 25.0.4 tested] |
| 25.6.5.1 | 25.1.0 | 25 only | GraalVM 25.1 … 25.6 [V: GraalVM CE 25.6.5.1, see below; 25.1–25.5 not tested] |

Without libgraal ("jargraal"), the compiler version must equal the polyglot version (major.minor) [V: the code]. Truffle
25.1 drops jargraal altogether, so with a plain OpenJDK there is no JIT from 25.1 on (Truffle changelog, version 25.1,
GR-73953).

This explains what we saw: 25.6.5.1 on GraalVM 25.0.4 falls back to the interpreter because 25.0 < 25.1 [V]. So
"versions must match" was too strict:

- A mod with polyglot 25.0.x gets the JIT on every GraalVM 25.0.x update, not only on 25.0.4 [A: from the code].
- Since September 2025, GraalVM has monthly feature releases on JDK 25 (`25.1.3`, `25.2.4`, … `25.6.5.1` of
  24 Nov 2026; graalvm.org release calendar). Polyglot 25.6.5.1, the prototype's default, gets the JIT on GraalVM
  25.6.5.1 [V, see "JIT check on GraalVM 25.6.5.1" below].
- A GraalVM newer than the bundled polyglot never works (compiler > polyglot).

**Version policy (the user decides):**

- (a) Ship the newest GraalJS (now 25.6.x) and tell server owners to run the newest GraalVM 25.x **up to** that version.
  The JIT works on GraalVM 25.1 … 25.6, the interpreter everywhere else. Rebuild when GraalVM moves ahead, since a newer
  GraalVM than the bundled GraalJS is the one case that falls back. `sandbox.MaxStackFrames` stays available [V: it works
  in 25.6.5.1].
- (b) Ship GraalJS 25.0.x (the LTS line). It gets the JIT on GraalVM 25.0.x and (by the code) GraalVM for JDK 21, but
  not on 25.1+, which is where Oracle's feature releases go. There is no `sandbox.MaxStackFrames` [V].
- (c) One jar per GraalVM line (25.0 LTS and the newest feature release).

Recommendation: **(a)**; the JIT on GraalVM 25.6.5.1 is confirmed (below). **Decided by the user (2026-12-08): (a).** The diagnostic's warning now names the rule
(not newer than the bundled GraalJS, at least 25.1 from 25.1 on).

### JIT check on GraalVM 25.6.5.1 (2026-12-08) [V]

Oracle publishes no 25.6 download under its usual URLs (`download.oracle.com/graalvm/25/latest/` is the 25.0 LTS
line), so the check used the **GraalVM Community** build of the same release: `graalvm-community-jdk-25i6-25.0.5.1_linux-x64_bin.tar.gz`
from the `graal-25.6.5.1` release of `graalvm/graalvm-ce-builds` (316,288,933 bytes, SHA-256 matching the published
`.sha256`), `GRAALVM_VERSION="25.6.5.1"`, `GraalVM CE 25.6.5.1+2.1 (build 25.0.5.1+2-jvmci-25.6-b29)`. It also ships
libgraal, so the version rule above applies.

Probe: the GraalJS 25.6.5.1 jars (`syncGraal`) on the module path, one context, a hot loop
`for (let i = 0; i < 2e7; i++) s = (s + i * i) % 1000003`, 10 rounds:

| JDK | `Engine.getImplementationName()` | round 1 | rounds 2–10 |
|---|---|---|---|
| GraalVM CE 25.6.5.1 | `GraalVM CE` (optimizing runtime) | 384 ms | 218–223 ms |
| OpenJDK 25.0.5.1 | `Interpreted` | 869 ms | 759–783 ms |

So the newest GraalJS gets the JIT on the GraalVM release of the same version, as the rule predicts. Not tested: Oracle
GraalVM 25.6 (if it exists), GraalVM 25.1–25.5 with polyglot 25.6.5.1, and the mod itself on GraalVM 25.6.5.1.

## Existing solutions: graalmc and other mods (#83)

Looked at on the user's request ("maybe solutions exist already"). The sources are the mods' repositories and Modrinth
pages. The local tests used only jars we already had: GraalJS 25.0.4, shaded three ways in `probes/relocation/`, and run
on Oracle GraalVM 25.0.4 and OpenJDK 25.0.5.1. Output: `results/gates-relocation.txt`.

**What the mods do** [V: their build files, as read on 2026-12-08]:

| Mod | Loaders | GraalJS | Packaging | Relocation |
|---|---|---|---|---|
| "Graal" (graalmc, LGPL-3.0) | Fabric, Forge, NeoForge | 25.5.5.0.3 | one shaded jar (Shadow, `mergeServiceFiles`) | `org.graalvm` → `graal.graalvm`, `com.oracle.svm` → `graal.svm`; `com.oracle.truffle.*` stays |
| Integrated Scripting (MIT) | NeoForge | 25.2.4 (26.1 branch) | its own "packaged dependencies" | everything under `org.cyclops.integratedscripting.vendors.` (`org.graalvm.*` and `com.oracle.truffle.*`, from the stack traces in its issue #63) |
| JsMacros, GraalJS extension (MPL-2.0) | Fabric, Forge | 24.0.1 | jars copied into `META-INF/jsmacrosdeps` | none |
| "GraalJS" (An-Mao, Modrinth) | Forge, NeoForge | 24.2.1 / 25.0.2 | one shaded `-all` jar | none |

Their issues record clashes:
- JsMacros #182 (open): with Integrated Scripting installed, JsMacros cannot find `truffle-api.jar`.
- Integrated Scripting #34: the mod broke other mods that shade GraalJS. Its maintainer wrote that jar-in-jar
  conflicts on a GraalVM JDK.
- Integrated Scripting #63: crashes in libgraal on GraalVM 25.0.0–25.0.3.

None of the mods documents whether its JIT works.

**(a) Does relocation à la graalmc keep the JIT?** It depends on how the mod is loaded [V: local test with 25.0.4]:

| Shaded jar (GraalJS 25.0.4) | Class path, GraalVM (Fabric-like) | Child module layer, GraalVM (NeoForge-like) | Stock JDK |
|---|---|---|---|
| relocated like graalmc | **crashes**: `IllegalAccessError … module org.graalvm.truffle.compiler does not export com.oracle.truffle.compiler to unnamed module` | **JIT**: `Truffle runtime Oracle GraalVM`, 272,237 iterations | interpreter (≈ 28,000) |
| relocated, string constants left alone | crashes: "Only one implementation of APIAccess allowed" | crashes, the same | crashes, the same |
| not relocated | JIT, 274,423 | `ResolutionException`: the module clash with the JDK's `org.graalvm.nativeimage` | interpreter |

Why the class path crashes: Shadow also rewrites string constants, so Truffle looks up the JDK module
`graal.graalvm.truffle.compiler` instead of `org.graalvm.truffle.compiler` [V: `javap` of the relocated
`HotSpotTruffleRuntimeAccess`]. It then never exports the compiler's package to itself. Leaving the strings alone breaks
polyglot's own lookups. In a named module the export works anyway [V: the test; A: why].

So graalmc's relocation solves the NeoForge clash with a GraalVM JDK and keeps the JIT there. It should crash the
engine on Fabric with a GraalVM JDK [A: Fabric itself not tested; graalmc's changelog mentions falling back to "the
fallback engine" instead of crashing]. The child layer is a stand-in for NeoForge's layer [A: NeoForge itself not
tested with a relocated jar].

**(b) Is the rule "compiler ≥ `MIN_COMPILER_VERSION`"?** Yes, with libgraal, plus "compiler ≤ polyglot" and a JDK range;
see gate 3 [V: bytecode of 25.0.4 and 25.6.5.1].
- graalmc's mixin on `getCompilerVersion` returns 25.0.99 when the compiler reports no version. That is below 25.1,
  so Truffle falls back to the interpreter instead of failing on a `null` [V: its source].
- That case arises on GraalVM 25.0.x with polyglot 25.1+. Its javadoc names "Graal 25.1.3 with GraalVM 25.0.2".
- In our runs, GraalJS 25.6.5.1 on GraalVM 25.0.4 fell back quietly without such a patch [V].

**(c) Clash risk from unrelocated `com.oracle.truffle.*`** [V: synthetic test].
- Setup: a graalmc-style jar and an unrelocated GraalJS jar, as two automatic modules in one child layer with one
  loader (as NeoForge's game layer).
- Result: `ResolutionException: Module othermod contains package com.oracle.truffle.api.dsl, module reloctest exports
  package com.oracle.truffle.api.dsl to othermod`.
- So graalmc cannot coexist on NeoForge with any mod that jar-in-jars or shades GraalJS unrelocated: our default jar,
  "GraalJS", or JsMacros on Forge [A: NeoForge's layer assumed to behave like the test].
- Two different GraalJS versions in one game also break Truffle's own rule that all its jars have one version.

Our isolating loader (option C) puts nothing into the module layers, so it adds no package to that layer [V: the jar
has no jar-in-jar GraalJS]. It prefers its own jars over whatever the layer has [A: not tested against a real mod].

**(d) Depend on graalmc as a shared library, or relocate ourselves?**

| | Depend on graalmc | Relocate ourselves (as graalmc) | Isolating loader (ours, option C) |
|---|---|---|---|
| NeoForge on GraalVM, JIT | yes, if its version fits the JDK [A] | yes [V: child layer] | yes [V: production] |
| Fabric on GraalVM, JIT | crashes or falls back [A] | crashes [V: class path] | yes [V: Fabric class path, earlier] |
| Stock JDK | interpreter | interpreter [V] | interpreter [V] |
| Clash with other GraalJS mods | graalmc's split packages (c) | the same, unless `com.oracle.truffle` is relocated too, which breaks libgraal's native methods (Integrated Scripting's maintainer; [A]) | none in the layers [A] |
| Version control | graalmc's (25.5 now); we cannot pin it to the server's GraalVM | ours | ours |
| API | `graal.graalvm.polyglot.*` names; its mixins change `HostAccess` for every user (we use `HostAccess.NONE`, so harmless [A]) | relocated names | unchanged |
| Licence | LGPL-3.0 library, a separate jar: fine with MPL-2.0 [A: no legal review] | GraalJS's own (UPL / GFTC parts) | the same |
| Effort | small code change, a second mod for users | a Shadow config per loader | done (prototype) |

Recommendation: keep option C. graalmc proves that relocation solves the GraalVM module clash on NeoForge [V], but it
does not help on Fabric, and it brings back the clash between GraalJS mods. Depending on it would also tie our JIT to its
release schedule.

## Gate 4 — Per-process cost

**Verdict: go, in the benchmark harness** [V]. It is not measured in the mod yet.

Method: section `process` of `Bench.java`, 3 JVMs per variant, median of the three. A process is the program
`/rom/os/bin/ls` plus a prelude of 6 ROM libraries (`util`, `path`, `geometry`, `color`, `internal/emitter`,
`internal/shell/syntax`):

- **Design (b)** (`graal-native`, `rhino-aot`): every process is a new context from one shared `Engine`. It loads the
  prelude, `require`s the program, and closes the context.
- **Today's model** (`rhino`): every process is a `require.uncached` of the program in the computer's already booted
  context.

Later starts: 130 runs, the first 30 discarded. Heap: N computers × 3 live processes, after GC.

| | Rhino today (`rhino`, stock) | Rhino AOT, design (b) (stock) | GraalJS, design (b), stock | GraalJS, design (b), GraalVM JIT |
|---|---|---|---|---|
| First process of a JVM | 383 ms boot + 51 ms for `ls` | 573 ms | 816 ms | 962 ms |
| Later starts, median / p95 | 0.69 / 1.17 ms | 3.29 / 4.07 ms | 2.18 / 3.48 ms | 3.14 / 4.82 ms |
| Heap per process | 712 KiB¹ | 613 KiB | 174 KiB | 176 KiB |
| Heap per computer, 50 / 200 computers | 2,135 / 2,136 KiB | 1,840 / 1,839 KiB | 522 / 521 KiB | 526 / 528 KiB |
| Total, 200 computers × 3 processes | 417 MiB | 359 MiB | 102 MiB | 103 MiB |
| Peak heap of the JVM | 794 MiB | 623 MiB | 253 MiB | 242 MiB |
| CPU of the whole JVM | 24.8 s | 23.4 s | 13.7 s | 30.3 s |
| Metaspace / code cache | 8 / 8 MiB | 11 / 13 MiB | 29 / 15 MiB | 35 / 23 MiB |

¹ Today a "process" in the heap row is one booted context per computer plus 3 uncached programs, divided by 3. It is
the closest equivalent, not the same thing.

Observations:

- GraalJS keeps about a quarter of today's heap per process [V].
- A new process costs 2–3 ms, compared with 0.7 ms for an uncached `require` today. That is the price of a fresh
  context with its own prelude [V].
- On GraalVM the later starts are slower than on the stock JDK (3.1 vs. 2.2 ms). The JIT's compiler threads compete for
  CPU, and the whole JVM used 30 s of CPU vs. 14 s [V: the numbers; A: the cause].
- The first process of a JVM takes 0.8–1.0 s: the engine starts and the code is parsed once. It is a one-off per server
  start [V].
- One computer alone needs more per process (567 KiB stock; 671 KiB on GraalVM with a large spread: 538–947 KiB) [V].
  Sharing through the `Engine` only pays off from a few computers on [A].

Proposed go thresholds for the measurement in the real mod (18.2):

| Metric | Threshold | Harness value |
|---|---|---|
| Median start of a process (`ls` in bash, warm) | ≤ 5 ms | 2.2–3.1 ms |
| p95 start | ≤ 10 ms | 3.5–4.8 ms |
| First process after server start | ≤ 1.5 s | 0.8–1.0 s |
| Heap per live process, 200 computers | ≤ 300 KiB | 174–176 KiB |
| Heap per computer (shell + 2 processes), 200 computers | ≤ 1 MiB | 521–528 KiB |

### Open (gate 4)

- **The real mod:** the full ROM prelude (bios, `process`, `console`, timers, streams), the latency at the bash prompt
  and the heap with 50 / 200 computers. That needs the 18.2 runtime first.
- **Context pooling or pre-warming** if the real prelude is much bigger [A].

## Downloads that need the user's approval

None was made for this report. Each one would need the user's approval, typed in this session:

1. **A NeoForge 21.1.x installer ≥ 21.1.185** (Java 25 without the ASM swap; gate 2).
2. **Mods that bundle GraalJS, from Modrinth**, for the clash test (gate 2 / 3): Integrated Scripting with its
   dependencies, and the "Graal" / "GraalJS" library mods.
3. ~~**Oracle GraalVM 25.6.5.1** (or another 25.1+ JDK)~~: done on 2026-12-08 with GraalVM Community 25.6.5.1 (the
   user approved the download); the JIT works, see "JIT check on GraalVM 25.6.5.1".
4. **The "Graal" (graalmc) mod jar** from Modrinth: check its JIT and its clash with our jar on NeoForge and Fabric.
5. **Oracle's `truffle-enterprise` and `js-isolate` artifacts** for `ISOLATED` / `UNTRUSTED` and
   `sandbox.MaxHeapMemory` (gate 1). They are under the Oracle license.

## Files

- `probes/SandboxSuite.java`, `probes/MemoryProbe.java`, `probes/run-sandbox.sh`: the gate 1 probes.
- `probes/relocation/`: a Shadow build of GraalJS 25.0.4 in three variants (`shadowJar` = relocated like graalmc,
  `relocNoStrings`, `plain`), `LayerMain.java` (loads a jar as a module in a child layer) and `SplitMain.java` (two jars
  in one layer). Build with `gradlew -p benchmarks/graaljs/probes/relocation --offline shadowJar relocNoStrings plain`.
- `src/main/java/bench/Bench.java`: section `process`. `Engine.java`, `GraalEngine.java` and `RhinoEngine.java` add
  `require.uncached` and stubs for natives missing in the harness.
- `results/gates-sandbox-{stock,graalvm}.txt`, `results/gates-memory-*.txt`, `results/gates-process-{stock,graalvm}.tsv`
  (+ `-REPORT-data.md`), `results/gates-relocation.txt`.
- Branch `experiment/graaljs-mod`: `GraalJSLoader.java` (new), `GraalJSMachine.java` (the diagnostic),
  `ServerContext.java`, `projects/forge/build.gradle.kts` (`-PgraaljsIsolated`).
