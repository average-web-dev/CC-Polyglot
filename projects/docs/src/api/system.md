---
module: system
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# system

The computer itself: its id and label, its clocks, timers and alarms, shutting down and rebooting, the table of
running processes, and the computer's event bus.

### The event bus
The computer announces what happens to it as named events: a timer ran out, a redstone input changed, a device was
attached, a key of a monitor was touched, a message arrived. Programs listen for them on the bus (`on`, `once`) and
can announce events of their own on it (`emit`). Each listening program gets its own copy of an event's values. A
function listening on the bus belongs to the program that added it and goes away when that program ends; listening
alone does not keep a program alive. The native events are listed on the [native events](events-native.md) page.

## Signal {#Signal}

The numbers of the signals, by name, as in Linux: `SIGHUP` 1, `SIGINT` 2, `SIGQUIT` 3, `SIGKILL` 9, `SIGUSR1` 10,
`SIGUSR2` 12, `SIGPIPE` 13, `SIGTERM` 15, `SIGCONT` 18, `SIGSTOP` 19, `SIGTSTP` 20. Signals are sent with
`process.kill`.

## gameDate {#gameDate}

The world's day and time of day as a date in UTC, day 1 being 1 January 1970: its UTC hours and minutes are the
game's clock. Computers run in UTC, so a date's local time reads the game's clock as well.

## processes {#processes}

The running processes, the root process (pid 0) first. For each: its pid, the pids of its parent, process group and
session, its command line and working directory, its terminal, when it started, whether it runs or is stopped, and the
service it belongs to.

## process {#process}

The process with a pid, described as `processes` describes it, or nothing when no such process runs.

## on {#on}

Calls a function every time an event happens on the bus: a native event of the computer, an event a program emits,
or a process starting (`processStart`) or ending (`processEnd`, with the process's description and its exit code).
The function gets the event's values.

## once {#once}

Like `on`, but only for the next time the event happens.

## off {#off}

Stops calling a function that `on` or `once` added.

## listenerCount {#listenerCount}

How many functions listen for an event.

## emit {#emit}

Announces an event of the program's own on the bus and calls its listeners at once, in the order they were added;
whether there were any. The listeners of the calling program get the values themselves and may throw, which `emit`
passes on. Listeners of other programs get a copy, made as `structuredClone` makes one: a value that cannot be copied
(a function) fails with a `DataCloneError` before any listener runs. Native events can only come from the computer
(`ERR_RESERVED_EVENT`).

## startTimer {#startTimer}

Starts a timer of a number of seconds (rounded up to whole ticks of 0.05 seconds) and gives its id. When it runs out,
the bus announces a `timer` event with that id.

## cancelTimer {#cancelTimer}

Cancels a timer of `startTimer` before it runs out.

## setAlarm {#setAlarm}

Sets an alarm for a time of the in-game day (an hour from 0 up to, not including, 24) and gives its id. At that time
the bus announces an `alarm` event with that id.

## cancelAlarm {#cancelAlarm}

Cancels an alarm of `setAlarm` before it goes off.

## shutdown {#shutdown}

Turns the computer off at once.

## reboot {#reboot}

Restarts the computer at once.

## getHost {#getHost}

A description of what the computer runs in: the mod's name and version and the Minecraft version.

## getComputerID {#getComputerID}

The computer's id, the number it keeps for its whole life.

## computerID {#computerID}

The same as `getComputerID`.

## getComputerLabel {#getComputerLabel}

The computer's label, or nothing when it has none.

## computerLabel {#computerLabel}

The same as `getComputerLabel`.

## setComputerLabel {#setComputerLabel}

Sets the computer's label, or removes it when given nothing. A labelled computer keeps its files and label when it is
broken and placed again.

## getEngine {#getEngine}

The script engines of the computer: the one it runs on, the one chosen for its next boots (nothing: the server's
default) and the server's default.

## setEngine {#setEngine}

Chooses the script engine the computer runs on from its next boot on, or the server's default. GraalJS is the only
engine left; `rhino`, the engine of earlier versions, is refused.

## clock {#clock}

The time the computer has been running, in seconds.

## time {#time}

The hour of the day, from 0 up to 24: in the world (the default, `ingame`), in UTC (`utc`) or in the server's time
zone (`local`).

## day {#day}

The number of the day: since the world was created (the default, `ingame`), or since 1 January 1970 in UTC (`utc`) or
in the server's time zone (`local`).

## epoch {#epoch}

The milliseconds since the start of an epoch: the world's creation (the default, `ingame`; a game day counts as 24
hours, so one real second is 72,000 of these milliseconds), or 1 January 1970 in UTC (`utc`) or in the server's time
zone (`local`).

## sleep {#sleep}

Waits for a number of game ticks (at least one; a tick is 0.05 seconds). The blocking form holds the whole program
meanwhile; the promise form lets it go on.

## yield {#yield}

Lets other waiting work of the computer run and goes on at the next tick.

## ProcessInfo {#ProcessInfo}

A running program, as `processes` reports it at the time of the call.

- `pid` (number): its process id; 0 is the root process (the firmware and the system).
- `ppid` (number): the process id of the program that started it; 0 for the system.
- `pgid` (number): its process group, the programs that are signalled together: a shell runs each command in one, and
  Ctrl+C reaches the group in the foreground.
- `sid` (number): its session: a shell's, a service's, or that of a program on another terminal.
- `argv` (list of strings): its argument list as the program sees it: the runner and the program's path first, then
  its arguments.
- `cwd` (string): its working directory.
- `tty` (number, or nothing): the id of its controlling terminal; nothing for a service, a detached program or the
  system.
- `state` (string): `running`, or `stopped` after `SIGSTOP` or `SIGTSTP` (Ctrl+Z) until `SIGCONT`.
- `service` (string, optional): the service it runs as, if it is one.
- `startTime` (number): when it started, in milliseconds since the epoch.

## EngineInfo {#EngineInfo}

The script engines of a computer, as `getEngine` reports them.

- `running` (string): the engine the computer runs on now: `graaljs`.
- `selected` (string, or nothing): the engine chosen for its next boots; nothing for the server's default.
- `serverDefault` (string): the server's default engine: `graaljs`.
