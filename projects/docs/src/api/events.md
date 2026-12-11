---
module: events
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# events

<!-- seed -->
Node's `EventEmitter`: `import EventEmitter from 'events'` (the module is the class).

- `on(name, listener)`, `once`, `off`, `emit(name, ...args)`, `listenerCount(name)`, `removeAllListeners(name?)`,
  `prependListener`, `setMaxListeners`.
- Statics: `EventEmitter.once(emitter, name)` (a promise), `EventEmitter.on(emitter, name)` (an async iterator),
  `errorMonitor`.

The computer's own events (`timer`, `redstone`, `peripheral`, …) are on the `system` module's bus.

## prototype {#prototype}

<!-- seed -->


## defaultMaxListeners {#defaultMaxListeners}

<!-- seed -->
The default of getMaxListeners() for emitters without their own limit (10).

## once {#once}

<!-- seed -->
The arguments of the next `event`; rejects with the error if 'error' is emitted first (unless `event` is
'error'), or with an AbortError when `options.signal` aborts.

## on {#on}

<!-- seed -->
Every `event` from now on, as the array of its arguments (queued while not consumed), until the loop is
left; 'error' or an abort makes the iteration throw.

## getEventListeners {#getEventListeners}

<!-- seed -->


## getMaxListeners {#getMaxListeners}

<!-- seed -->


## setMaxListeners {#setMaxListeners}

<!-- seed -->
Set the limit of `emitters`, or with none, `defaultMaxListeners`.

## listenerCount {#listenerCount}

<!-- seed -->


## errorMonitor {#errorMonitor}

<!-- seed -->
Listeners of this symbol see every 'error' first, without handling it.
