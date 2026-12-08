# GraalJS in the mod: prototype and mod-loader check (#83)

The prototype lives on the branch `experiment/graaljs-mod` (based on `phase17` at ba6f2b1df). It runs a computer on
GraalJS instead of Rhino when the server is started with `-Dcc-rhino.engine=graaljs`; Rhino stays the default. It is a
feasibility check for bundling and loading GraalJS in NeoForge and Fabric, not a port of the runtime: there is no ROM,
no event loop, no async and no replacement for Rhino's continuations.

Every claim is marked **verified** (observed in a run, with the log line or the number) or **assumed** (not tested).

## What the prototype contains

| Piece | Where (on `experiment/graaljs-mod`) |
|---|---|
| `GraalJSMachine` (an `IMachine`): one shared `Engine`, one sandboxed `Context` per computer, timeout → `context.close(true)` | `projects/core/src/main/java/dan200/computercraft/core/engine/graal/GraalJSMachine.java` |
| `GraalBridge`: native modules and returned objects as `ProxyObject`s of `ProxyExecutable`s, Java ⇄ JS value copies, `ScriptException` → JS `Error` with its properties (`code`) | `…/engine/graal/GraalBridge.java` |
| Minimal bios: `console`, `require` of the native modules, facts about the computer, runs `/startup.js` | `projects/core/src/main/resources/dan200/computercraft/core/engine/graal/bios.js` |
| Engine switch (`-Dcc-rhino.engine=graaljs`) | `ServerContext.luaMachine` in `projects/common/…/shared/computer/core/ServerContext.java` |
| Dependencies: 12 GraalJS jars listed one by one (the `js-community` POM must not reach the classpath, see below) | `gradle/libs.versions.toml` (`graaljs = "25.6.5.1"`, bundle `graaljs`), `projects/core/build.gradle.kts` |
| Bundling: NeoForge `jarJar`, Fabric `include` (both non-transitive, every jar listed) | `projects/forge/build.gradle.kts`, `projects/fabric/build.gradle.kts` |
| Core tests: bios + `/startup.js` with `internal/fs` / `internal/system`, sandbox, no host class lookup, runaway script stopped | `projects/core/src/test/java/…/engine/graal/GraalJSMachineTest.java` |
| Gametest `graaljs_test.boots` and runs `gametestGraal` (NeoForge + Fabric; tag `graaljs`, `-Dcc-rhino.engine=graaljs`) | `projects/common/src/testMod/kotlin/…/gametest/GraalJS_Test.kt`, `TestHooks.kt` |

Native modules that work: every method that returns at once (`internal/fs` sync functions, `internal/system`,
`internal/screen`, TTY / pipe handles). A method that would block (`MethodResult` with a destination) throws
"`name` blocks, which the GraalJS prototype does not support yet".

Sandbox: `HostAccess.NONE`, no host class lookup or loading, `IOAccess.NONE`, no threads, processes, native,
polyglot or environment access; `js.print`, `js.load`, `js.console`, `js.graal-builtin` off. `Java` / `Packages`
cannot be removed by a stable option (`js.java-package-globals` is experimental), so the bios deletes them; without host
access they cannot reach a class anyway (verified: `noHostClassLookup`).

## Results

### Build and tests (verified)

- `./gradlew assemble`: exit 0.
- `./gradlew :core:test`: 702 tests, 1 skipped, 0 failures (Rhino default plus the 4 `GraalJSMachineTest` tests).
- `runawayScriptIsStopped`: `while (true) {}` ends with "Too long without yielding" after the computer timeout
  (the test takes about 12 s).

### Dev runs: gametest `graaljs_test.boots` (verified, JDK 25.0.5.1)

| Loader | Log | Result |
|---|---|---|
| NeoForge 21.1.9 (`:forge:runGametestGraal`) | `GraalJS engine 25.6.5.1 started in 29 ms` | "All 1 required tests passed" |
| Fabric 0.18.4 (`:fabric:runGametestGraal`) | `GraalJS engine 25.6.5.1 started in 48 ms` | "All 1 required tests passed" |

The first green run was actually Rhino: the test mod replaces the machine factory with its own (`ManagedComputers`).
`TestHooks.init` now leaves the factory alone when `cc-rhino.engine=graaljs`, and the test asserts
"CC: Rhino on GraalJS" on the screen.

### Production servers with the built jar (verified)

Dedicated servers from the official installers (NeoForge 21.1.9 from maven.neoforged.net, Fabric loader 0.18.4 +
launcher 1.1.2 from meta.fabricmc.net, Fabric API 0.116.12+1.21.1), the built jar in `mods/`,
`-Dcc-rhino.engine=graaljs -Xmx2G`, a flat world. The script places an advanced computer with id 0 whose
`/startup.js` writes `/result.txt` through `internal/fs`.

| Loader | Java | GraalJS log line | `/result.txt` |
|---|---|---|---|
| NeoForge 21.1.9 | 21.0.13.1 | `GraalJS engine 25.6.5.1 started in 32 ms` | `GraalJS startup.js ran on computer 0, clock 0.45` |
| NeoForge 21.1.9 | 25.0.5.1 | – (the server does not start, see below) | – |
| Fabric 0.18.4 | 21.0.13.1 | `GraalJS engine 25.6.5.1 started in 64 ms` | `GraalJS startup.js ran on computer 0, clock 0.5` |
| Fabric 0.18.4 | 25.0.5.1 | `GraalJS engine 25.6.5.1 started in 33 ms` | `GraalJS startup.js ran on computer 0, clock 0.5` |

- NeoForge finds the bundled jars as libraries (`Found library file "truffle-api-25.6.5.1.jar" [parent:
  cc-rhino-1.21.1-forge-1.119.0.jar, locator: jarinjar]`); Fabric lists them as nested mods
  (`org_graalvm_truffle_truffle-api 25.6.5.1` …). Verified.
- **NeoForge 21.1.9 does not start on Java 25 in production**, before any GraalJS code runs: the mixin preprocessor
  fails on `computercraft.mixins.json:DataFixersMixin` with `ClassNotFoundException:
  java.lang.invoke.StringConcatFactory` after "Unsupported class file major version 69". The production install ships
  ASM 9.5, which cannot read Java 25 class files (the dev runs work because their classpath has ASM 9.9.1). Verified
  for this jar; that it has nothing to do with GraalJS is assumed from the stack trace (the failing classes are the
  JDK's), not tested with a jar without GraalJS. Minecraft 1.21.1 targets Java 21, and so does the mod
  (`JAVA_TARGET` 21).

On Oracle GraalVM 25.0.4 (verified, details in the JIT addendum of `REPORT.md`):

| Loader | Result |
|---|---|
| Fabric 0.18.4 | starts and runs `/startup.js`, but logs `GraalJS engine 25.6.5.1 started in 34 ms (Truffle runtime: Interpreted)`: no JIT, because the bundled GraalJS does not match the JDK's compiler version |
| Fabric 0.18.4, jar built with `-PgraaljsVersion=25.0.4` | `GraalJS engine 25.0.4 started in 31 ms (Truffle runtime: Oracle GraalVM)`; Truffle compiles a hot loop in `/startup.js` (OSR, Tier 2), 10.4× more iterations in 1.5 s than the same jar on the stock JDK |
| NeoForge 21.1.9 | does not start: `ResolutionException: Module jzlib reads more than one module named org.graalvm.truffle.compiler` (the bundled `truffle-compiler` vs. the GraalVM JDK's system module) |
| NeoForge 21.1.9, jar built with `-PgraaljsVersion=25.0.4 -PgraaljsForGraalVM=true`, ASM 9.5 → 9.9.1 swapped in the launch arguments | `GraalJS engine 25.0.4 started in 24 ms (Truffle runtime: Oracle GraalVM)`; the `/startup.js` loop compiled on stack (3 × `opt done`, `<OSR>` Tier 2); 258,674 outer iterations in 1.5 s vs. 29,934 with the default jar on OpenJDK 25.0.5 (8.6×, one run each) |

### NeoForge on a GraalVM JDK (verified unless marked [A])

The GraalVM JDK 25.0.4 has four system modules that the mod also bundles (`java --list-modules` vs. `jar
--describe-module` of the 12 jars): `org.graalvm.collections`, `org.graalvm.word`, `org.graalvm.nativeimage`,
`org.graalvm.truffle.compiler`. NeoForge loads jar-in-jar libraries as modules of its own layers; their automatic
modules read both the system module and the layer's copy, so resolution fails ("Module plexus.utils reads more than one
module named org.graalvm.word" in a dev run, `jzlib` / `truffle.compiler` in production). Fabric puts the jars on the
class path, where the JDK's modules simply win, so one jar works on both JDKs there.

`-PgraaljsForGraalVM=true` (on `experiment/graaljs-mod`, `projects/forge/build.gradle.kts`) leaves the four modules out
of the NeoForge jar and of the dev runs:

| Jar | Stock JDK 25.0.5 | Oracle GraalVM 25.0.4 |
|---|---|---|
| default (all 12 jars) | dev gametest passes (GraalJS 25.6.5.1, `Interpreted`) | `ResolutionException … reads more than one module named org.graalvm.word` |
| `-PgraaljsVersion=25.0.4 -PgraaljsForGraalVM=true` | `FindException: Module org.graalvm.word not found, required by org.graalvm.truffle.runtime` | dev gametest passes: `GraalJS engine 25.0.4 started in 46 ms (Truffle runtime: Oracle GraalVM)`; production: see the table above |

Also verified after the change: the default NeoForge build still passes `:forge:runGametestGraal` on the stock JDK
(`25.6.5.1 … Interpreted`), and `:fabric:runGametestGraal -PgraaljsVersion=25.0.4 -PgraalvmHome=<GraalVM>` passes
(`25.0.4 … Oracle GraalVM`). `-PgraalvmHome` runs the `runGametestGraal` task of either loader on another JDK.

So NeoForge needs **two jars** for now. A single jar would need GraalJS outside NeoForge's module layers, e.g. the
GraalJS jars and the `engine/graal` classes in their own `URLClassLoader` (child of the mod's loader), created when
`-Dcc-rhino.engine=graaljs` is set. That is what Fabric does by accident: the JDK's modules come first and the
missing ones from the jars [A: not tried; the GraalJS jars would have to be plain resources instead of jar-in-jar, and
Truffle's `ServiceLoader` / JVMCI lookup of the compiler from an unnamed module of a child loader is untested].

**NeoForge 21.1.9 and Java 25:** production servers of 21.1.9 ship ASM 9.5 and cannot read Java 25 classes (see
above). With ASM 9.9.1 from the Gradle cache in the launch arguments (a copy of `unix_args.txt` with the five ASM jars
and the `ignoreList` changed) the same server starts on Java 25, with the default jar on OpenJDK 25.0.5 and with the
GraalVM build on Oracle GraalVM 25.0.4. NeoForge's own changelog lists "Backport to 1.21.1: Bump ASM to 9.8" for
**21.1.185** and ASM 9.10.1 for 21.1.243 (latest 1.21.1 release on maven.neoforged.net when checked: 21.1.268), so a
current 21.1.x should run on Java 25 without the hack [A: not tested, needs a new installer].

Native access on Java 25: `--enable-native-access=org.graalvm.truffle` does not help under NeoForge. The module is
not in the boot layer, so the JVM prints "Unknown module: org.graalvm.truffle specified to --enable-native-access",
and the warning "System::load has been called by com.oracle.truffle.polyglot.JDKSupport in module org.graalvm.truffle"
still appears. Only a warning.

### Jar size (verified)

| Loader | With GraalJS | GraalJS jars inside (compressed) | Without GraalJS (difference) |
|---|---|---|---|
| NeoForge | 34,475,716 B (32.9 MiB) | 29,307,082 B | ≈ 5,168,634 B (4.9 MiB) |
| Fabric | 35,051,107 B (33.4 MiB) | 29,312,605 B | ≈ 5,738,502 B (5.5 MiB) |

`icu4j` alone is about 17.2 MB of that (`META-INF/jarjar/icu4j-25.6.5.1.jar` 17,234,295 B). Whether GraalJS works
without it (`Intl`, `String.prototype.normalize`, locale-aware collation) is not tested.

### Warnings (verified)

| Run | Warning | Caller |
|---|---|---|
| Core tests (classpath, JDK 25) | `System::load has been called by com.oracle.truffle.polyglot.JDKSupport in an unnamed module … --enable-native-access=ALL-UNNAMED` | Truffle |
| Core tests, benchmark JVMs (JDK 25) | `sun.misc.Unsafe::objectFieldOffset has been called by …TStringUnsafe` / `…NodeClassImpl$NodeFieldData` | Truffle |
| NeoForge dev (JDK 25) | `System::load has been called by com.oracle.truffle.polyglot.JDKSupport in module org.graalvm.truffle … --enable-native-access=org.graalvm.truffle` | Truffle, loaded as the named module `org.graalvm.truffle` |
| Fabric dev / production (JDK 25) | `System::load has been called by com.sun.jna.Native in an unnamed module … ALL-UNNAMED`; Unsafe from guava | not Truffle (see below) |
| Every Java 21 run | no restricted-method warnings | – |

The JDK prints the restricted-method warning once per module and the Unsafe warning once per JVM. On Fabric everything
is in the unnamed module and JNA (Minecraft) is the first caller, and on every loader a launcher or guava is the
first Unsafe caller, so the absence of a Truffle line there does not mean Truffle is not using them (assumed, from the
core-test and benchmark JVMs, where Truffle is the first caller). To be quiet on Java 25, a server would add
`--enable-native-access=org.graalvm.truffle` (NeoForge) or `--enable-native-access=ALL-UNNAMED` (Fabric). The Unsafe
warnings cannot be switched off for Truffle alone (`--sun-misc-unsafe-memory-access=allow` silences them for the whole
JVM).

### Bugs found and fixed on the way (verified)

- Fabric crashed at start with `error reading …/js-community-25.6.5.1.pom` / "zip END header not found": the POM
  dependency put the `.pom` file on the runtime classpath, which Knot opens as a jar. Fix: depend on the 12 jars, not
  on the POM. After the fix the NeoForge (`gametestGraalLegacyClasspath.txt`) and Fabric (`argFiles/runGametestGraal`)
  classpaths each have 12 GraalVM jars and no `.pom`.
- Fabric: `{ isTransitive = false }` on catalog dependencies fails ("Minimal dependencies are immutable"); string
  coordinates are used instead.
- NeoForge `gametestGraal`: `NoClassDefFoundError kotlin/jvm/internal/Intrinsics` (the test mod failed to load, but
  Gradle still exited 0). The run's additional runtime classpath has to be added like the other gametest runs'.

### Coexistence with another mod that bundles GraalJS / Truffle

**How likely is a clash? Likely enough to plan for.** Several Minecraft mods ship GraalJS today (verified from their
pages and sources, 2026-12-08; download counts and versions change):

| Mod | What it ships | Notes |
|---|---|---|
| Integrated Scripting (CyclopsCore, Forge/NeoForge/Fabric) | GraalJS, relocated | 1.20.1-1.0.16 changelog: "Tweak relocation of GraalVM to fix incompatibilities", "fixes incompatibilities with Cobblemon and JsMacros", "update to Graal 25.0.1" |
| "Graal" (`modrinth.com/mod/graal`, `ZZZank/graalmc`, Fabric/Forge/NeoForge, 1.20.1–26.2) | a library mod with GraalJS 25.5 (`polyglot` + `js`), **relocated** `org.graalvm` → `graal.graalvm` and `com.oracle.svm` → `graal.svm` with the Shadow plugin ("certain `org.graalvm.xxxx` jars are bundled in GraalVM (JVM), relocate to prevent conflict"); a mixin makes Truffle fall back to its interpreter instead of crashing on a GraalVM with another compiler version | relocation is how it avoids the module clash we hit |
| "GraalJS" (`modrinth.com/mod/graaljs`, `An-Mao/MC-GraalJS`, Forge/NeoForge) | a library mod "to facilitate other mods using GraalJS without needing to package it separately", versions like `24.2.1` | warns that a JDK including GraalJS (such as GraalVM) may cause errors and offers a "lite" packaging for that |
| JsMacros, Cobblemon | named by Integrated Scripting as incompatible before its relocation change | whether they bundle Truffle themselves, and which version, was not found [A] |

What happens with two copies:

- **Both unrelocated (like our prototype), different versions:** NeoForge's JarJar and Fabric's nested mods load one
  copy per artifact, by default the highest version [A: NeoForge docs describe version negotiation within ranges; our
  jar declares exact versions and the runtime rule for two mods was not found in official docs]. Truffle, polyglot and
  the language jars check that their versions match, so the losing mod runs on jars of another version and fails at
  engine creation [A], unless both use the same version. Under NeoForge, a split (some jars from one mod, some from the
  other) would end in the same "reads more than one module" error or a version-check failure [A].
- **One relocated (Integrated Scripting, "Graal") and ours unrelocated:** no class or module clash, both run [A: it is
  the purpose of the relocation, and Integrated Scripting's changelog says it fixed its clashes this way; not tested
  with our jar].
- **With the JIT:** even when we win, the winning version must still match the GraalVM JDK. A newer GraalJS from another
  mod means `Truffle runtime: Interpreted` (verified for a version mismatch in general).

Would relocating our own GraalJS help? Against other mods and the NeoForge module clash, yes [A]. But it most likely
**loses the JIT**: the GraalVM compiler implements the interfaces of the JDK's `org.graalvm.truffle.compiler` module and
is found through JVMCI / libgraal under the original class names, which a relocated runtime no longer uses [A: from
how the lookup works and from graalmc's own fallback mixin; not tested]. The interpreter would stay.

Options, in the order I would consider them:

1. **Check at startup and log clearly** (cheap, independent of the rest): log the GraalJS version, the Truffle runtime
   name, the JDK, and when the runtime is `Interpreted` on a GraalVM JDK, the version that would be needed; fall back
   to Rhino with a clear message if the engine cannot be created. Partly done (`Truffle runtime:` in the log).
2. **Two builds** (verified to work): the default jar relocated or not, plus a "GraalVM" build pinned to one GraalVM
   release, unrelocated, for servers that want the JIT. Clashes with other GraalJS mods remain possible in the GraalVM
   build [A].
3. **Own class loader** for GraalJS (see "NeoForge on a GraalVM JDK"): one jar, no module clash, isolated from other
   mods' copies too [A: not tried].
4. **Depend on a shared GraalJS library mod** instead of bundling: one copy for all mods, but its version decides
   whether the JIT can work, and the existing library mods relocate (no JIT) or have few users [A].

## Trying it in game

Dev client or server (NeoForge or Fabric), from the repository root:

```sh
./gradlew :forge:runGametestGraal      # or :fabric:runGametestGraal: boots a computer on GraalJS, test graaljs_test.boots
```

For a normal game, add `-Dcc-rhino.engine=graaljs` to the JVM arguments of the `client` / `server` run (or a real
server's `user_jvm_args.txt` / `java …` line), place a computer, write `/startup.js` on its drive (e.g. in
`<world>/computercraft/computer/<id>/startup.js`) and turn it on. The screen shows "CC: Rhino on GraalJS …", the native
modules, the root directory, and whatever `/startup.js` prints with `console.log`. `require('internal/fs')`,
`require('internal/system')` and the other `internal/*` modules work as long as the function does not block.
