---
module: events
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# events

Objects that announce named events to the functions that listen for them, as in Node.js's `events`: the module is
the [`EventEmitter`](events/EventEmitter.md) class, with a few helpers to wait for events.

The computer's own events (timers, redstone, devices, …) are not emitted here but on the event bus of the `system`
module.

Lua's emitter is trimmed to Lua's form, as luvit's `Emitter`: `on`, `once`, `off`, `emit`, `listenerCount` and
`removeAllListeners`; there is no listener limit, no error monitor and no way to put a listener first. Its `once` and
`on` helpers take a timeout instead of an abort signal: `once` then gives nil and an `ERR_TIMEOUT` error, `on`'s loop
ends.

## prototype {#prototype}

The prototype of the emitters: the functions every `EventEmitter` has, and what a class that extends it inherits.

## defaultMaxListeners {#defaultMaxListeners}

The listener limit of an emitter that has none of its own (10). The limit is only stored: going over it gives no
warning.

## once {#once}

Waits for the next time an emitter emits an event, and gives the values it was emitted with. Fails with the error if
the emitter emits `error` first (unless the event waited for is `error`), and with an abort error when the given abort
signal aborts.

## on {#on}

Every later emission of an event, one after the other, as the list of its values, for a loop that waits for each.
Emissions that come while the loop is busy are queued. It ends when the loop is left, and fails when the emitter emits
`error` or the given abort signal aborts.

## getEventListeners {#getEventListeners}

The functions listening for an event on an emitter.

## getMaxListeners {#getMaxListeners}

The listener limit of an emitter.

## setMaxListeners {#setMaxListeners}

Sets the listener limit of the given emitters, or, given none, the default for emitters without a limit of their own.

## listenerCount {#listenerCount}

How many functions listen for an event on an emitter. Deprecated, as in Node.js: emitters count their own listeners.

## errorMonitor {#errorMonitor}

A key to listen for errors without handling them: its functions see every `error` before the `error` listeners do,
and an error without `error` listeners is still thrown.

## StaticEventEmitterOptions {#StaticEventEmitterOptions}

How the module's functions that wait for an event wait.

- `signal` (abort signal, optional): stops waiting when it aborts; the wait then fails with an abort error.

## EventWaitOptions {#EventWaitOptions}

How Lua's `once` and `on` wait.

- `timeout` (number, optional): the most milliseconds to wait for an event; `once` then gives nil and an
  `ERR_TIMEOUT` error, `on`'s loop ends.

## EmitterLike {#EmitterLike}

Anything that has listeners the way Node's event emitters do: an `on` method and an `off` (or `removeListener`) method.
The module's functions that wait for an event take one.

## EmitterLike.on {#EmitterLike.on}

Adds a listener for an event.

## EmitterLike.off {#EmitterLike.off}

Removes a listener.

## EmitterLike.removeListener {#EmitterLike.removeListener}

Removes a listener; used when there is no `off`.

## AbortSignalLike {#AbortSignalLike}

Anything that works as an abort signal: it says whether it aborted and why, and calls `abort` listeners.

## AbortSignalLike.aborted {#AbortSignalLike.aborted}

Whether it aborted.

## AbortSignalLike.reason {#AbortSignalLike.reason}

Why it aborted.

## AbortSignalLike.addEventListener {#AbortSignalLike.addEventListener}

Adds a listener for `abort`.

## AbortSignalLike.removeEventListener {#AbortSignalLike.removeEventListener}

Removes a listener.

## EventIterator {#EventIterator}

The events of an emitter as a `for` loop goes through them, as `on` gives them in Lua (JavaScript's is an async
iterator). Each step waits for the next event and gives its arguments as a list (with their number in `n`).

## EventIterator.close {#EventIterator.close}

Stops listening; the loop ends.
