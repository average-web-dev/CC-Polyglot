# async

Promises for blocking code: `import { run, unwrap } from 'async'`.

- `run(function* () { let x = yield promise; … })` runs a generator, `yield` awaiting promises.
- `unwrap(promise)` blocks until the promise settles and returns its value (or throws).

Every native module also has a promise flavour: `require('fs/promises')`, `require('turtle/promises')`, ….
TypeScript's `async` / `await` work too.

On GraalJS `unwrap` is not available (it throws `ERR_RHINO_ONLY`): `await` the promise instead; a program may use
top-level `await`. `run` works on both engines.
