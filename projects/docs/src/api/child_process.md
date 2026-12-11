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

## ChildProcess {#ChildProcess}

A program started with `spawn`: its pid, its terminal, the pipes to its input and from its output and error output
(where they are pipes), its exit code or the signal that ended it once it ended, and a way to send it a signal. It
emits `exit` and then `close`, with the exit code and the signal, when the program ends.

## SpawnOptions {#SpawnOptions}

<!-- seed -->
- `cwd` (string, optional): The child's working directory (default: the parent's).
- `stdio` (`StdioOption`, optional): The child's streams (default 'pipe' for spawn/exec/execSync, 'inherit' for spawnSync).
- `detached` (boolean, optional): Run the child in a session of its own, without a controlling TTY (no signals from the parent's TTY).
- `env` (`Record<string, string>`, optional): Environment variables for the child (and its children), over the parent's.

## SpawnSyncOptions {#SpawnSyncOptions}

<!-- seed -->
- `input` (`string | Uint8Array`, optional): What the child reads on a piped stdin (spawnSync, execSync); its stdin ends after it.
- `maxBuffer` (number, optional): The most characters collected from a piped stdout or stderr (spawnSync, execSync, exec; default 1 MiB, as in Node). Beyond it the child is killed (SIGTERM) and the error is ERR_CHILD_PROCESS_STDIO_MAXBUFFER.
- `cwd` (string, optional): The child's working directory (default: the parent's).
- `stdio` (`StdioOption`, optional): The child's streams (default 'pipe' for spawn/exec/execSync, 'inherit' for spawnSync).
- `detached` (boolean, optional): Run the child in a session of its own, without a controlling TTY (no signals from the parent's TTY).
- `env` (`Record<string, string>`, optional): Environment variables for the child (and its children), over the parent's.

## SpawnSyncResult {#SpawnSyncResult}

<!-- seed -->
- `pid` (number)
- `status` (`number | null`): The exit code, or null if the program could not be started or a signal ended it.
- `signal` (`string | null`)
- `stdout` (string): What the child wrote (a piped stdout / stderr; '' otherwise).
- `stderr` (string)
- `error` (`Error`, optional): Why the program could not be started (ENOENT).

## RunOptions {#RunOptions}

<!-- seed -->
- `tty` (`TTY | TtyHandle`, optional): The TTY to run on (default: the caller's streams).
- `cwd` (string, optional): The working directory (default: the caller's).
