# tty

Terminals: Node's `ReadStream` / `WriteStream` over the computer's TTYs, plus terminal escape sequences.

- `isatty(stream)`; `process.stdin.setRawMode(true)` for keys one by one.
- Key events: `stdin.on('keydown', (key) => …)` with `key.key`, `key.code` (compare with the `Key` constants),
  `ctrlKey`, `altKey`, `shiftKey`, `repeat`; `'keyup'`, `'paste'`, `'mouse'` (after `CSI.mouse(true)`).
- `stdout.on('resize', …)`, `stdout.columns`, `stdout.rows`.
- `CSI`: escape sequences, e.g. `CSI.alternateScreen(true)`, `CSI.mouse(true)`, `CSI.bracketedPaste(true)`,
  `CSI.cursorTo(x, y)`, `CSI.color(i)`, `CSI.reset`, `CSI.bell`.
- `TTY`: a terminal of its own (`new TTY(width, height)`).
- `stdout.openFramebuffer()` (screen consoles, pocket computers, monitors): draw pixels on the display directly,
  without the TTY, until `close()` or the program's end: 6 × 9 pixels per cell, each a palette index (0–15).
  `setPixels(x, y, w, h, indices, stride?)`, `getPixels`, `fill(x, y, w, h, i)`, `clear(i?)`,
  `setPaletteColor(i, 0xRRGGBB)`, `getFont()`. Every console has its own. Only the foreground job (`EPERM`), one at
  a time (`EBUSY`), none on a virtual TTY (`ENODEV`). `canvas` draws on it.

## See also

`term`, `process`, `canvas`.
