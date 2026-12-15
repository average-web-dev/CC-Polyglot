---
module: commands
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# commands

Minecraft commands and the world, on a command computer only: on any other computer, loading the module fails with
`MODULE_NOT_FOUND`. Commands run as the computer, with its permission level, at its position.

### Output and errors
Like a program started through `child_process`, a command has two kinds of output: its messages are its
**stdout**, its error messages its **stderr**, every line ending with a newline. A command that ran and failed is an
error with the code `ERR_COMMAND_FAILED`, carrying the command, its stdout and stderr, a `status` of 1 (as the exit
code of a failed program) and the number of objects it affected. When the server disabled command blocks, no command
runs and the error is `ERR_COMMANDS_DISABLED`.

Lua has no event form of a command (`spawn`): `exec` blocks the program, and `commands/async`'s `exec` waits in the
calling task while the program's other tasks go on. A failed command, and a server that disabled command blocks, give
nil and the error in Lua, which a program checks instead of catching it.

## exec {#exec}

Runs a command and waits for it. The result is its stdout, its stderr and the number of objects it affected (what
counts depends on the command). A command that fails throws `ERR_COMMAND_FAILED` with its output attached. The
module's promise flavour has the same `exec`, resolved with the result or rejected with the error.

## spawn {#spawn}

Starts a command and returns at once with a `CommandProcess`, like `child_process.spawn`. A command runs completely
within one server tick, so its output arrives all at once, after the call returned.

## CommandProcess {#CommandProcess}

A command started with `spawn`. Its `stdout` and `stderr` each emit the command's text as one `'data'` chunk (none
when it printed nothing) and then `'end'`; the process then emits `'exit'` and `'close'` with the exit code: 0 when
the command succeeded, 1 when it failed. By then `exitCode` and `affected` are set. `'error'` is emitted instead when
the command could not run at all (`ERR_COMMANDS_DISABLED`).

## list {#list}

The commands the computer may run, or, after a path of words, what may follow it.

## getDimension {#getDimension}

The dimension the command computer is in, such as `minecraft:overworld`.

## getBlockPosition {#getBlockPosition}

Where the command computer is: x, y and z.

## getBlockInfos {#getBlockInfos}

The details of every block in a box between two corners (in a dimension, by default this one), at most 4096 blocks:
by ascending y, then z, then x. Fails when the box is outside the world or too large.

## getBlockInfo {#getBlockInfo}

The details of one block (in a dimension, by default this one): its name, state and tags, and its data. Fails when the
position is outside the world or not loaded.

## getEntities {#getEntities}

The details of every entity a [target selector](https://minecraft.wiki/w/Target_selectors) such as `@p` or `@a`
matches. Fails when the selector cannot be read.

## CommandOutput {#CommandOutput}

What a command that succeeded printed.

- `stdout` (string): its output.
- `stderr` (string): its error output.
- `affected` (number): how many objects it affected; what counts depends on the command.

## BlockPosition {#BlockPosition}

A block's position in the world.

- `x` (number): the position from west to east.
- `y` (number): the height.
- `z` (number): the position from north to south.

## CommandProcess.command {#CommandProcess.command}

The command that runs.

## CommandProcess.stdout {#CommandProcess.stdout}

What the command prints: its messages, as one piece of text once it ended.

## CommandProcess.stderr {#CommandProcess.stderr}

What the command prints as errors, in the same way.

## CommandProcess.exitCode {#CommandProcess.exitCode}

0 once the command succeeded, 1 once it failed; nothing while it runs.

## CommandProcess.affected {#CommandProcess.affected}

The number of objects the command affected, once it ended; nothing before.

## CommandProcess.on {#CommandProcess.on}

Adds a listener for an event: `exit` and then `close` with the exit code once the command ended, `error` with the error
when it failed. Returns the object, so calls can be chained.

## CommandProcess.once {#CommandProcess.once}

Adds a listener that is removed after its first call.

## CommandProcess.off {#CommandProcess.off}

Removes a listener that was added for an event.

## CommandProcess.emit {#CommandProcess.emit}

Calls the listeners of an event with the given values, in the order they were added. True if there were any.

## CommandOutputStream {#CommandOutputStream}

What a started command printed on one of its outputs: its whole text arrives as one `data` event (none when it printed
nothing), then `end`.

## CommandOutputStream.on {#CommandOutputStream.on}

Adds a listener for `data` (with the text) or `end`.

## CommandOutputStream.once {#CommandOutputStream.once}

Adds a listener that is removed after its first call.

## CommandOutputStream.off {#CommandOutputStream.off}

Removes a listener.

## CommandError {#CommandError}

The error of a command that failed: `ERR_COMMAND_FAILED` when it ran and failed, with its output;
`ERR_COMMANDS_DISABLED` when the server turned command computers off.

- `code` (string): `ERR_COMMAND_FAILED` or `ERR_COMMANDS_DISABLED`.
- `command` (string): the command; only with `ERR_COMMAND_FAILED`, as the fields below.
- `stdout` (string): the command's messages, each line ending with a line feed.
- `stderr` (string): the command's error messages, in the same form.
- `status` (number): 1, as the exit code of a failed program.
- `affected` (number): the number of objects it affected.
- `name` (string): the name of the error's kind.
- `message` (string): a message for people.
- `stack` (string, optional): where the error was made (JavaScript's name).
- `cause` (any, optional): the error that caused this one, if any.
- `traceback` (string): where the error was raised, as a stack traceback (Lua's name).
