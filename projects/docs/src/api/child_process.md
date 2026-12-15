---
module: child_process
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# child_process

Starting other programs from a program, as in Node.js's `child_process`: with or without waiting for them, with their
input and output connected to pipes, to the caller's own streams, to a terminal or to nothing.

Every program started is a process of its own. A bare program name is looked up on `PATH`, as the shell does. The
options say the program's working directory, its environment, text to write to its input, whether it is detached
(it then lives on in a session of its own), and its streams: each of input, output and error output connected to a
pipe, to the caller's own stream, to a terminal or to nothing. When a program ends, the programs it started in its
own session that still run get `SIGTERM`, and `SIGKILL` two seconds later.

Lua follows Lua's error style: `spawn`, `spawnSync`, `execSync` and `run` give nil and the error when the program
cannot be started (`ENOENT`) or writes more than allowed; `execSync` and `run` also when it exits with a status other
than 0, with that status as the error's `code` and `status` (and `signal`). `run` gives true otherwise, as Lua's
`os.execute`. Lua has no callback form (`exec`): `execSync` waits for a command line, `spawn` runs one without waiting.
Lua's own `os.execute` and `io.popen` run a command line through bash too: `os.execute` waits for it with the
program's streams, `io.popen` gives its output to read (or its input to write) as a file whose `close` waits for it.
Both say how it ended as Lua does: true, or nil and then `"exit"` with the status or `"signal"` with the signal's
number (a command bash ran that a signal ended is a status of 128 plus the number, as in a shell).

## spawn {#spawn}

Starts a program with arguments. One form returns at once with the started process (`ChildProcess`). The other waits
for the program to end and gives its pid, its exit code or the signal that ended it, what it wrote to its output and
error output, and the error if it could not be started.

## exec {#exec}

Runs a command line through the shell (`bash -c`) and collects what it writes. One form returns at once and calls a
function with the error (when the command failed), the output and the error output; the other waits and gives the
output, failing when the command does.

## run {#run}

Runs a program and waits for it, as the shell runs a command: with the caller's input and output streams, or on a
terminal it is given, and in a working directory it is given. Gives the program's exit code; fails with `ENOENT` when
there is no such program. An extension of the computer.

## SpawnOptions {#SpawnOptions}

How a child program is started.

- `cwd` (string, optional): the child's working directory; the parent's if not given.
- `stdio` (string, terminal or list, optional): where the child's standard streams go: `pipe` (to the parent),
  `inherit` (the parent's), `ignore`, a terminal, or a list with one of these per stream; `pipe` for `spawn`, `exec`
  and `execSync`, `inherit` for `spawnSync` if not given.
- `detached` (boolean, optional): run the child in a session of its own, without a controlling terminal, so the
  parent's terminal sends it no signals.
- `env` (object of strings, optional): environment variables for the child (and its children), over the parent's.

## SpawnSyncOptions {#SpawnSyncOptions}

How a child program is started and waited for.

- `input` (string or bytes, optional): what the child reads on a piped standard input; the input ends after it.
- `maxBuffer` (number, optional): the most characters collected from a piped standard output or error; 1 MiB if not
  given. Beyond it the child is ended with `SIGTERM` and the call fails with `ERR_CHILD_PROCESS_STDIO_MAXBUFFER`.
- `cwd` (string, optional): the child's working directory; the parent's if not given.
- `stdio` (string, terminal or list, optional): where the child's standard streams go: `pipe` (to the parent),
  `inherit` (the parent's), `ignore`, a terminal, or a list with one of these per stream; `pipe` for `spawn`, `exec`
  and `execSync`, `inherit` for `spawnSync` if not given.
- `detached` (boolean, optional): run the child in a session of its own, without a controlling terminal, so the
  parent's terminal sends it no signals.
- `env` (object of strings, optional): environment variables for the child (and its children), over the parent's.

## SpawnSyncResult {#SpawnSyncResult}

How a child program that was waited for ended.

- `pid` (number): the child's process id.
- `status` (number, or nothing): its exit code; nothing if it could not be started or a signal ended it.
- `signal` (string, or nothing): the signal that ended it, such as `SIGTERM`; nothing if it exited.
- `stdout` (string): what it wrote to a piped standard output; empty otherwise.
- `stderr` (string): what it wrote to a piped standard error; empty otherwise.
- `error` (error, optional): why it could not be started, such as `ENOENT` for a program that does not exist.

## RunOptions {#RunOptions}

Where `run` runs a program.

- `tty` (terminal, optional): the terminal to run it on; the caller's streams if not given.
- `cwd` (string, optional): its working directory; the caller's if not given.
