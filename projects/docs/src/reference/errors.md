---
title: Errors
description: "How a failed call reports itself: error classes, codes, the fields on an error, and when nothing is an error at all."
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Errors
Every module reports a failure the same way: the call throws (or its promise rejects with) an error that has a
stable **code** and, where it helps, **fields** with the details. A program tests the code, never the message: the
messages are for people and may change.

```ts
import fs from 'fs';

try {
    fs.readFileSync('/notes.txt', 'utf8');
} catch (error) {
    if ((error as { code?: string }).code !== 'ENOENT') throw error;
    console.log('no notes yet');
}
```

## Nothing to do is not an error {#nothing-to-do}
An action that finds nothing to do returns a plain value instead of failing: `false`, `0` or `null`, as its
reference says. A turtle that sucks from an empty chest gets `0`; one that digs air gets `false`. Only an action the
world prevents throws: a turtle that cannot move because a block is in the way fails with `ERR_TURTLE_OBSTRUCTED`.

## Error classes {#classes}
The class of an error says what kind of failure it is; the code says which one.

| Class | When | `code` |
|---|---|---|
| `TypeError` | An argument of the wrong type, or a value that is not allowed | `ERR_INVALID_ARG_TYPE`, `ERR_INVALID_ARG_VALUE` |
| `RangeError` | A number out of its range, or a resource limit reached | `ERR_OUT_OF_RANGE`, … |
| `DataCloneError` | A value that cannot be copied to another process (a function, a cycle) | 25, as the web's `DOMException` |
| `Error` | Everything else: files, the world, devices, the network | `ENOENT`, `EPERM`, `ERR_TURTLE_*`, … |

## Argument errors {#arguments}
Native functions and the ROM's modules check their arguments before they do anything, and word the error as
Node.js does, naming the parameter and describing what was given:

```
The "path" argument must be of type string. Received type number (42)
The value of "slot" is out of range. It must be >= 0 && <= 15. Received 16
```

Such an error has only its `code`: `ERR_INVALID_ARG_TYPE` for the wrong type, `ERR_INVALID_ARG_VALUE` for a value
that is not allowed, `ERR_OUT_OF_RANGE` for a number outside its range (with `index: true` when the number is an index
or position: Lua shows its bounds counted from 1). A device method's argument error through
`peripheral.call` names the method.

## Codes {#codes}
Codes come in two families:

- **Node.js codes** where Node has one: `ENOENT` (no such file), `EEXIST`, `EISDIR`, `ENOTDIR`, `ENOTEMPTY`, `EROFS`
  (a read-only mount), `EPERM` (the calling process may not do this), `EBUSY`, `ENODEV` (no such device, no display),
  `MODULE_NOT_FOUND` (a module that does not exist here, such as `turtle` on a computer), and the `ERR_*` codes of
  Node's own modules.
- **`ERR_*` codes of this mod** for the world and its devices, named after the module. Each module's reference lists
  its own:

| Codes | Module |
|---|---|
| `ERR_TURTLE_*` (`OBSTRUCTED`, `NO_FUEL`, `PROTECTED`, `BUSY`, …) | [`turtle`](../api/turtle.md) |
| `ERR_POCKET_NO_PLAYER`, `ERR_POCKET_NOT_MODULE`, `ERR_POCKET_NO_SPACE` | [`pocket`](../api/pocket.md) |
| `ERR_NO_PLAYER_UPGRADE`, `ERR_NO_CHARGER`, `ERR_NO_ENERGY`, `ERR_PLAYER_*`, `ERR_POCKET_NO_CRAFTING`, `ERR_POCKET_NO_RECIPE` | [`player`](../api/player.md) |
| `ERR_NO_COMPASS` | `turtle.getFacing()` and `pocket.getFacing()` without a compass or wireless modem |
| `ERR_COMMAND_FAILED`, `ERR_COMMANDS_DISABLED` | [`commands`](../api/commands.md) |
| `ERR_PRINTER_NO_INK`, `ERR_PRINTER_NO_PAPER`, `ERR_PRINTER_FULL`, `ERR_PRINTER_NO_PAGE` | the [printer](../api/devices/printer.md) |
| `ERR_NO_SPEAKER` | [`audio`](../api/audio.md) |
| `ERR_CONFIG_UNKNOWN`, `ERR_CONFIG_INVALID` | [`config`](../api/config.md) |
| `ERR_STORAGE_INVALID`, `ERR_STORAGE_LOCKED` | [`storage`](../api/storage.md) |
| `ERR_SNBT_SYNTAX` | [`snbt`](../api/snbt.md) |
| `ERR_USAGE` | a wrong command line, from [`Command.tryParse`](../api/util.md#Command.tryParse) |

A failure in the world carries what is needed to deal with it: a file error its `path` and the operation (`syscall`),
a failed command its `stdout` and `stderr`.

## Waiting calls and promises {#async}
A call that waits for the world (a turtle move, a command, a file on a disk) fails the same way, whether it blocks or
returns a promise: the blocking form throws, the promise rejects with the same error, codes and fields included.

A promise that rejects and is never handled ends the program, as in Node.js: the shell prints the error and the
program's exit code is 1. The same holds for an error thrown out of a listener or a timer.

## Internal errors {#internal}
A fault inside the mod itself never shows Java's details to a program: the call fails with an `Error` whose message
is `Internal error in native method`, and the server log has the details. Such an error is a bug worth
[reporting](https://github.com/average-web-dev/CC-Polyglot/issues).
