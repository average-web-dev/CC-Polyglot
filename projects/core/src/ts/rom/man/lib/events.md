# events

Node's `EventEmitter`: `import EventEmitter from 'events'` (the module is the class).

- `on(name, listener)`, `once`, `off`, `emit(name, ...args)`, `listenerCount(name)`, `removeAllListeners(name?)`,
  `prependListener`, `setMaxListeners`.
- Statics: `EventEmitter.once(emitter, name)` (a promise), `EventEmitter.on(emitter, name)` (an async iterator),
  `errorMonitor`.

The computer's own events (`timer`, `redstone`, `peripheral`, …) are on the `system` module's bus.
