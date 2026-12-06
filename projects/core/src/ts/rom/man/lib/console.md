# console

Node's console: the global `console` (also `require('console')`).

- `log`, `info`, `debug` write to stdout; `error`, `warn`, `trace` to stderr. Arguments are formatted like
  `util.format` (`%s`, `%d`, `%o`, …; objects with `util.inspect`, coloured on a colour terminal).
- `table(data)`, `dir(object)`, `assert(value, ...message)`, `count(label)`, `time(label)` / `timeEnd(label)`,
  `group()` / `groupEnd()`.
- `new console.Console(stdout, stderr?)` writes to other streams.
