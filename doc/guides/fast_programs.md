---
title: Writing fast programs
description: How programs should be written for GraalJS's per-process model — what starting a process, crossing between processes, blocking calls and timers cost.
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Writing fast programs

::: warning Work in progress
This guide describes the **GraalJS engine** (Phase 18, `-Dcc-rhino.engine=graaljs`). Rhino stays the default engine
until Phase 18.7; most advice holds for both, and the differences are marked.
:::

On GraalJS every process — a program you run, the shell, a service — is a JavaScript context of its own, with its own
globals and its own event loop, on a virtual thread. Processes share no objects. This guide says what that costs and how
to write programs that are cheap for the server. How to set up the server itself (JDK, GraalVM, the JIT) is in
[Running GraalJS fast](performance.md).

The numbers come from `GraalJSStartBenchmark` (`CC_RHINO_BENCHMARK=1`) on a Ryzen 9 5900X with a stock JDK 25, GraalJS
in its interpreter, re-measured in Phase 18.6. With the JIT on a matching GraalVM, JavaScript itself runs 20–100 times
faster; the costs of crossing into the host or into another process shrink much less.

## The short version

| Do | Instead of |
|---|---|
| One long-running program that reacts to events | starting a program per item in a loop (`execSync` in a `for`) |
| Small messages between processes (ids, short strings, plain objects) | sending big objects or whole files through events |
| `require('x/promises')` and `Promise.all` for independent operations | one blocking call after another when they do not depend on each other |
| `setImmediate` / `queueMicrotask` to continue soon | `setTimeout(fn, 0)`, which waits for the next game tick |
| One `setInterval` that does all periodic work | many timers |
| Splitting long computations with `await` / `setImmediate` | a loop that runs for seconds |

## Starting a process

Starting a program creates a new context, runs the runtime's prelude and then the program's top-level code and the
modules it imports.

| | Start (median) | p95 |
|---|---|---|
| no modules | 2.4 ms | 4 ms |
| `path`, `events`, `geometry`, `color`, `util`, `os`, `config`, `term` and everything they import | 5.5–7 ms | 7–13 ms |
| a program of 4000 functions | 3.9 ms | 7 ms |
| a program typed into bash (the launcher sets up `process` and the job's streams) | 6–8 ms | |

The parsed code of the ROM and of your programs is shared between processes, and what the loader learnt about the
ROM's files is kept; what a start costs is running the module bodies again, in a fresh context (Phase 18.6; before, the
same 8 modules took 42 ms). Rhino starts a program in bash in about 1 ms, as it needs no new context. Every module
a program loads costs about 0.2 ms, whatever its size: import what you use (`console` alone loads the inspector). ES module
imports are not lazy: importing `util` loads every module `util` imports, and so on. So:

- **Keep programs running** instead of starting them again and again. A loop that calls `execSync('ls')` a hundred times
  starts a hundred processes; reading the directory with `fs.readdirSync` does the same work in one.
- **Import what you need, where you need it.** Every module your program imports — and every module those import — runs
  its top-level code at each start. A rarely used part can be loaded on demand with `await import('./helper.js')`.
- **Keep module top levels cheap**: define functions and constants; do work when a function is called.
- **Avoid thousands of exports in one module** that CommonJS code `require`s: building its namespace takes GraalJS time
  that grows with the square of the number of exports (4000 exports: 45 ms; a hundred: nothing to notice).

A computer runs at most `max_processes` processes at once (server config, default 64). Starting one more fails with
`EAGAIN`.

## Memory per process

A live process without modules retains about **100 KiB**; with the ROM modules above about 300 KiB (a Rhino context
cost 970 KiB). Its own data comes on top. There is no hard heap limit per process; if the server runs out of heap, a
best-effort guard ends the process that allocated the most in the last seconds. Strings, buffers and argument lists have
hard limits (32 Mi characters, 64 MiB, 500,000 arguments by default); going over them throws a `RangeError` you can
catch.

## Crossing between processes

Nothing is shared between processes: an event sent with `system.emit` (on GraalJS `internal/events.emit`) reaches
listeners in other processes as a **copy** — converted through the host for each listening process, as a structured
clone. Listeners in the emitting process get the arguments themselves. The copies are made at the `emit` when another
process listens (before any listener runs, so that a value that cannot be copied fails at the sender); an event only
the emitting process listens to costs no copy. Functions cannot be sent (`DataCloneError`). Binary data travels as a
copy of its bytes.

| `emit` of … | same process | another process |
|---|---|---|
| a small object (`{ a: 1, b: 'two' }`) | 20 µs | 60 µs |
| a 1 KiB object (a 1000-character string and 50 numbers) | 7 µs | 0.45 ms |
| a 64 KiB `Uint8Array` | — | 1.1 ms |

(per event, sending in a loop to one listening process.)

- **Send ids, not data**: if another process needs a big structure, write it to a file once and send the path, or send
  only what changed.
- **Batch**: one event with an array of 100 items is cheaper than 100 events, as each event is a task in the receiving
  process.
- Pipes between processes (`child_process` with `stdio: 'pipe'`, shell pipelines) carry text; keep the amount of output
  reasonable — a pipe holds back its writer when it is full.

## Blocking calls and promises

Blocking calls look synchronous: `fs.readFileSync`, `system.sleep`, turtle movements, peripheral methods that run on the
server thread. On GraalJS such a call **parks the process's thread** until the answer arrives; other processes of the
computer run meanwhile. Unlike on Rhino, a blocking call works everywhere: in callbacks, `async` functions and promise
reactions. But while a process is parked it runs nothing else, not even its own listeners — they run after the call
returns.

Many calls wait for something that happens once per game tick (50 ms): a turtle command, a main-thread peripheral
method, a timer. Blocking calls one after another then cost a tick each. The `/promises` flavour of every module starts
the operation and returns at once, so independent operations overlap:

```ts
import turtle from 'turtle/promises';

// Blocking, one slot after the other (a detailed look runs on the server thread, at least a tick each):
//   for (let slot = 1; slot <= 16; slot++) details.push(require('turtle').getItemDetail(slot, true));
// Started together, they can complete within the same tick:
const details = await Promise.all(Array.from({ length: 16 }, (_, i) => turtle.getItemDetail(i + 1, true)));
```

How much overlaps depends on the operation: main-thread work of one computer gets a time budget per tick on the server
(5 ms by default), and the turtle runs one command per tick in order. Keep dependent steps sequential: a queued
command still runs when the one before it failed.

Calls into the host that answer at once (most `fs` calls on small files, `path`, `util`) cost little either way:

| per call to a host function that returns at once | |
|---|---|
| plain call | 2 µs |
| `await` of its `/promises` flavour, one after another | 9–10 µs |
| the same, all started first and awaited with `Promise.all` | 10 µs |

So use the plain call when the answer is immediate, and promises when the call waits for the world.

## Timers and yielding

- Timers count in **game ticks**: delays are rounded up to whole ticks (50 ms), and `setTimeout(fn, 0)` waits for the
  next tick. To continue "as soon as possible", use `setImmediate(fn)` (after the current task, without waiting for a
  tick) or `queueMicrotask(fn)` / `await` (before anything else).
- Each pending timer is a timer of the computer. Prefer one `setInterval` that does all periodic work over a timer per
  object, and `unref()` timers that should not keep the program alive.
- Only one process of a computer runs JavaScript at a time. A task (a listener call, a timer callback, the program's top
  level) that runs for **7 s** without returning to the event loop is interrupted: the process ends with "Too long
  without yielding". Long computations should work in slices — `await` something, or continue with `setImmediate` —
  which also lets the computer's other processes run.
- A computer gets a share of the server's computer threads; when its time slice is used up, its processes continue on
  the next tick. Busy loops that poll (`while (!done) {}`) waste that share: wait for an event, a promise or a timer
  instead.

## Recursion

Deep recursion is bounded by the thread's stack on GraalJS: about 650 nested calls in the interpreter at the JVM's
default stack size (more with the JIT, or when the server sets `-Xss`), against 2,000 on Rhino
(`js_max_stack_depth`). Going deeper throws `RangeError: Maximum call stack size exceeded`, which you can catch. Walk
deep structures (trees, directories) with an explicit stack or queue instead of recursion.
