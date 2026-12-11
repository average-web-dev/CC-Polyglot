---
module: system
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# system

<!-- seed -->
The computer itself, the process table and the event bus: `import system from 'system'`.

### The computer

The computer's functions (id, label, clocks, timers, `sleep`, `shutdown`, `reboot`) are listed under "Functions"
below. `startTimer` and `setAlarm` queue events. On top of them:

- `gameDate()`: the world's day and time as a `Date` in UTC, day 1 being 1970-01-01. Read it with the UTC methods:
  `getUTCHours()`, `getUTCMinutes()`, `toISOString().slice(11, 16)` ("18:30"), `toUTCString()`. Computers run in UTC, so the local
  ones and `toLocaleTimeString()` (with `Intl` options such as `{ hour12: false }`) read the game clock as well.
  Its time is `epoch('ingame')` less one day (86400000 ms): that epoch counts day 1 from 1970-01-02.

### Processes and signals

- `processes()` and `process(pid)`: `{ pid, ppid, pgid, sid, argv, cwd, tty, startTime, state, service }`.
- `Signal`: `SIGHUP` 1, `SIGINT` 2, `SIGQUIT` 3, `SIGKILL` 9, `SIGUSR1` 10, `SIGUSR2` 12, `SIGPIPE` 13, `SIGTERM` 15,
  `SIGCONT` 18, `SIGSTOP` 19, `SIGTSTP` 20, for `process.kill(pid, signal)`.

### Events

- `on(event, listener)`, `once`, `off`, `listenerCount(event)`.
- `emit(name, ...args)` delivers a script-defined event at once (the native ones cannot be emitted).
- `'processStart'` / `'processEnd'` report programs starting and ending.

## Signal {#Signal}

<!-- seed -->
The signals: Signal.SIGTERM (15), Signal.SIGINT (2), Signal.SIGKILL (9), ….

## gameDate {#gameDate}

<!-- seed -->
The world's day and time of day (system.day(), system.time()) as a Date in UTC: day 1 is 1970-01-01, so
`getUTCHours()` / `getUTCMinutes()` read the game clock and `toISOString().slice(11, 16)` is "18:30". Computers
run in UTC, so the local getters and `toLocaleTimeString()` read the game clock as well.
Its time is `system.epoch('ingame')` less one day, as that epoch counts day 1 from 1970-01-02.

## processes {#processes}

<!-- seed -->
The running programs, by pid (the root process, pid 0, first).

## process {#process}

<!-- seed -->
The running program with `pid`, or undefined.

## on {#on}

<!-- seed -->
Listen to an event of the computer's event bus: a native event (`'redstone'`, `'timer'`, `'peripheral'`, …;
see EventMap), one of your own (CustomEventMap), or a program starting (`'processStart'`) or ending
(`'processEnd'`, with the exit code). The listener belongs to the calling thread and goes away with it.

## once {#once}

<!-- seed -->
Like `on`, for the next time only.

## off {#off}

<!-- seed -->
Remove a listener added with `on` / `once`.

## listenerCount {#listenerCount}

<!-- seed -->
The number of listeners of `event`.

## emit {#emit}

<!-- seed -->
Call every listener of an event of your own synchronously, in registration order (Node's
`EventEmitter.emit`); returns whether it had listeners. Native events (EventMap) are fired by the computer
alone (`ERR_RESERVED_EVENT`). Listeners of the calling thread run as part of the caller and may block; an error
they throw is thrown from `emit`. Listeners of the calling program get the arguments themselves; listeners of
other programs get a structured clone (as `postMessage` does: changing it does not reach the emitter, frozen
objects arrive unfrozen), and a value that cannot be cloned (a function) throws a `DataCloneError` before any
listener runs.

## startTimer {#startTimer}

<!-- seed -->
Starts a timer that will run for the specified number of seconds.

## cancelTimer {#cancelTimer}

<!-- seed -->
Cancels a timer previously started with startTimer.

## setAlarm {#setAlarm}

<!-- seed -->
Sets an alarm that will fire at the specified in-game time.

## cancelAlarm {#cancelAlarm}

<!-- seed -->
Cancels an alarm previously started with setAlarm.

## shutdown {#shutdown}

<!-- seed -->
Shuts down the computer immediately.

## reboot {#reboot}

<!-- seed -->
Reboots the computer immediately.

## getHost {#getHost}

<!-- seed -->
Describes the environment the computer runs in: the mod and Minecraft version (e.g.

## getComputerID {#getComputerID}

<!-- seed -->
Returns the ID of the computer.

## computerID {#computerID}

<!-- seed -->
Returns the ID of the computer.

## getComputerLabel {#getComputerLabel}

<!-- seed -->
Returns the label of the computer, or nil if none is set.

## computerLabel {#computerLabel}

<!-- seed -->
Returns the label of the computer, or nil if none is set.

## setComputerLabel {#setComputerLabel}

<!-- seed -->
Set the label of this computer.

## getEngine {#getEngine}

<!-- seed -->
The JavaScript engine of this computer: the one it runs on, the one chosen for its next boots and the server's default.

## setEngine {#setEngine}

<!-- seed -->
Choose the JavaScript engine this computer boots with from its next boot on (reboot).

## clock {#clock}

<!-- seed -->
Returns the number of seconds that the computer has been running.

## time {#time}

<!-- seed -->
Returns the current time depending on the string passed in.

## day {#day}

<!-- seed -->
Returns the day depending on the locale specified.

## epoch {#epoch}

<!-- seed -->
Returns the number of milliseconds since an epoch depending on the locale.

## sleep {#sleep}

<!-- seed -->
Pauses execution for the given number of game ticks (1 tick = 0.05 s).

## yield {#yield}

<!-- seed -->
Yield the current task, letting other queued work run before resuming on the next tick.
