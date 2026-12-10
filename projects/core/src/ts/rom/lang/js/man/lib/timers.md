# timers

Node's timers, also global: `setTimeout(fn, ms)`, `setInterval(fn, ms)`, `setImmediate(fn)` and their `clear…`
functions. Delays are rounded up to whole ticks (50 ms). The returned `Timeout` has `ref()`, `unref()`, `refresh()`
and `close()`; a program stays alive while it has ref'd timers.

`require('timers/promises')`: `await setTimeout(ms, value?)`, `setImmediate(value?)`, `for await (… of
setInterval(ms))`.
