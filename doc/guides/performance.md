---
title: Getting the best performance
description: Which mod loader, JDK and mod build make computers fastest, and how to check that the JIT is active.
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Getting the best performance

::: warning Experimental
This guide is about the **GraalJS engine prototype** (#83, branch `experiment/graaljs-mod`). It is switched on with
`-Dcc-rhino.engine=graaljs`; Rhino stays the default engine. The prototype boots a computer and runs `/startup.js`, but
it has no ROM, no event loop and no blocking calls yet.
:::

Claims are marked: **verified** means observed in a run (log line or number), **[A]** means assumed, not tested. The
measurements and logs are in `benchmarks/graaljs/REPORT.md` and `MODLOADER.md` on the branch `experiment/graaljs-eval`.

## Short version

GraalJS has a JIT compiler (Truffle), but it only works on a **GraalVM JDK whose version fits the GraalJS jars inside the
mod** (not newer, and not below the minimum the GraalJS release supports). On every other JDK GraalJS runs in its interpreter.

| Setup | JavaScript speed | Status |
|---|---|---|
| **Fabric + Oracle GraalVM for JDK 25 (25.0.4) + mod built with GraalJS 25.0.4** | fastest by far: 1–5 % of the Rhino interpreter's time on ROM code | verified (production server) |
| NeoForge + Oracle GraalVM 25.0.4 + the NeoForge **GraalVM build** of the mod | the same | verified in dev runs and on a production server with ASM swapped (see [NeoForge](#neoforge)) |
| Any loader, stock JDK (Temurin, OpenJDK, …) | interpreter only: 32–91 % of the Rhino interpreter's time, less heap per computer | verified |
| Any loader, GraalVM **newer** than the mod's GraalJS, or below its minimum (25.1 for GraalJS ≥ 25.1) | interpreter only, silently | verified (GraalVM 25.0.4 + GraalJS 25.6.5.1) |

Recommendation: **Fabric on Oracle GraalVM for JDK 25, version 25.0.4, with the mod jar built for GraalJS 25.0.4.**
NeoForge works too, with the isolated build (one jar for both JDKs) or a separate GraalVM jar, and a NeoForge version
that runs on Java 25.

## Which versions fit together

Truffle checks the version of the JDK's Graal compiler against the bundled polyglot / Truffle jars when the engine
starts. With libgraal (Oracle GraalVM, GraalVM Community) the rule is, comparing major.minor (read from Truffle's code,
see `benchmarks/graaljs/GATES.md`, gate 3):

- the GraalVM must **not be newer** than the bundled GraalJS, and
- it must be at least the minimum the GraalJS release supports: **25.1** for GraalJS 25.1 and later (GraalJS 25.0.x
  accepts compilers from 23.1.2 on).

Examples:

- GraalVM 25.0.4 + GraalJS 25.0.4: the JIT is used. Verified.
- GraalVM 25.0.4 + GraalJS 25.6.5.1 (the prototype's default): 25.0 is below 25.1, so Truffle falls back to its
  interpreter without an error. Verified. The mod switches Truffle's own warning ("Version check failed …") off, so
  the [log line](#check-it-in-the-log) is the way to tell.
- GraalVM 25.6.5.1 + GraalJS 25.6.5.1, or GraalVM 25.0.5 + GraalJS 25.0.4: the JIT should be used [A: from Truffle's
  code, not tested].
- Since GraalVM 25.1, plain OpenJDK / Oracle JDK never get the JIT (Truffle changelog, 25.1).
- **Do not** set `-Dpolyglotimpl.DisableVersionChecks=true`: with mismatched versions the engine then fails to start
  (`UnsatisfiedLinkError` in libgraal) or every compilation fails. Verified in the benchmark.

The mod build pins the GraalJS version with a Gradle property:

```sh
./gradlew :fabric:assemble -PgraaljsVersion=25.0.4                               # Fabric
./gradlew :forge:assemble  -PgraaljsVersion=25.0.4 -PgraaljsIsolated=true        # NeoForge, one jar for both JDKs
./gradlew :forge:assemble  -PgraaljsVersion=25.0.4 -PgraaljsForGraalVM=true      # NeoForge, GraalVM-only build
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
`[engine] opt done … |Tier 2|` lines (verified: a loop in `/startup.js` was compiled on stack, `<OSR>`, on Fabric and
NeoForge). Remove it again afterwards; it logs every compilation.

## Fabric

The bundled GraalJS jars are nested mods that Fabric puts on the class path, where the GraalVM JDK's own Graal modules
take precedence. One mod jar works on both kinds of JDK (verified):

| Server JDK | Mod jar | Result |
|---|---|---|
| OpenJDK 21.0.13 / 25.0.5 | default (GraalJS 25.6.5.1) | runs, interpreter |
| Oracle GraalVM 25.0.4 | default (GraalJS 25.6.5.1) | runs, `Truffle runtime: Interpreted` (version mismatch) |
| Oracle GraalVM 25.0.4 | `-PgraaljsVersion=25.0.4` | runs, `Truffle runtime: Oracle GraalVM` |
| OpenJDK 25.0.5 | `-PgraaljsVersion=25.0.4` | runs, `Truffle runtime: Interpreted` |

For development, `-PgraalvmHome=<GraalVM JDK>` runs the GraalJS game test (`:fabric:runGametestGraal`,
`:forge:runGametestGraal`) on that JDK.

## NeoForge

NeoForge puts the nested jars into module layers. A GraalVM JDK already has four of them as system modules
(`org.graalvm.collections`, `org.graalvm.word`, `org.graalvm.nativeimage`, `org.graalvm.truffle.compiler`), so NeoForge
needs **two different mod jars** (verified):

| Mod jar | Stock JDK | GraalVM JDK |
|---|---|---|
| default | runs (interpreter) | does not start: `ResolutionException: Module … reads more than one module named org.graalvm.word` (or `…truffle.compiler`) |
| GraalVM build (`-PgraaljsForGraalVM=true`, leaves the four modules out) | does not start: `FindException: Module org.graalvm.word not found, required by org.graalvm.truffle.runtime` | runs, with the JIT if the versions match |
| isolated build (`-PgraaljsIsolated=true`) | runs (interpreter) | runs, with the JIT if the versions match |

The **isolated build** works on both: the GraalJS jars are plain resources in the mod jar, copied at the first start
to a private temporary directory (about 62 MiB, 0.2 s; removed when the server stops) and loaded by a class loader of
the mod's own, so the JDK's Graal modules win where they exist (verified on a production NeoForge 21.1.9 server with
ASM swapped, on OpenJDK 25.0.5 and Oracle GraalVM 25.0.4). The log then says `class loader cc-rhino-graaljs`.

### NeoForge and Java 25

GraalVM for JDK 25 needs a NeoForge that runs on Java 25:

- **NeoForge 21.1.9 does not** (verified): its installer ships ASM 9.5, and the server stops with "Unsupported class file
  major version 69". This happens with or without GraalJS [A: the failing classes are the JDK's; not tested without the
  mod].
- With ASM 9.5 replaced by ASM 9.9.1 in the launch arguments (a test hack, not a recommendation), NeoForge 21.1.9 ran
  on Oracle GraalVM 25.0.4 with the GraalVM build of the mod: `GraalJS engine 25.0.4 started in 24 ms (Truffle
  runtime: Oracle GraalVM)`, and the `/startup.js` loop was compiled (verified). The default jar ran on the stock
  JDK 25.0.5 the same way (`Truffle runtime: Interpreted`), so the hack is about NeoForge, not about GraalVM.
- NeoForge **21.1.185 and later** ship ASM 9.8 ("Backport to 1.21.1: Bump ASM to 9.8" in the NeoForge changelog; 21.1.243
  moved to ASM 9.10.1), which reads Java 25 class files [A: not tested; the mod is built against 21.1.9].

So on NeoForge: use a current NeoForge 21.1.x on GraalVM for JDK 25 [A], or stay on Java 21 (no JIT: Oracle GraalVM for
JDK 21 would need a GraalJS release matching its compiler, not tested [A]).

## JVM flags

| Flag | Why |
|---|---|
| `-Dcc-rhino.engine=graaljs` | selects the GraalJS engine (prototype) |
| `--enable-native-access=ALL-UNNAMED` (Fabric, Java 25) | Truffle loads a native library; this silences "A restricted method in java.lang.System has been called" [A: on Fabric the first caller in the log is JNA, so Truffle's own warning was not seen there] |
| none for NeoForge | `--enable-native-access=org.graalvm.truffle` does **not** work: the module lives in a mod layer, the JVM prints "Unknown module: org.graalvm.truffle specified to --enable-native-access" and the warning stays (verified). It is only a warning. |
| `-Xmx…` as usual | the JIT needs no extra heap; per computer context GraalJS retains ~120 KiB vs. ~970 KiB for the Rhino interpreter (benchmark, verified) |

Do not lower `-XX:ReservedCodeCacheSize` below the default: with the JIT the code cache grew to about 44 MiB in the
benchmark (25–36 MiB without) [A: no limit was hit at the default].

## What to expect on a stock JDK

Without the JIT (stock JDK, or a version mismatch), per benchmark workload after warm-up (verified):

- interpreter-only GraalJS needs 32–91 % of the Rhino interpreter's time on the ROM workloads (synthetic `cpu` and `json`
  are slower: 141 % / 167 %);
- precompiled Rhino (a later step of the migration plan, not in the mod yet) is faster than interpreter-only GraalJS on
  every workload except `async` (137 % vs. 32 %) and `args` (about equal);
- GraalJS keeps much less heap per computer (117 vs. 970 KiB);
- a GraalVM JDK alone makes the Rhino interpreter only 1–9 % faster (one workload 4 % slower), and interpreter-only
  GraalJS 2–26 % faster.

## Docker and server installers

- [A, reported, not checked]: the itzg `docker-minecraft-server` images with Oracle Linux GraalVM are said to break the
  Forge / NeoForge installer. Install the server with a normal JDK image first, then run it on the GraalVM image.
- Changing the image changes the JDK: check the `Truffle runtime:` log line after every image update, and rebuild the
  mod for the new GraalVM version if it says `Interpreted`.

## Other mods that bundle GraalJS

Other mods bundle GraalJS too (e.g. Integrated Scripting, the library mods "Graal" and "GraalJS"). Two different
GraalJS versions in one game do not mix: only one copy of each jar is loaded, and Truffle requires all of its jars to
have the same version [A: not tested with a second mod]. If the engine fails to start next to such a mod, the log
shows it; remove one of the mods or use Rhino. Details in `MODLOADER.md`.

## The numbers, briefly

Median ms per iteration after warm-up (benchmark harness, not the game; ratio vs. the Rhino interpreter on a stock JDK):

| workload | Rhino interpreter | Rhino compiled | GraalJS, stock JDK | GraalJS + JIT, GraalVM 25.0.4 |
|---|---|---|---|---|
| `util` | 45.6 | 17.5 (0.38) | 36.1 (0.79) | 2.33 (0.05) |
| `shell` | 50.3 | 16.4 (0.33) | 27.4 (0.55) | 1.17 (0.02) |
| `vi` | 16.8 | 6.2 (0.37) | 9.3 (0.55) | 0.13 (0.01) |
| `json` | 3.65 | 3.41 (0.93) | 6.10 (1.67) | 3.83 (1.05) |
| server tick, 200 computers | 47.7 | 20.0 (0.42) | 26.9 (0.56) | 1.20 (0.03) |
| cold start: JVM → first result | 599 | 730 | 1 376 | 1 548 |

The JIT costs background CPU while it compiles (109 s of compiler threads in the benchmark's workloads JVM, 14 s in the
tick JVM) and steady state is reached after 1–2 s of a workload.

In the game (one computer, a 1.5 s arithmetic loop in `/startup.js`, one run each, verified):

| Server | Iterations in 1.5 s |
|---|---|
| Fabric, GraalJS 25.0.4 jar, OpenJDK 25.0.5 (interpreter) | 2,713 |
| Fabric, GraalJS 25.0.4 jar, Oracle GraalVM 25.0.4 (JIT) | 28,085 (10.4×) |
| NeoForge (ASM swapped), default jar, OpenJDK 25.0.5 (interpreter) | 29,934 |
| NeoForge (ASM swapped), GraalVM build, Oracle GraalVM 25.0.4 (JIT) | 258,674 (8.6×) |

The Fabric and NeoForge rows used different loops and cannot be compared with each other.
