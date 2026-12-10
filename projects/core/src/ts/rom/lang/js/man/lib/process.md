# process

The running program, as in Node: the global `process` (also `import proc from 'process'`).

- `argv` (`['bash', '/path/program.js', ...args]`), `env`, `cwd()`, `chdir(dir)`, `pid`, `ppid`, `platform`.
- `exitCode`, `exit(code?)` (ends the program at once, also from a callback or another thread).
- `stdin`, `stdout`, `stderr`: streams over the program's TTY, a pipe or a file (`isTTY` tells which).
- `on('exit', (code) => …)` runs when the program ends; `on('SIGINT' | 'SIGTERM' | …, …)` handles a signal.
- `kill(pid, signal?)`, `nextTick(fn)`, `hrtime()`, `uptime()`, `emitWarning(message, type?, code?)`.

On a TTY, `stdout.columns` / `rows` give the size; `stdin.setRawMode(true)` delivers keys one by one
(`'keydown'` events). Drawing and colours: the `term` module.

On GraalJS every program is a process of its own: `env` is the program's own copy (a child gets a copy at its
start), and a top-level `await` keeps the program alive until it settles.

## See also

`child_process`, `tty`, `term`, `system`.
