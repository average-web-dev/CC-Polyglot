# async

A generator function as an async function: `import { run } from 'async'`.

- `run(function* () { let x = yield promise; … })` runs a generator, `yield` awaiting promises; it returns the promise
  of the generator's result.

TypeScript's `async` / `await` and a program's top-level `await` do the same natively. Every native module also has a
promise flavour: `require('fs/promises')`, `require('turtle/promises')`, ….
