---
title: Running GraalJS fast
description: Which mod loader, JDK and mod build make computers on GraalJS fastest, how to check that the JIT is active, and which limits protect the server.
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Running GraalJS fast

::: warning Work in progress
This guide is about the **GraalJS engine** (Phase 18). Rhino stays the default engine until Phase 18.7. GraalJS is
chosen for the whole server with `default_engine = "graaljs"` in `cc_rhino-server.toml` (or `-Dcc-rhino.engine=graaljs`,
which overrides it), or per computer: `/ccrhino engine <computer> graaljs`, or `engine graaljs -r` on the computer.
:::

For people who run a server. How to write programs that run well on the per-process model is in
[Writing fast programs](fast_programs.md).

Claims are marked: **verified** means observed in a run (log line or number), **[A]** means assumed, not tested. The
measurements and logs of the evaluation (#83) are in `benchmarks/graaljs/REPORT.md` and `MODLOADER.md` on the branch
`experiment/graaljs-eval`.

## Short version

GraalJS has a JIT compiler (Truffle), but it only works on a **GraalVM JDK whose version fits the GraalJS jars inside the
mod** (not newer, and not below the minimum the GraalJS release supports). On every other JDK GraalJS runs in its
interpreter, which is still about as fast as Rhino and uses far less heap per computer.

| Setup | JavaScript speed | Status |
|---|---|---|
| GraalVM JDK whose version fits the mod's GraalJS (see below) | fastest by far: 1–5 % of the Rhino interpreter's time on ROM code | verified (benchmark, production Fabric and NeoForge servers with GraalJS 25.0.4) |
| Any loader, stock JDK (Temurin, OpenJDK, …) | interpreter only: 32–91 % of the Rhino interpreter's time, less heap per computer | verified |
| GraalVM **newer** than the mod's GraalJS, or below its minimum (25.1 for GraalJS ≥ 25.1) | interpreter only, silently | verified (GraalVM 25.0.4 + GraalJS 25.6.5.1) |

The mod bundles the newest GraalJS (now **25.6.5.1**). The JIT then works on GraalVM 25.1 up to 25.6; for another
GraalVM, build the mod with a matching GraalJS (`-PgraaljsVersion`, below).

## Which versions fit together

Truffle checks the version of the JDK's Graal compiler against the bundled polyglot / Truffle jars when the engine
starts. With libgraal (Oracle GraalVM, GraalVM Community) the rule is, comparing major.minor (read from Truffle's code,
see `benchmarks/graaljs/GATES.md`, gate 3):

- the GraalVM must **not be newer** than the bundled GraalJS, and
- it must be at least the minimum the GraalJS release supports: **25.1** for GraalJS 25.1 and later (GraalJS 25.0.x
  accepts compilers from 23.1.2 on).

Examples:

- GraalVM 25.0.4 + GraalJS 25.0.4: the JIT is used. Verified.
- GraalVM 25.0.4 + GraalJS 25.6.5.1 (the default build): 25.0 is below 25.1, so Truffle falls back to its interpreter
  without an error. Verified. The mod switches Truffle's own warning off, so the [log line](#check-it-in-the-log) is the
  way to tell.
- GraalVM 25.6.5.1 + GraalJS 25.6.5.1, or GraalVM 25.0.5 + GraalJS 25.0.4: the JIT should be used [A: from Truffle's
  code, not tested].
- Since GraalVM 25.1, plain OpenJDK / Oracle JDK never get the JIT (Truffle changelog, 25.1).
- **Do not** set `-Dpolyglotimpl.DisableVersionChecks=true`: with mismatched versions the engine then fails to start
  (`UnsatisfiedLinkError` in libgraal) or every compilation fails. Verified in the benchmark.

The mod build pins the GraalJS version with a Gradle property:

```sh
./gradlew :fabric:assemble -PgraaljsVersion=25.0.4
./gradlew :forge:assemble  -PgraaljsVersion=25.0.4
```

When the GraalVM JDK moves to a newer feature release than the bundled GraalJS (e.g. GraalVM 25.7 with GraalJS 25.6),
the mod has to be rebuilt with a GraalJS at least that new; updates within a release (25.0.4 → 25.0.5) need no rebuild
[A: from Truffle's code].

## Check it in the log

The engine logs one line when the first GraalJS computer starts:

```
GraalJS engine 25.0.4 started in 30 ms (Truffle runtime: Oracle GraalVM) on Java 25.0.4+7-LTS-jvmci-b01 (Oracle GraalVM 25.0.4+7.1), class loader cc-rhino-graaljs
```

Without a JIT a second line says why: an INFO on a stock JDK ("this JDK is not a GraalVM"), or a WARN naming both
versions when the JDK is a GraalVM of another version than the bundled GraalJS.

| `Truffle runtime:` | Meaning |
|---|---|
| `Oracle GraalVM` (or another GraalVM name [A]) | JIT active |
| `Interpreted` | no JIT: stock JDK, or a version mismatch |

To see the compiler at work, add `-Dpolyglot.engine.TraceCompilation=true`: hot code shows up as
`[engine] opt done … |Tier 2|` lines (verified). Remove it again afterwards; it logs every compilation.

## How the mod carries GraalJS

The GraalJS jars (12 jars, about 67 MiB unpacked) are stored inside the mod jar as plain files under
`META-INF/cc-rhino/graaljs/`. When the first GraalJS computer starts, the mod copies them to a new private directory in
the system's temporary directory (about 0.2 s; removed when the server stops) and loads them in a class loader of its
own (`cc-rhino-graaljs` in the log line above). Rhino computers never touch them. This is the same on Fabric and
NeoForge (on Fabric since Phase 18.6), and it means:

- **One mod jar for every JDK.** On a GraalVM JDK the JDK's own Graal modules are used where they exist, the bundled
  jars for the rest. Verified on NeoForge (stock JDK 25.0.5 and Oracle GraalVM 25.0.4, production server); on Fabric
  [A: dev runs only].
- **No clash with other mods that bundle GraalJS or Truffle** (Integrated Scripting, the library mods "Graal" and
  "GraalJS"): their copies stay on the loader's class path, ours stay in our class loader, so different versions can
  run side by side [A: not tested with a second mod]. Before 18.6 Fabric put the jars on the class path, where only
  one copy of each jar is loaded and Truffle requires all of its jars to have the same version.
- Addons that depend on CC: Rhino's Maven artifacts do not get GraalJS on their class path (Phase 18.6).

Builds for special cases: `-PgraaljsIsolated=false` puts the jars on the class path (Fabric) or into module layers
(NeoForge) as jar-in-jar again; on NeoForge such a jar does not start on a GraalVM JDK unless it is also built with
`-PgraaljsForGraalVM=true` (which leaves out the four modules a GraalVM JDK has itself, so that jar does not start on a
stock JDK). Verified on NeoForge.

## NeoForge and Java 25

GraalVM for JDK 25 needs a NeoForge that runs on Java 25:

- **NeoForge 21.1.9 does not** (verified): its installer ships ASM 9.5, and the server stops with "Unsupported class file
  major version 69", with or without the mod [A: the failing classes are the JDK's].
- NeoForge **21.1.185 and later** ship ASM 9.8, which reads Java 25 class files [A: not tested; the mod is built against
  21.1.9]. With ASM swapped by hand, NeoForge 21.1.9 ran on Oracle GraalVM 25.0.4 with the JIT (verified, a test hack,
  not a recommendation).

So on NeoForge: use a current NeoForge 21.1.x on GraalVM for JDK 25 [A], or stay on Java 21 without the JIT.

## JVM flags

| Flag | Why |
|---|---|
| `-Dcc-rhino.engine=graaljs` | makes GraalJS the server's default engine, overriding `default_engine` in the server config (Rhino is the default until Phase 18.7); computers may still choose their own |
| `-Xss2m` (or more) | the thread stack bounds how deep JavaScript can recurse on GraalJS: about 650 calls at the default 1 MiB without the JIT, about 3,600 with `-Xss4m` (verified). Deeper recursion is a catchable `RangeError`; nothing breaks. It also gives every other Java thread that much stack, but only as reserved address space |
| `--enable-native-access=ALL-UNNAMED` (Java 25) | Truffle loads a native library; this silences "A restricted method in java.lang.System has been called". It is only a warning |
| `-Xmx…` as usual | a GraalJS process retains about 100–175 KiB (below); the JIT needs no extra heap |

Do not lower `-XX:ReservedCodeCacheSize` below the default: with the JIT the code cache grew to about 44 MiB in the
benchmark (25–36 MiB without) [A: no limit was hit at the default].

## Limits that protect the server

Every process (a program run, the shell, a service) is a GraalJS context of its own. These limits apply per process;
the config file is `cc_rhino-server.toml`.

| Limit | Config key (default) | On GraalJS |
|---|---|---|
| String length | `js_max_string_length` (32 Mi UTF-16 units) | catchable `RangeError: Invalid string length` (`+`, `repeat`, `pad*`, `join`, `JSON.stringify`, `replace`, template strings) |
| Buffer size | `js_max_array_buffer_size` (64 MiB) | in bytes, for `ArrayBuffer`, every typed array, resizable buffers' `maxByteLength`, `SharedArrayBuffer`, `transfer`; also binary data passed to and from the host; catchable `RangeError` |
| Arguments of `apply` / spread | fixed (500,000) | catchable `RangeError` |
| Call depth | `js_max_stack_depth` is Rhino's only | the thread stack (`-Xss`, above); deeply nested source code and JSON are catchable `RangeError`s too |
| Processes per computer | `max_processes` (64) | starting another one fails with `EAGAIN` |
| CPU time | fixed: 7 s without yielding | the process is interrupted ("Too long without yielding", exit code 1), also inside a long regular expression; 1.5 s later it is closed. Only that process ends; the bios running away stops the computer, as on Rhino |
| Heap | none per process (best effort) | when the old generation stays above 85 % of its maximum for three checks (2 s apart), the GraalJS process that allocated the most in the last 10 s (at least 16 MiB) is killed like `SIGKILL`; nobody is killed when the pressure does not come from GraalJS. Allocation is not retention, so it can hit a process that churns garbage instead of one that leaks |

`max_processes` × about 175 KiB is the baseline heap of a full computer (64 × 175 KiB ≈ 11 MiB), plus what the programs
keep.

## What to expect without the JIT

Benchmark harness (#83, Ryzen 9 5900X; median ms per iteration after warm-up, ratio vs. the Rhino interpreter on a stock
JDK; verified):

| workload | Rhino interpreter | GraalJS, stock JDK | GraalJS + JIT, GraalVM 25.0.4 |
|---|---|---|---|
| `util` | 45.6 | 36.1 (0.79) | 2.33 (0.05) |
| `shell` | 50.3 | 27.4 (0.55) | 1.17 (0.02) |
| `vi` | 16.8 | 9.3 (0.55) | 0.13 (0.01) |
| `json` | 3.65 | 6.10 (1.67) | 3.83 (1.05) |
| server tick, 200 computers | 47.7 | 26.9 (0.56) | 1.20 (0.03) |
| heap per process with its prelude | 970 KiB | 117 KiB | 117 KiB |
| cold start: JVM → first result | 599 | 1 376 | 1 548 |

In the mod (`GraalJSStartBenchmark` and `ProgramStartBenchmark`, `CC_RHINO_BENCHMARK=1`, stock JDK 25, interpreter
only, Phase 18.6): a process starts in about 2.5 ms without modules and retains about 100 KiB while alive; one that
imports `path`, `events`, `util`, `os`, `config`, `term` & co. starts in 5.5–7 ms (42 ms before the ROM's start path
and the module loader's ROM cache were fixed) and retains about 300 KiB. A program typed into bash takes 6–8 ms from
the shell to its end (Rhino: 1 ms; Phase 18.6c). Pass `-PnoCoverage` to Gradle when measuring: the coverage agent slows class
loading down. See [Writing fast programs](fast_programs.md) for what that means for programs.

The JIT costs background CPU while it compiles (109 s of compiler threads in the benchmark's workloads JVM, 14 s in the
tick JVM), and steady state is reached after 1–2 s of a workload.

## Docker and server installers

- [A, reported, not checked]: the itzg `docker-minecraft-server` images with Oracle Linux GraalVM are said to break the
  Forge / NeoForge installer. Install the server with a normal JDK image first, then run it on the GraalVM image.
- Changing the image changes the JDK: check the `Truffle runtime:` log line after every image update, and rebuild the
  mod for the new GraalVM version if it says `Interpreted`.
