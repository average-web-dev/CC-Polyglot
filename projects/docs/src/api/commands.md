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

<!-- seed -->
List all available commands which the computer has permission to execute.

## getDimension {#getDimension}

<!-- seed -->
Get the name of the dimension the current command computer is in, such as minecraft:overworld.

## getBlockPosition {#getBlockPosition}

<!-- seed -->
Get the position of the current command computer.

## getBlockInfos {#getBlockInfos}

<!-- seed -->
Get information about a range of blocks.

## getBlockInfo {#getBlockInfo}

<!-- seed -->
Get some basic information about a block.

## getEntities {#getEntities}

<!-- seed -->
Get all entities matching the given selector.
