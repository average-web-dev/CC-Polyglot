---
module: timers
group: Programs and processes
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# timers

<!-- seed -->
Node's timers, also global: `setTimeout(fn, ms)`, `setInterval(fn, ms)`, `setImmediate(fn)` and their `clear…`
functions. Delays are rounded up to whole ticks (50 ms). The returned `Timeout` has `ref()`, `unref()`, `refresh()`
and `close()`; a program stays alive while it has ref'd timers.

`require('timers/promises')`: `await setTimeout(ms, value?)`, `setImmediate(value?)`, `for await (… of
setInterval(ms))`.

## setTimeout {#setTimeout}

<!-- seed -->
A promise fulfilled with `value` after `delay` milliseconds (rounded up to whole ticks).

## clearTimeout {#clearTimeout}

<!-- seed -->


## setInterval {#setInterval}

<!-- seed -->
An async iterator yielding `value` every `delay` milliseconds: `for await (const v of setInterval(1000)) {…}`.
Leaving the loop clears the interval.

## clearInterval {#clearInterval}

<!-- seed -->


## setImmediate {#setImmediate}

<!-- seed -->
A promise fulfilled with `value` on the next tick.

## clearImmediate {#clearImmediate}

<!-- seed -->


## promises {#promises}

<!-- seed -->
The same as `require("timers/promises")`.

## scheduler {#scheduler}

<!-- seed -->

