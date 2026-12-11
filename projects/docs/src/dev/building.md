---
title: Building and running
description: Set up a development environment, build the mod, run it in game, and work on the ROM with live reload.
---

<!--
SPDX-FileCopyrightText: 2020 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Building and running

## Setting up
You need:

- a Java Development Kit 25, for example from [Adoptium](https://adoptium.net/temurin/releases?version=25);
- [Node.js](https://nodejs.org/) 20 or later: the ROM is TypeScript, type-checked with `tsc` and compiled with Babel at
  build time;
- [Git](https://git-scm.com/).

```sh
git clone https://github.com/average-web-dev/CC-Polyglot.git
cd CC-Polyglot
./gradlew build
```

The first build is slow: it downloads many dependencies and decompiles Minecraft several times. Later builds are much
faster. `./gradlew :forge:runClient` or `./gradlew :fabric:runClient` starts Minecraft with the mod on NeoForge or
Fabric. To play with it in a normal Minecraft instance, run `./gradlew assemble` and copy the jar from
`projects/forge/build/libs` (NeoForge) or `projects/fabric/build/libs` (Fabric).

## Gradle tasks

```sh
./gradlew :core:compileJava                      # core engine + APIs
./gradlew :core:test                             # all core tests
./gradlew :core:test --tests "dev.averagewebdev.ccpolyglot.lang.js.*"   # JS binding tests
./gradlew :core:processResources                 # transpiles src/ts → build/generated/romData (transpileTypeScript)
./gradlew :common:generateTsTypes                # .d.ts + module man references from @ScriptFunction javadoc → common/build/types/js
./gradlew :common:updateTsTypes                  # accept a change of the generated types (checked in)
./gradlew :types-package:test                    # pack @cc-polyglot/types, type-check the example project against it
./gradlew :docs:buildDocs                        # this website → projects/docs/build/site
./gradlew :docs:checkDocs                        # type-check the pages' code blocks
./gradlew :common:compileJava                    # turtles, peripherals, shared MC code
./gradlew runGametest                            # in-game integration tests (NeoForge + Fabric, starts a server)
./gradlew :forge:runGametestWithCCTweaked        # the gametests with CC: Tweaked installed next to us (also :fabric:)
./gradlew :forge:runClient / :fabric:runClient   # in-game testing
```

`npm run docs:dev` serves this website with live reload.

## Working on the ROM in game
The `client` and `server` run configurations (NeoForge and Fabric) set
`-Dcc-polyglot.rom-dir=projects/core/build/generated/romData`, the build laid out as the mod's `data/cc_polyglot/`.
Computers then mount `/rom` (init included) from there, read again on every boot, instead of
from the mod's resources. Keep

```sh
./gradlew :core:transpileTypeScript --continuous
```

running and `reboot` the computer after a change; only Java changes need a restart. The gametest runs and the built jar
use the resources.

## Continuous integration
CI (`.github/workflows/main-ci.yml`) is started by hand (Actions → Build → Run workflow) or by a `v*` tag, not on
every push: changes are tested locally before they are merged, and the full run comes before a release. It runs `assemble`, `test`, `runGametest` and `runGametestWithCCTweaked` on Linux
and `:core:test` on Windows. The Lua lint and the TeaVM web emulator are not run: the emulator cannot run GraalJS (its
successor is [#110](https://github.com/average-web-dev/CC-Polyglot/issues/110)), and the lint only covers its Lua
files.
