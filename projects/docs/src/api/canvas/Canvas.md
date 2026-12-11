---
module: canvas
class: Canvas
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Canvas

<!-- seed -->
Pixel graphics on a display: a screen console, a pocket computer or a monitor, CHAR_WIDTH × CHAR_HEIGHT pixels
per character cell (a computer screen: 306 × 171). Creating a canvas takes the display's framebuffer (see
`Framebuffer`): the display shows the canvas instead of the TTY until close() or the program's end. Drawing
changes the canvas's own pixels, render() shows the rectangle that changed. Pixels hold palette indices. A pipe,
a file or a virtual TTY has no display: the constructor throws an `ENODEV` error (as it passes on `EPERM` for a
background job and `EBUSY` while another program holds the display).

Events:
- `'resize'` when the display changed size (a monitor): the canvas is cleared to the new size; draw again.
- `'mouse'`: clicks, drags, releases and the wheel on the display, with `x` / `y` in canvas pixels (`pixels` is
  true; the stdin 'mouse' event otherwise). The first listener puts the input in raw mode and asks the terminal
  for mouse reports in pixels (`CSI.mouse(true, { pixels: true })`); removing the last one or close() switches
  them off again. On a monitor (`monitor right prog`) a touch is a press and a release. The input must be a
  TTY (`ENOTTY` otherwise).
- `'mousemove'`: the mouse moved without a button held (`action: 'move'`, `button` undefined, `x` / `y` in canvas
  pixels), at most once a tick and only to another pixel. The first listener asks the terminal for every motion
  as well (`CSI.mouse(true, { pixels: true, move: true })`, mode 1003), the last one's removal, close() or the
  program's end stop it; 'mouse' listeners never get moves. Only a computer's screen and a pocket computer (in
  the hand or on a lectern) have a pointer that moves: a monitor sends no moves.

## Canvas {#Canvas}

<!-- seed -->
Pixel graphics on a display: a screen console, a pocket computer or a monitor, CHAR_WIDTH × CHAR_HEIGHT pixels
per character cell (a computer screen: 306 × 171). Creating a canvas takes the display's framebuffer (see
`Framebuffer`): the display shows the canvas instead of the TTY until close() or the program's end. Drawing
changes the canvas's own pixels, render() shows the rectangle that changed. Pixels hold palette indices. A pipe,
a file or a virtual TTY has no display: the constructor throws an `ENODEV` error (as it passes on `EPERM` for a
background job and `EBUSY` while another program holds the display).

Events:
- `'resize'` when the display changed size (a monitor): the canvas is cleared to the new size; draw again.
- `'mouse'`: clicks, drags, releases and the wheel on the display, with `x` / `y` in canvas pixels (`pixels` is
  true; the stdin 'mouse' event otherwise). The first listener puts the input in raw mode and asks the terminal
  for mouse reports in pixels (`CSI.mouse(true, { pixels: true })`); removing the last one or close() switches
  them off again. On a monitor (`monitor right prog`) a touch is a press and a release. The input must be a
  TTY (`ENOTTY` otherwise).
- `'mousemove'`: the mouse moved without a button held (`action: 'move'`, `button` undefined, `x` / `y` in canvas
  pixels), at most once a tick and only to another pixel. The first listener asks the terminal for every motion
  as well (`CSI.mouse(true, { pixels: true, move: true })`, mode 1003), the last one's removal, close() or the
  program's end stop it; 'mouse' listeners never get moves. Only a computer's screen and a pocket computer (in
  the hand or on a lectern) have a pointer that moves: a monitor sends no moves.

## width {#Canvas.width}

<!-- seed -->
The width in pixels: CHAR_WIDTH per column.

## height {#Canvas.height}

<!-- seed -->
The height in pixels: CHAR_HEIGHT per row.

## columns {#Canvas.columns}

<!-- seed -->
The width of the display in character cells.

## rows {#Canvas.rows}

<!-- seed -->
The height of the display in character cells.

## background {#Canvas.background}

<!-- seed -->
The colour of a cleared canvas, a palette index.

## colorIndex {#Canvas.colorIndex}

<!-- seed -->
The palette index of a colour: an index as it is, an RGB colour the index whose palette colour is nearest.

## setPixel {#Canvas.setPixel}

<!-- seed -->
Set one pixel; pixels outside the canvas are skipped, as by every drawing method.

## getPixel {#Canvas.getPixel}

<!-- seed -->
The palette index of a pixel, or undefined outside the canvas.

## getPixels {#Canvas.getPixels}

<!-- seed -->
A copy of a rectangle of pixels (default the whole canvas), row by row; pixels outside read as 0.

## putPixels {#Canvas.putPixels}

<!-- seed -->
Copy palette indices onto the canvas, row by row with `width` pixels per row, its top left corner at (x, y)
(getPixels() gives them back): the fast way to draw a whole picture.

## clear {#Canvas.clear}

<!-- seed -->
Fill the whole canvas with one colour (default the background).

## line {#Canvas.line}

<!-- seed -->
A straight line from (x1, y1) to (x2, y2), both included.

## rect {#Canvas.rect}

<!-- seed -->
A rectangle of `width` × `height` pixels with its top left corner at (x, y).

## circle {#Canvas.circle}

<!-- seed -->
A circle around pixel (cx, cy) with radius `radius`.

## floodFill {#Canvas.floodFill}

<!-- seed -->
Fill the area of pixels of one colour around (x, y), as a paint bucket does.

## text {#Canvas.text}

<!-- seed -->
Text in the display's font with its top left corner at pixel (x, y), CHAR_WIDTH × CHAR_HEIGHT pixels per
character (characters 0–255, as on the TTY). Without a background colour only the strokes are drawn.
Returns the x after the last character.

## drawImage {#Canvas.drawImage}

<!-- seed -->
An image with its top left corner at pixel (x, y); transparent pixels keep what is there.

## getPaletteColor {#Canvas.getPaletteColor}

<!-- seed -->
The colour a palette index shows.

## setPaletteColor {#Canvas.setPaletteColor}

<!-- seed -->
Let a palette index show another colour on this display (until resetPalette() or close()).

## resetPalette {#Canvas.resetPalette}

<!-- seed -->
Give every palette index its default colour again.

## adaptPalette {#Canvas.adaptPalette}

<!-- seed -->
Choose the palette for these colours (an image's pixels, say): the palette indices `indices` (default all 16)
get the colours that represent them best (median cut). Call it before drawing: pixels keep their index, which
then shows the new colour.

## render {#Canvas.render}

<!-- seed -->
Show what was drawn since the last render(): the rectangle around every changed pixel.

## close {#Canvas.close}

<!-- seed -->
Give the display back to the TTY, with its palette; the program's end does this too.

## on {#Canvas.on}

<!-- seed -->


## once {#Canvas.once}

<!-- seed -->

