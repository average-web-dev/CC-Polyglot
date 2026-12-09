# parallel

Green threads: `import parallel from 'parallel'`.

- `spawn(fn)` starts a thread and returns it; `waitForAll(...fns)`, `waitForAny(...fns)`, `waitForN(n, ...fns)` run
  functions side by side and block until they are done.
- A thread may block (sleep, turtle moves, peripheral calls) without stopping the others.
- `stop(thread)`, `isAlive(thread)`, `getError(thread)`.

On GraalJS (`-Dcc-rhino.engine=graaljs`) every program is a process of its own and `parallel` is not available:
its functions throw `ERR_RHINO_ONLY`. Use promises (`Promise.all`, the `/promises` modules) or start a child process
(`child_process.spawn`).
