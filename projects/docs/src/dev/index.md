---
title: Development
description: "Building, testing and understanding CC: Polyglot's code."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Development
CC: Polyglot is at an early stage and changes quickly, so **outside contributions are not accepted yet**: please do not
open pull requests for now, not even for open issues. Bug reports and feedback are welcome as
[issues](https://github.com/average-web-dev/CC-Polyglot/issues/new/choose); the issue templates say what to include.
Once things are more stable, contributions will be very welcome.

These pages describe how to build and test the mod yourself, and how it works inside:

- [Building and running](building.md): set up, build, run in game, work on the ROM with live reload.
- [Testing](testing.md): the test suites and how they boot a computer.
- [Architecture](architecture.md): the projects, the layers of the runtime, the loaders.
- [The runtime model](runtime.md): processes, the kernel, modules, events, blocking calls and values.
- [Types and the compiler](types.md): the generated TypeScript types, the types package and the TypeScript pipeline.
- [The documentation website](documentation.md): this site, its generated API and program references and their checks.

The plans live in the repository: `JS_MIGRATION.md` (the open phases and their checklists),
`JS_API_REDESIGN.md` (the API of each module), `JS_ROM_FEATURES.md` (the ROM's libraries and programs) and
`UPSTREAM_SYNC.md` (what was taken over from CC: Tweaked).
