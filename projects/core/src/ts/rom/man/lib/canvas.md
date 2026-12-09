# canvas

Pixel graphics on a terminal: `import { Canvas } from 'canvas'`. The display becomes one framebuffer of
`columns × 2` by `rows × 3` square pixels, drawn with CC's 2×3 block characters.

```js
import { Canvas } from 'canvas';
import { ColorIndex } from 'term';

const canvas = new Canvas();               // takes process.stdout's display until close() or the program's end
canvas.circle(30, 25, 12, ColorIndex.YELLOW, { fill: true });
canvas.line(0, 0, canvas.width - 1, canvas.height - 1, '#ff8000', { thickness: 2 });
canvas.text(1, 0, 'Score: 3', ColorIndex.WHITE);
canvas.render();                           // shows what changed since the last render()
process.stdin.on('data', () => process.exit());
```

- Drawing: `setPixel(x, y, color)`, `getPixel`, `line(x1, y1, x2, y2, color, { thickness })`,
  `rect(x, y, w, h, color, { fill, thickness })`, `circle(cx, cy, r, color, { fill, thickness })`,
  `floodFill(x, y, color)`, `clear(color?)`. Pixels outside the canvas are skipped.
- Text in character cells over the pixels: `text(column, row, text, color, background?)`, `clearText(row)`.
- Images: `drawImage(x, y, image, { width?, dither? })` with rows of colours or a flat array and its `width`; `null`
  is transparent. `dither: true` spreads the error of colours the palette lacks (Floyd–Steinberg).
- Colours: a palette index (`ColorIndex`, 0–15) or an RGB colour (`'#rrggbb'`, `[r, g, b]`, a `Color`), which takes
  the nearest palette entry. `setPaletteColor(i, color)`, `resetPalette()`; `adaptPalette(colors, indices?)` gives the
  palette the colours that represent `colors` best (call it before drawing them). Numbers are always indices: write
  `Color.from(0xff8000)` for an RGB number.
- A character cell shows two colours: the two most common of its pixels (the background wins a tie); the other
  pixels take the nearer of them. Shapes on the 2×3 grid (x even, y a multiple of 3) look sharpest.
- `render()` writes only the rows that changed, one run of cells per row. `'resize'` (a monitor changed size): the
  canvas is cleared to the new size; draw again.

## Display

On a screen console or a monitor the canvas draws on the display directly (`canvas.direct`): a framebuffer
(`stream.openFramebuffer()`, see `tty`) that the display shows instead of the TTY. What programs write to the TTY
meanwhile shows once the canvas is closed; while the program is stopped (Ctrl+Z) the display shows the TTY. Only
the foreground job may take a display, one program at a time. Elsewhere (a virtual TTY, `{ direct: false }`) it
draws through ANSI on the alternate screen; a pipe or a file gets Unicode sextants with truecolor, one frame per
`render()`.

## See also

`image`, `term`, `tty`, `color`.
