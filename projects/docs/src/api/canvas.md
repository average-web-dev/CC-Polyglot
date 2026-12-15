---
module: canvas
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# canvas

Pixel graphics on a display: the screen of a computer (each of its consoles), a pocket computer or a monitor, 6 × 9
pixels per character cell. A computer's screen is 306 × 171 pixels; a monitor grows with its size and text scale. The
module's [`Canvas`](canvas/Canvas.md) draws.

### Drawing
A canvas draws into its own pixels: single pixels, lines, rectangles and circles (filled or outlined, with a
thickness), flood fills, text in the display's font, and images, which can be dithered for colours the palette lacks
(Floyd–Steinberg). Pixels outside the canvas are skipped. Rendering then sends the rectangle around every pixel changed
since the last render, and the display shows it on the next tick. Copying a whole rectangle of pixels out and back in
is the fast way to keep and redraw a picture.

### Colours
A pixel holds one of the 16 palette indices (`term`'s colour indices). A colour is given as an index or as an RGB
colour (text `#rrggbb`, three numbers, a `Color`), which takes the nearest colour of the palette; a plain number is
always an index. The palette belongs to the canvas's display: it can be changed entry by entry, reset, or adapted to
the colours of an image (median cut), and it goes back to the TTY's palette when the canvas closes.

### The mouse
A canvas reports clicks, drags, releases and the wheel on the display as `mouse` events, in canvas pixels. Its first
listener puts the input in raw mode and asks the terminal for mouse reports in pixels; removing the last one, closing
the canvas or the program's end switches them off again. The input is the program's standard input, or another TTY's.
On a monitor a touch arrives as a press and a release at the pixel touched.

`mousemove` reports the mouse moving without a button held, at most once a tick and only to another pixel (to
highlight what is under the pointer, say). Its first listener asks the terminal for every motion; `mouse` listeners
never get moves. Only a computer's screen and a pocket computer (in the hand or on a lectern, where the crosshair
points) have a pointer that moves: a monitor sends no moves.

### The display
A canvas holds the display's framebuffer (see [`tty`](./tty.md#drawing-pixels)), which the display shows instead of
the TTY. What programs write to the TTY meanwhile shows once the canvas closes, and while the program is stopped
(Ctrl+Z) the display shows the TTY. Every console has a framebuffer of its own, so programs on different consoles draw
at the same time. Only the foreground job may take a display (`EPERM`), and one program at a time (`EBUSY`). A pipe, a
file or a virtual TTY has no display (`ENODEV`). A display that changes its size (a monitor) clears the canvas to the
new size with a `resize` event: draw again.

## CHAR_WIDTH {#CHAR_WIDTH}

The width of a character cell in pixels: 6.

## CHAR_HEIGHT {#CHAR_HEIGHT}

The height of a character cell in pixels: 9.

## CanvasOptions {#CanvasOptions}

Where a new canvas draws and listens.

- `output` (TTY output stream, optional): the display to draw on; the program's standard output if not given.
- `input` (TTY input stream, optional): where the display's mouse reports arrive, for mouse listeners; the program's
  standard input if not given.
- `background` (colour, optional): the colour of a cleared canvas; black if not given.

## ShapeOptions {#ShapeOptions}

How a rectangle, circle or other shape is drawn.

- `fill` (boolean, optional): fill the shape instead of drawing its outline.
- `thickness` (number, optional): the width of lines and outlines in pixels; 1 if not given.

## ImageOptions {#ImageOptions}

How an image is drawn onto the canvas.

- `width` (number, optional): the width of an image given as one flat list of colours, row after row; not needed for
  an image given as rows.
- `dither` (boolean, optional): spread the error of colours the palette lacks onto the neighbouring pixels
  (Floyd–Steinberg), instead of taking the nearest colour for each pixel.

## new {#new}

A canvas on a display, in Lua (Lua's form of the `Canvas` constructor): the program's standard output, or the one in
the options. It gives `nil` and the error when there is no display to take: `ENODEV` without one, `EBUSY` while another
program holds it, `EPERM` for a background job, so `assert(canvas.new())` stops a program that needs one.
