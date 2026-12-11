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

## EmitterLike {#EmitterLike}

<!-- seed -->
Anything with Node's `on` / `off` (or `removeListener`) pair.

## EmitterLike.on {#EmitterLike.on}

<!-- seed -->


## EmitterLike.off {#EmitterLike.off}

<!-- seed -->


## EmitterLike.removeListener {#EmitterLike.removeListener}

<!-- seed -->


## AbortSignalLike {#AbortSignalLike}

<!-- seed -->
An AbortSignal-like object (`aborted`, `reason`, `addEventListener('abort', …)`).

## AbortSignalLike.aborted {#AbortSignalLike.aborted}

<!-- seed -->


## AbortSignalLike.reason {#AbortSignalLike.reason}

<!-- seed -->


## AbortSignalLike.addEventListener {#AbortSignalLike.addEventListener}

<!-- seed -->


## AbortSignalLike.removeEventListener {#AbortSignalLike.removeEventListener}

<!-- seed -->

