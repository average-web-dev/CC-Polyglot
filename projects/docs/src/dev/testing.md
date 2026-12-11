---
title: Testing
description: "The test suites of CC: Polyglot, how they boot a computer, and the TypeScript test programs."
---

<!--
SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Testing
CC: Polyglot has several test suites, each for a different layer:

- **The engine** (event loop, blocking calls, `require` and ES modules, sandbox, resource limits, …): JUnit tests in
  `projects/core/src/test/java/dev/averagewebdev/ccpolyglot/lang/js/`, run with `./gradlew :core:test`.
- **The native APIs and the ROM:** a JavaScript program runs on a real computer, without Minecraft, through
  `ComputerBootstrap` (`projects/core/src/test/java/dev/averagewebdev/ccpolyglot/core/computer/`). Longer programs,
  such as the ROM library tests that `StdioLibraryTest` runs, are TypeScript in `projects/core/src/test/ts/`.
  `TerminalHarness` boots the real bios, OS and bash, types keys and reads the screen. Also part of
  `./gradlew :core:test`.
- **Every language:** the conformance suite runs one list of cases for every installed language (see
  [below](#conformance-suite)). Part of `./gradlew :core:test`.
- **In game:** blocks, turtles and peripherals are tested with [Minecraft's gametest
  framework](https://www.youtube.com/watch?v=vXaWOJTCYNg) (`projects/common/src/testMod`), often with a program from
  `projects/common/src/testMod/ts/computer/tests/` on a computer of the test structure. `./gradlew runGametest` runs
  them on both loaders (`:forge:runGametest` / `:fabric:runGametest` for one), `runGametestWithCCTweaked` with
  CC: Tweaked installed next to the mod.
- **The types:** `:common:checkTsTypes` compares the generated declarations with the checked-in copy,
  `:types-package:test` type-checks an example project against the packed npm package (see
  [Types and the compiler](types.md)).
- **The documentation:** `:docs:buildDocs` builds this site and fails on a dead link.
  `:docs:checkDocs` type-checks every ` ```ts ` / ` ```js ` block of the pages against the `@cc-polyglot/types`
  package. Add `no-check` to a fence's info string for a block that is not meant to compile (a data shape, a
  fragment), and `file=<path>` to make a block a file that the page's other blocks can import.

Most tests are written in Java with [JUnit](https://junit.org/junit5/), some properties with
[jqwik](https://jqwik.net/); the gametests are Kotlin.

## Conformance suite
`ConformanceSuite` (`projects/core/src/test/java/dev/averagewebdev/ccpolyglot/conformance/`) runs one list of cases for
every `LanguageProvider` installed in the test: JS, Lua and the test language `lang.test`. The cases are the constants of
`ConformanceCase`, each with its contract in its Javadoc: value round trips per `ScriptValue` kind, errors per kind,
blocking calls and promises, native events, the process (arguments, exit code, uncaught errors, the caller), signals
and job control, resource limits, the watchdog, the heap guard and escape attempts.

Each case runs on a fresh computer (`CaseRun`). The root does nothing; Java plays the parent through the kernel: it
starts the program with native pipes as its streams, sends and receives kernel messages, sends signals, takes the
child's statuses and runs a watchdog with short steps. The outcome is read only from what every language has: the exit
code and signal, stdout and stderr, and kernel messages. The native test module `conformance` (`ConformanceAPI`)
raises the errors and blocks.

A language answers every case through a `ConformanceLanguage`, registered in the test resources'
`META-INF/services`: the files to put on the computer, and for each case a program or `NotApplicable(reason)`. A case
without an answer, or a provider without a `ConformanceLanguage`, fails; a case that does not apply is skipped in
JUnit with its reason, and the reasons are listed in JS_MIGRATION. JS programs are TypeScript in
`projects/core/src/test/ts/conformance/` (`JsConformance`) and run through the ROM's launcher like any program. Lua's
are in the test resources next to `lang/lua/LuaConformance`: `lib.lua`, what they share, is put in front of each one,
as Lua has no loader for its own files before CraftOS. The test language's are Java lambdas (`TestConformance`).

A new case: a constant in `ConformanceCase` with its contract, and a program (or a reason) in every language.

## Test fixtures
Some projects have a `testFixtures` source set next to `test` (`projects/core/src/testFixtures`): test code that the
tests of other projects use too, such as core's [Hamcrest](https://hamcrest.org/JavaHamcrest/) matchers.

Test fixtures may also hold [test interfaces](https://junit.org/junit5/docs/current/user-guide/#writing-tests-test-interfaces-and-default-methods):
a contract that every implementation of an interface must pass. `ItemContainerContract`, for example, is run against
both loaders' item containers:

```java
interface ListContract<T extends List<Integer>> {
    T newList();

    @Test
    default void testAddInsert() {
        var list = newList();
        assertTrue(list.add(123));
        assertTrue(list.contains(123));
    }
}

class ArrayListTest implements ListContract<ArrayList<Integer>> {
    @Override public ArrayList<Integer> newList() { return new ArrayList<>(); }
}
```

## Gametests
A gametest starts a Minecraft server, spawns a structure for each test and checks how the blocks in it behave. The tests
are a sequence of steps: run an action (`thenExecute`), wait some ticks (`thenIdle`) or wait for a condition
(`thenWaitUntil`). [Extension methods](https://kotlinlang.org/docs/extensions.html) on vanilla's test classes keep
them short:

```kotlin
fun Some_test(context: GameTestHelper) = context.sequence {
    thenExecute { context.setBlock(BlockPos(2, 2, 2), Blocks.AIR) }
    thenIdle(4)
    thenExecute { context.assertBlockHas(lamp, RedstoneLampBlock.LIT, false, "Lamp should not be lit") }
}
```

A test that needs a program on a computer labels the computer and puts the program into
`projects/common/src/testMod/ts/computer/tests/<label>.ts`; the computer runs it on a test bios and reports back to the
test.

## Test programs

Test programs are TypeScript too, type-checked (ROM strictness) against the ROM types and the generated `.d.ts`, and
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

## How the tests boot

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
