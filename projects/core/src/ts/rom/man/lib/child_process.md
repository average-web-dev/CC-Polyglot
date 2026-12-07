# child_process

Starting programs, as in Node: `import { spawn, spawnSync, exec, execSync, run } from 'child_process'`.

- `spawn(program, args, options)` returns a `ChildProcess` (`stdout`, `stderr`, `stdin`, `pid`, `kill(signal)`,
  `'exit'` / `'close'` events).
- `spawnSync(program, args, options)` waits: `{ status, signal, stdout, stderr, error }`.
- `exec(line, callback)` and `execSync(line)` run a command line through `bash -c`.
- `run(program, args, { tty?, cwd? })` runs a program with the caller's streams and returns its exit code.

Options: `cwd`, `env`, `input` (written to stdin), `detached`, and `stdio`: `'pipe'`, `'inherit'`, `'ignore'`, one per
stream (`['pipe', 'inherit', 'inherit']`) or a TTY. A bare name is looked up on `PATH`.
