---
module: process
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# process

<!-- seed -->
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

## stdin {#stdin}

<!-- seed -->
The program's stdin, stdout and stderr: its TTY (isTTY true), or pipes and files (a child with stdio 'pipe', a
service: stdin empty, stdout / stderr appended to its log).

## stdout {#stdout}

<!-- seed -->


## stderr {#stderr}

<!-- seed -->


## argv {#argv}

<!-- seed -->
`["bash", "/path/to/program.js", ...args]` for a program (`argv.slice(2)` are its arguments).

## argv0 {#argv0}

<!-- seed -->


## execArgv {#execArgv}

<!-- seed -->


## env {#env}

<!-- seed -->
Environment variables (`PATH` lists the program directories, not `require.paths`, the module search path).

## platform {#platform}

<!-- seed -->


## pid {#pid}

<!-- seed -->
The id of the running program (0 outside of a program).

## ppid {#ppid}

<!-- seed -->
The id of the program that started it (0: the OS).

## exitCode {#exitCode}

<!-- seed -->
Exit code of the running program; set by `exit(code)`.

## cwd {#cwd}

<!-- seed -->
The program's working directory (a child starts in its parent's; chdir() does not move the parent).

## chdir {#chdir}

<!-- seed -->
Change the working directory; throws ENOENT / ENOTDIR like Node.

## exit {#exit}

<!-- seed -->
End the running program with `code` (default `exitCode`, else 0). It throws a signal that unwinds the program,
which the shell catches; outside of a program (shell, bios) it shuts the computer down.

## kill {#kill}

<!-- seed -->
Send a signal (system.Signal, or its name as in Node) to the program `pid` (see system.processes()), or to every
program of the process group `-pid`. Without listeners for it a signal has its default action: SIGTERM (the
default; exit code 143, "Terminated"), SIGINT (130), SIGHUP, SIGQUIT, SIGUSR1/2 end the program wherever it is
blocked; SIGKILL ends it and its process.on('exit') listeners do not run; SIGSTOP / SIGTSTP stop it until
SIGCONT. A program listening with process.on('SIGTERM', …) gets the call instead. Signal 0 only checks that `pid`
runs. Throws ESRCH if there is no such program, EPERM for the root process (pid 0), ERR_UNKNOWN_SIGNAL for others.

## on {#on}

<!-- seed -->
Call `listener` with the exit code when the program has ended (its code returned and nothing keeps it alive,
process.exit(), a failure or Ctrl+C), as in Node. Listeners run synchronously, before the TTY is restored (raw
mode, mouse, bracketed paste, the alternate screen; that needs no listener); they may set `exitCode` or call
`exit(code)` to change the code.

Signal events ('SIGTERM', 'SIGINT', 'SIGHUP', 'SIGQUIT', 'SIGUSR1', 'SIGUSR2', 'SIGTSTP', 'SIGCONT'; Ctrl+C is
SIGINT, Ctrl+Z SIGTSTP): a listener replaces the signal's default action (see kill()) and runs in the program's
context, called with the signal's name. SIGKILL and SIGSTOP cannot be listened to (EINVAL).

## addListener {#addListener}

<!-- seed -->


## once {#once}

<!-- seed -->


## off {#off}

<!-- seed -->


## removeListener {#removeListener}

<!-- seed -->


## listenerCount {#listenerCount}

<!-- seed -->


## nextTick {#nextTick}

<!-- seed -->
Run `callback` as a microtask.

## hrtime {#hrtime}

<!-- seed -->
`[seconds, nanoseconds]` (millisecond resolution), optionally relative to an earlier value.

## uptime {#uptime}

<!-- seed -->
Seconds since the computer started.

## emitWarning {#emitWarning}

<!-- seed -->
Print `"<type>: <message>"` to stderr.
