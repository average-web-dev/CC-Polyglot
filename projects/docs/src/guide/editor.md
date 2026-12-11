---
title: Writing programs in your editor
description: Type checks and documentation on hover in VS Code, WebStorm and other editors, with the @cc-polyglot/types package.
languageSwitch: false
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Writing programs in your editor

Programs for CC: Polyglot computers can be written outside the game, in TypeScript or JavaScript, with the editor's
type checks and the documentation of every function on hover. The types come as an npm package, `@cc-polyglot/types`,
whose version is the mod's: install the one that matches the mod on your server.

## Setting up a project

```sh
npm init -y
npm i -D @cc-polyglot/types typescript
```

`tsconfig.json`:

```json
{
  "extends": "@cc-polyglot/types/tsconfig.json",
  "compilerOptions": { "outDir": "dist" },
  "include": ["src"]
}
```

The base config has the settings the mod's own ROM is compiled with (`module: preserve`, `esModuleInterop`,
`isolatedModules`, `strict`, the ES2024 library without DOM) and lists the package in `types`. A config of your own
needs `"types": ["@cc-polyglot/types"]`: unlike an `@types/…` package, a scoped package is not included on its own.
Listing `types` also keeps `@types/node` out, if another package pulled it in: Node's `Buffer`, `require` and
`process` are not the computer's.

Plain JavaScript gets the same help with `"allowJs": true, "checkJs": true` (or a `jsconfig.json` with the same
content).

## What is typed

- Every module a program can load, in each style: `import fs from 'fs'`, `import { readFileSync } from 'fs'`,
  `import * as fs from 'fs'`, `const fs = require('fs')`, and each module's `/promises` flavour
  (`import { readFile } from 'fs/promises'`).
- The globals: `process`, `console`, the timers, `fetch`, `URL`, `TextEncoder`, `structuredClone`, … (see
  [Globals](../api/globals.md)). `Buffer`, `document` and other Node or browser globals the computer does not have are
  type errors.
- Events: `system.on('redstone', (side, strength) => …)` knows each event's arguments (`EventMap`). Events of your own
  are typed by adding them to `CustomEventMap`:

  ```ts
  declare global {
      interface CustomEventMap { score: [player: string, points: number] }
  }
  ```

- Devices: `peripheral.find('monitor')` returns monitors, `peripheral.wrap('/dev/printer0')` a printer.

The native `internal/…` modules are typed too, as the public types build on them; they are internal, so use the
public modules.

`turtle`, `pocket` and `commands` exist only on their device and throw `MODULE_NOT_FOUND` elsewhere. They are always
typed; a program meant for any device loads them in a `try` (`let turtle: typeof import('turtle') | undefined`).

## Running the program

`tsc` writes JavaScript the computer runs as it is (native ES modules, nothing lowered). Copy `dist/` into the
computer's folder in the world save, `<world>/cc_polyglot/computer/<id>/`, and run the program from the shell. A
program exports `main(args, cwd)` or just has top-level code. The modules are described in the
[API reference](../api/index.md), and by `man` on the computer.
