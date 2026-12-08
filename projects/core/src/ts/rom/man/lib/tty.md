# tty

Terminals: Node's `ReadStream` / `WriteStream` over the computer's TTYs, plus terminal escape sequences.

- `isatty(stream)`; `process.stdin.setRawMode(true)` for keys one by one.
- Key events: `stdin.on('keydown', (key) => …)` with `key.key`, `key.code` (compare with the `Key` constants),
  `ctrlKey`, `altKey`, `shiftKey`, `repeat`; `'keyup'`, `'paste'`, `'mouse'` (after `CSI.mouse(true)`).
- `stdout.on('resize', …)`, `stdout.columns`, `stdout.rows`.
- `CSI`: escape sequences, e.g. `CSI.alternateScreen(true)`, `CSI.mouse(true)`, `CSI.bracketedPaste(true)`,
  `CSI.cursorTo(x, y)`, `CSI.color(i)`, `CSI.reset`, `CSI.bell`.
- `TTY`: a terminal of its own (`new TTY(width, height)`).

## See also

`term`, `process`.
