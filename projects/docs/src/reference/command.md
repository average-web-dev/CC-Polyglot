---
title: The /ccpolyglot command
description: "Manage the computers on a server: list, turn on and off, teleport, view, profile, log."
---

<!--
SPDX-FileCopyrightText: 2023 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# The `/ccpolyglot` command
The `/ccpolyglot` command lets server owners manage the computers on a server.

## Permissions {#permissions}
The command is meant for administration and debugging, so most of its subcommands need op:

- Every player may use [`queue`](#queue).
- On a server, every other subcommand needs op.
- In single player, the player may use [`dump`](#dump), [`turn-on`](#turn-on), [`shutdown`](#shutdown)
  and [`track`](#track) even without cheats; [`tp`](#tp) and [`view`](#view) need cheats.

With a permission mod such as [LuckPerms](https://github.com/LuckPerms/LuckPerms/), each subcommand can be granted on
its own: it has the permission node `cc_polyglot.command.<name>` (`cc_polyglot.command.turn_on` for `turn-on`). This
works with every mod that uses NeoForge's permission API or the
[fabric-permissions-api](https://github.com/lucko/fabric-permissions-api).

## Computer selectors {#computer-selectors}
Several subcommands work on one or more computers, chosen with a *computer selector*. It works like Minecraft's
[target selectors](https://minecraft.wiki/w/Target_selectors), but selects computers: `@c[…]` with these conditions:

- `id=<id>`: computers with this id.
- `instance=<id>`: the computer with this instance id (unique while the server runs).
- `family=<normal|advanced|command>`: computers of this kind.
- `label=<label>`: computers with this label.
- `distance=<distance>`: computers within this distance of the player who runs the command, as a
  [range](https://minecraft.wiki/w/Argument_types#minecraft:float_range) (`..100`, `10..`).

`#<id>` is short for `@c[id=<id>]`.

- `/ccpolyglot turn-on #12`: turn on the computer(s) with id 12.
- `/ccpolyglot shutdown @c[distance=..100]`: shut down every computer within 100 blocks.

## Subcommands {#commands}

### `dump [computer]` {#dump}
Without an argument, a table of the loaded computers: id, whether it is on, and its position, the nearest first. Buttons
next to each computer [teleport](#tp) to it or [open its screen](#view). With a computer, more about that one computer:
its label, its devices and more.

### `turn-on [computers…]` {#turn-on}
Turn on the selected computers, or every loaded computer.

- `/ccpolyglot turn-on #0 #2`: turn on the computers with ids 0 and 2.
- `/ccpolyglot turn-on @c[family=command]`: turn on every command computer.

### `shutdown [computers…]` {#shutdown}
Shut down the selected computers, or every loaded computer. Useful to find out whether computers cause lag.

### `tp <computer>` {#tp}
Teleport to a computer. Mostly used through the buttons of [`dump`](#dump).

### `view <computer>` {#view}
Open a computer's screen from anywhere, without going to its block. Mostly used through the buttons of
[`dump`](#dump).

### `track start | stop | dump [fields…]` {#track}
The profiler. While it runs, every computer records how long its work takes, so you can find the computers that slow
the server down. `/ccpolyglot track start` starts it, `/ccpolyglot track stop` stops it and shows the table:
how often each computer ran and for how long, in total and on average. `/ccpolyglot track dump` shows the table at any
time, also while the profiler still runs.

The computers record more than that, such as the time of their work on the server thread or their HTTP traffic.
`track dump` takes the fields to show instead of the default timings:

- `/ccpolyglot track dump server_tasks_count server_tasks`: how many tasks each computer ran on the server thread, and
  how long they took in total.
- `/ccpolyglot track dump http_upload http_download`: how many bytes each computer sent and received over HTTP.

### `log on | off | status [computers…]` {#log}
A log of the selected computers, or every loaded computer, for finding errors: a plain text file per computer,
`<world>/cc_polyglot/logs/computer-<id>.log`, with the lines its consoles show, the programs it starts and how they
end, and errors with their stack ([Finding errors](../guide/debugging) shows what it looks like).

- `/ccpolyglot log on #12`: computer 12 writes its log from now on.
- `/ccpolyglot log off #12`: it stops.
- `/ccpolyglot log status`: which computers write a log, and the file of each (click it to copy the path).

The switch lasts until the server restarts. The server option `log_computers` (in `cc_polyglot-server.toml`, off by
default) makes every computer write its log; `log off` still switches single computers off.

### `queue <computer> [args…]` {#queue}
Send the event `computer_command` with the given words to command computers. Any player may use it, like vanilla's
[`/trigger`](https://minecraft.wiki/w/Commands/trigger): a program on a command computer listens to the event and
decides what to do.

```ts
import system from 'system';

system.on('computer_command', (...args) => {
    console.log(`Asked to: ${args.join(' ')}`);
});

// Listeners alone do not keep a program running: wait until it is stopped (Ctrl+C).
await new Promise(() => {});
```
