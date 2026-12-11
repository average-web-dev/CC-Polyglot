# timers

Node's timers, also global: `setTimeout(fn, ms)`, `setInterval(fn, ms)`, `setImmediate(fn)` and their `clear…`
functions. Delays are rounded up to whole ticks (50 ms). The returned `Timeout` has `ref()`, `unref()`, `refresh()`
and `close()`; a program stays alive while it has ref'd timers.

`require('timers/promises')`: `await setTimeout(ms, value?)`, `setImmediate(value?)`, `for await (… of
setInterval(ms))`.

## In Lua

The globals are the same; `require("timers/async")` (also `timers.async`) waits in a task: `setTimeout(ms, value)`,
`setImmediate(value)`, `scheduler.wait(ms)`, `scheduler.yield()`. `setInterval(ms, value)` is an iterator,
`for i, value in setInterval(100, x) do … end` with `i` counting from 1. It ends with `iterator:close()` or when its
task is closed while it waits; leaving the loop with `break` does **not** stop the interval: call `close()`.
