---
module: process
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# process

The running program: its arguments, environment, working directory, standard streams and exit code, the signals it
receives and how it ends. The module follows Node.js's `process`; it is also available as a global value.

Every program is a process of its own. Its environment is its own copy (a program it starts gets a copy too), and
changing its working directory does not move the program that started it.

## stdin {#stdin}

The program's standard input. On a terminal it is the terminal's keyboard, with its size, raw mode (keys one by one,
as key events) and the other features of a terminal stream (see `tty`). A program started with pipes reads from a
pipe; a service reads nothing.

## stdout {#stdout}

The program's standard output: its terminal, a pipe or a file. On a terminal it also tells the size of the screen
and reports when it changes.

## stderr {#stderr}

The program's standard error output, for messages and errors: like `stdout`, its terminal, a pipe or a file (for a
service, its log).

## argv {#argv}

The program's command line: the shell's name, the program's absolute path, then the arguments it was given. The
arguments alone start at the third entry.

A Lua program has its arguments as Lua's own `arg` too (`arg[1]` the first, `arg[0]` the program's path) and as its
chunk's `...`.

## argv0 {#argv0}

The first entry of the command line, the name the program was started under (`bash` for a program run from the shell).

## execArgv {#execArgv}

The options of the runtime itself. Always empty: a computer's runtime takes no options.

## env {#env}

The environment variables of the program, as names and text values. `PATH` lists the directories the shell looks for
programs in; modules are found through a separate search path. Changes affect only this program and the programs it
starts afterwards.

## platform {#platform}

The name of the platform the program runs on: always `computercraft`.

## pid {#pid}

The id of the running program's process (0 for the root process: init and the OS).

## ppid {#ppid}

The id of the process that started the program (0 when the OS started it).

## exitCode {#exitCode}

The code the program will end with when it ends on its own. Unset means 0; `exit` without a code uses it.

## cwd {#cwd}

The program's working directory, the base of its relative paths. A program starts in the working directory of the
program that started it.

## chdir {#chdir}

Changes the program's working directory. Fails with `ENOENT` for a missing path and `ENOTDIR` for a file.

## exit {#exit}

Ends the program at once with the given code (or `exitCode`, else 0), from wherever it is called: its main code, a
callback, a timer. The functions waiting for the program's end (the `exit` event) still run.

## kill {#kill}

Sends a signal to a process, or to every process of a process group (a negative id). The signal is a number or its
name (`SIGTERM`, the default, `SIGINT`, `SIGKILL`, …; the numbers are in `system.Signal`).

A program that listens for the signal gets it instead of its default action. Otherwise the signal does what it does in
Linux: most end the program with code 128 plus the signal's number (`SIGTERM`: 143), `SIGKILL` ends it without
running its `exit` listeners, `SIGSTOP` and `SIGTSTP` stop it until `SIGCONT`. Signal 0 only checks that the process
exists. Fails with `ESRCH` when there is no such process, `EPERM` for the root process and `ERR_UNKNOWN_SIGNAL`
for a signal that does not exist.

## on {#on}

Calls a function when an event of the program happens:

- `exit`: the program has ended, because its work ran out, it called `exit`, it failed or it was interrupted. The
  function gets the exit code, runs synchronously before the terminal is restored, and may still change the code.
- a signal (`SIGINT`, `SIGTERM`, `SIGHUP`, `SIGQUIT`, `SIGUSR1`, `SIGUSR2`, `SIGTSTP`, `SIGCONT`; Ctrl+C sends
  `SIGINT`, Ctrl+Z `SIGTSTP`): the function replaces the signal's default action and gets the signal's name.
  `SIGKILL` and `SIGSTOP` cannot be listened for (`EINVAL`).

## addListener {#addListener}

The same as `on`.

## once {#once}

Like `on`, but the function is called at most once.

## off {#off}

Stops calling a function that `on` or `once` registered for an event. A signal without functions left gets its
default action back.

## removeListener {#removeListener}

The same as `off`.

## listenerCount {#listenerCount}

How many functions are registered for an event.

## nextTick {#nextTick}

Calls a function, with the given arguments, as soon as the code running now has finished, before timers and events.

## hrtime {#hrtime}

The current time in seconds and nanoseconds, for measuring how long something takes; given an earlier result, the
time since then. The resolution is a millisecond. A second form gives the time as one large integer of nanoseconds.

## uptime {#uptime}

The time since the computer started, in seconds.

## emitWarning {#emitWarning}

Prints a warning to the program's standard error output: its type (default `Warning`), an optional code and the
message.
