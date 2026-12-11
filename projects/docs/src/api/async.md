---
module: async
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# async

<!-- seed -->
A generator function as an async function: `import { run } from 'async'`.

- `run(function* () { let x = yield promise; … })` runs a generator, `yield` awaiting promises; it returns the promise
  of the generator's result.

TypeScript's `async` / `await` and a program's top-level `await` do the same natively. Every native module also has a
promise flavour: `require('fs/promises')`, `require('turtle/promises')`, ….

## run {#run}

<!-- seed -->
Run a generator function as an async function — the plain-JS form of a TypeScript `async` function (it is
tslib's `__awaiter`). Each `yield`ed promise is awaited: `yield` evaluates to its value, or throws
its rejection reason. Other yielded values are passed back unchanged. Resolves with the generator's return
value, or rejects with the error it throws.
