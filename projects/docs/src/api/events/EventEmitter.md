---
module: events
class: EventEmitter
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# EventEmitter

<!-- seed -->
Node's EventEmitter: listeners run synchronously in the emitting thread, in registration order (so they may
block when the code calling `emit` may). Emitting 'error' without a listener throws it.

## EventEmitter {#EventEmitter}

<!-- seed -->


## on {#EventEmitter.on}

<!-- seed -->


## addListener {#EventEmitter.addListener}

<!-- seed -->


## prependListener {#EventEmitter.prependListener}

<!-- seed -->


## once {#EventEmitter.once}

<!-- seed -->


## prependOnceListener {#EventEmitter.prependOnceListener}

<!-- seed -->


## off {#EventEmitter.off}

<!-- seed -->


## removeListener {#EventEmitter.removeListener}

<!-- seed -->


## removeAllListeners {#EventEmitter.removeAllListeners}

<!-- seed -->


## emit {#EventEmitter.emit}

<!-- seed -->


## listenerCount {#EventEmitter.listenerCount}

<!-- seed -->


## listeners {#EventEmitter.listeners}

<!-- seed -->


## eventNames {#EventEmitter.eventNames}

<!-- seed -->


## setMaxListeners {#EventEmitter.setMaxListeners}

<!-- seed -->
There is no leak warning; the limit is only stored.

## getMaxListeners {#EventEmitter.getMaxListeners}

<!-- seed -->

