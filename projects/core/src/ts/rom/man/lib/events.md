# events

Node's `EventEmitter`: `import EventEmitter from 'events'` (the module is the class).

- `on(name, listener)`, `once`, `off`, `emit(name, ...args)`, `listenerCount(name)`, `removeAllListeners(name?)`,
  `prependListener`, `setMaxListeners`.
- Statics: `EventEmitter.once(emitter, name)` (a promise), `EventEmitter.on(emitter, name)` (an async iterator),
  `errorMonitor`.

The computer's own events (`timer`, `redstone`, `peripheral`, …) are on the `system` module's bus.

## In Lua

`local events = require("events")`: the module is a table holding the class (`events.EventEmitter.new()`, methods
with `:`) and the helpers, which wait in a task. `events.once(emitter, name)` returns the event's arguments;
`events.on(emitter, name)` is an iterator, `for args in events.on(e, "data") do … end` (`args` a list with `n`). It
ends with `iterator:close()` or when its task is closed while it waits. Lua has no to-be-closed variables: leaving
the loop with `break` does **not** close it, so its listeners stay until you call `close()`.
