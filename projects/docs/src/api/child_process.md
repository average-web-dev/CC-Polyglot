---
module: child_process
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# child_process

<!-- seed -->
Starting programs, as in Node: `import { spawn, spawnSync, exec, execSync, run } from 'child_process'`.

- `spawn(program, args, options)` returns a `ChildProcess` (`stdout`, `stderr`, `stdin`, `pid`, `kill(signal)`,
  `'exit'` / `'close'` events).
- `spawnSync(program, args, options)` waits: `{ status, signal, stdout, stderr, error }`.
- `exec(line, callback)` and `execSync(line)` run a command line through `bash -c`.
- `run(program, args, { tty?, cwd? })` runs a program with the caller's streams and returns its exit code.

On GraalJS a child is a process of its own; its streams are handed over as TTYs, native pipes or files (another
stream is bridged through a pipe). Children of its own session that are still running end with it: SIGTERM, then
SIGKILL 2 s later if they are still running; detached ones live on.

Options: `cwd`, `env`, `input` (written to stdin), `detached`, and `stdio`: `'pipe'`, `'inherit'`, `'ignore'`, one per
stream (`['pipe', 'inherit', 'inherit']`) or a TTY. A bare name is looked up on `PATH`.

## spawn {#spawn}

<!-- seed -->
Start a program (a path, or a name on the PATH) and return at once.

## exec {#exec}

<!-- seed -->
Run a command line through `bash -c` and collect its output.

## run {#run}

<!-- seed -->
Run a program and wait for it, as the shell does (with the caller's streams unless `options.tty` names a TTY);
returns its exit code, throws ENOENT if there is none. A CC extension (`spawnSync`, reduced to the exit code).

## ChildProcess {#ChildProcess}

<!-- seed -->

