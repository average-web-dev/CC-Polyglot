# canvas

Pixel graphics on a display: `import { Canvas } from 'canvas'`. A canvas draws on the display of a screen console, a
pocket computer or a monitor, 6 × 9 pixels per character cell (`CHAR_WIDTH` × `CHAR_HEIGHT`): a computer screen
is 306 × 171 pixels, a monitor grows with its size and text scale.

```js
import { Canvas } from 'canvas';
import { ColorIndex } from 'term';

const canvas = new Canvas();               // takes process.stdout's display until close() or the program's end
canvas.circle(150, 85, 40, ColorIndex.YELLOW, { fill: true });
canvas.line(0, 0, canvas.width - 1, canvas.height - 1, '#ff8000', { thickness: 2 });
canvas.text(4, 4, 'Score: 3', ColorIndex.WHITE);
canvas.render();                           // shows what changed since the last render()
process.stdin.on('data', () => process.exit());
```

- Drawing: `setPixel(x, y, color)`, `getPixel`, `line(x1, y1, x2, y2, color, { thickness })`,
  `rect(x, y, w, h, color, { fill, thickness })`, `circle(cx, cy, r, color, { fill, thickness })`,
  `floodFill(x, y, color)`, `clear(color?)`. Pixels outside the canvas are skipped.
- Text in the display's font: `text(x, y, text, color, background?)` at pixel (x, y), returns the x after it.
- Images: `drawImage(x, y, image, { width?, dither? })` with rows of colours or a flat array and its `width`; `null`
  is transparent. `dither: true` spreads the error of colours the palette lacks (Floyd–Steinberg).
  `getPixels(x?, y?, w?, h?)` and `putPixels(x, y, width, indices)` copy palette indices in and out, the fast way to
  keep and redraw a whole picture.
- Colours: a palette index (`ColorIndex`, 0–15) or an RGB colour (`'#rrggbb'`, `[r, g, b]`, a `Color`), which takes
  the nearest palette entry. `setPaletteColor(i, color)`, `resetPalette()`; `adaptPalette(colors, indices?)` gives the
  palette the colours that represent `colors` best (call it before drawing them). Numbers are always indices: write
  `Color.from(0xff8000)` for an RGB number. The palette belongs to the canvas's display and goes when it closes.
- `render()` sends the rectangle around every pixel changed since the last `render()`; the display shows it on the
  next tick. `'resize'` (a monitor changed size): the canvas is cleared to the new size; draw again.

## Mouse

`canvas.on('mouse', (event) => …)` gets clicks, drags, releases and the wheel with `x` / `y` in canvas pixels (the
stdin `'mouse'` event with `pixels: true`: `action` `'press' | 'release' | 'drag' | 'scroll'`, `button`, `direction`,
`ctrlKey`, …). The first listener puts the input in raw mode and asks the terminal for mouse reports in pixels
(`CSI.mouse(true, { pixels: true })`); removing the last one or `close()` switches them off again. The input is
`process.stdin` (or the `input` option for a canvas on another TTY), so under `monitor right paint` a touch on the
monitor arrives as a press and a release at the pixel touched.

`canvas.on('mousemove', (event) => …)` gets the mouse's motion without a button held (`action: 'move'`, `button`
undefined), at most once a tick and only to another pixel, e.g. to highlight what is under the pointer. The first
`'mousemove'` listener asks the terminal for every motion as well (`CSI.mouse(true, { pixels: true, move: true })`,
mode 1003); removing the last one, `close()` or the program's end stops it. `'mouse'` listeners never get moves. A
monitor has no pointer and sends no moves; on a lectern the crosshair is the pointer.

```js
const canvas = new Canvas();
canvas.on('mouse', (e) => {
    if (e.action === 'press' || e.action === 'drag') {
        canvas.circle(e.x, e.y, 2, ColorIndex.RED, { fill: true });
        canvas.render();
    }
});
```

## Display

A canvas holds the display's framebuffer (`stream.openFramebuffer()`, see `tty`), which the display shows instead of
the TTY. What programs write to the TTY meanwhile shows once the canvas is closed; while the program is stopped
(Ctrl+Z) the display shows the TTY. Every console (Alt+1…9, `chvt`) has a framebuffer of its own, so programs on
different consoles can each draw at the same time. Only the foreground job may take a display (`EPERM`), one program
at a time (`EBUSY`). A pipe, a file or a virtual TTY has no display: `new Canvas()` throws `ENODEV`.

## See also

`clock`, `image`, `term`, `tty`, `color`.
