---
module: timer
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# timer

Running code later, in Lua only: after a delay, repeatedly, or on the next turn of the loop. The module follows luv's
timers and hump.timer: each function gives a `Timer`, a handle that can be cancelled, reset and told whether to keep
the program alive. JavaScript's timers are the module [`timers`](./timers.md) and its globals; Lua has no timer
globals. The waiting flavour (`timer.async`, also `timer/async`) waits in the current task instead of calling a
function.

### Delays and ticks
A computer runs in the game's ticks of 50 milliseconds, so a delay is rounded up to whole ticks and is at least one:
a delay of 0 runs on the next tick. Timers due in the same tick run in the order they are due, then in the order they
were made. Functions of `immediate` run before timers.

### Timers keep a program alive
A pending timer keeps its program running. A timer can be told not to (`unref`, or the option `ref = false` of the
waiting flavour); the program then ends when only such timers are left. A timer's function runs in the program that
made it.

## after {#after}

Calls a function once, with the given values, after a delay in milliseconds, and gives back its `Timer`. The waiting
flavour waits for the delay and gives the value it was given.

## every {#every}

Calls a function again and again, with a delay in milliseconds between the calls, until its `Timer` is cancelled. The
waiting flavour gives an `IntervalIterator` for a `for` loop that waits for each tick.

## immediate {#immediate}

Calls a function, with the given values, on the next turn of the loop, before timers, and gives back its `Timer`. A
pending function always keeps the program alive. The waiting flavour gives the value at that point.

## async {#async}

The flavour of the module that waits in the current task (also available as `timer/async`): `after`, `immediate` and
`every`, each with an optional table `{ ref = false }` as its last argument.

## Timer {#Timer}

A function given to `after`, `every` or `immediate`, pending until it ran (`after`, `immediate`) or was cancelled.

## Timer.cancel {#Timer.cancel}

Stops the timer before it runs (again). Nothing happens for a timer that already ran or was cancelled.

## Timer.isActive {#Timer.isActive}

Whether the timer is still pending: an `every` until it is cancelled, the others until they ran.

## Timer.reset {#Timer.reset}

Starts the countdown again from now, with the same delay; this also sets a timer that already ran or was cancelled
going again. Changes nothing for a function of `immediate`.

## Timer.ref {#Timer.ref}

Lets the timer keep the program running while it waits (the default). A function of `immediate` keeps it running
anyway.

## Timer.unref {#Timer.unref}

Lets the program end without waiting for the timer, if nothing else keeps it running. A function of `immediate` still
runs before the program ends.

## Timer.hasRef {#Timer.hasRef}

Whether the timer counts as keeping the program running.

## IntervalIterator {#IntervalIterator}

The ticks of an interval as a `for` loop goes through them, as the waiting flavour of `every` gives them. Each step
waits for the next tick and gives its count, from 1, and the value. Leaving the loop early leaves the interval running
until the iterator is closed.

## IntervalIterator.close {#IntervalIterator.close}

Stops the interval; the loop ends.
