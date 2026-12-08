# parallel

Green threads: `import parallel from 'parallel'`.

- `spawn(fn)` starts a thread and returns it; `waitForAll(...fns)`, `waitForAny(...fns)`, `waitForN(n, ...fns)` run
  functions side by side and block until they are done.
- A thread may block (sleep, turtle moves, peripheral calls) without stopping the others.
- `stop(thread)`, `isAlive(thread)`, `getError(thread)`.
