---
module: timers
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# timers

Running code later: after a delay, repeatedly, or as soon as the program is idle. The module follows Node.js's
`timers`; its functions are also global values. The promise flavour (`timers/promises`) waits instead of calling a
function.

### Delays and ticks
A computer runs in the game's ticks of 50 milliseconds, so a delay is rounded up to whole ticks and is at least one:
a delay of 0 runs on the next tick. Timers due in the same tick run in the order they are due, then in the order they
were made.

### Timers keep a program alive
A pending timer keeps its program running, as in Node.js. A timer can be told not to (`unref`, or the option `ref:
false` of the promise flavour); the program then ends when only such timers are left. A timer's function runs in the
program that made it.

## setTimeout {#setTimeout}

Calls a function once, with the given values, after a delay in milliseconds, and gives back the timer, which can be
cancelled, refreshed (started again with the same delay) and told whether to keep the program alive. The promise
flavour waits for the delay and gives the value it was given; an abort signal cancels the wait with an abort error.

## clearTimeout {#clearTimeout}

Cancels a timer of `setTimeout` before it runs. Nothing happens for a timer that already ran or was cancelled.

## setInterval {#setInterval}

Calls a function again and again, with a delay in milliseconds between the calls, until it is cancelled. The promise
flavour gives the value every time the delay has passed, for a loop that waits for each; leaving the loop stops it.

## clearInterval {#clearInterval}

Stops a timer of `setInterval`.

## setImmediate {#setImmediate}

Calls a function, with the given values, once the code running now and its pending microtasks are done. A pending
function always keeps the program alive. The promise flavour gives the value at that point.

## clearImmediate {#clearImmediate}

Cancels a function of `setImmediate` before it runs.

## promises {#promises}

The promise flavour of the module, also available as `timers/promises`.

## scheduler {#scheduler}

Two waits of the promise flavour: one for a delay in milliseconds, one until the program is next idle (the same as
the promise flavour's `setImmediate`).

## TimerOptions {#TimerOptions}

<!-- seed -->
Options of the `timers/promises` functions.

- `ref` (boolean, optional): Whether the timer keeps the program alive (default `true`).
- `signal` (`AbortSignal`, optional): Cancel the wait: the promise rejects with an `AbortError` (code `ABORT_ERR`, `cause` = the signal's reason).
