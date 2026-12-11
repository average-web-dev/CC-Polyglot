---
module: events
class: EventEmitter
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# EventEmitter

An object that calls functions when it emits a named event. The functions run at once, in the order they were added,
in the code that emits the event, and get the values it was emitted with. An `error` event that nobody listens for is
thrown by the emitter instead. Adding a function first emits `newListener`, removing one emits `removeListener`.

## EventEmitter {#EventEmitter}

Makes an emitter without listeners. Classes extend it to emit events of their own.

## on {#EventEmitter.on}

Adds a function to call for every emission of an event, after the functions already there. A function added twice is
called twice. Gives back the emitter.

## addListener {#EventEmitter.addListener}

The same as `on`.

## prependListener {#EventEmitter.prependListener}

Like `on`, but the function comes before the functions already there.

## once {#EventEmitter.once}

Like `on`, but the function is removed before it is called for the first time.

## prependOnceListener {#EventEmitter.prependOnceListener}

Like `once`, but the function comes before the functions already there.

## off {#EventEmitter.off}

Removes a function from an event (the one added last, if it was added more than once). Gives back the emitter.

## removeListener {#EventEmitter.removeListener}

The same as `off`.

## removeAllListeners {#EventEmitter.removeAllListeners}

Removes every function of an event, or of every event.

## emit {#EventEmitter.emit}

Emits an event: calls its functions, one after the other, with the given values. Whether there were any.

## listenerCount {#EventEmitter.listenerCount}

How many functions listen for an event.

## listeners {#EventEmitter.listeners}

The functions that listen for an event, in the order they are called.

## eventNames {#EventEmitter.eventNames}

The events that have functions.

## setMaxListeners {#EventEmitter.setMaxListeners}

Sets the emitter's listener limit. The limit is only stored: going over it gives no warning.

## getMaxListeners {#EventEmitter.getMaxListeners}

The emitter's listener limit (its own, or the default of the module).
