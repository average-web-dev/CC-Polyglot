---
module: canvas
class: Canvas
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Canvas

Pixel graphics on a display, as the [`canvas` module](../canvas.md) describes them: drawing, colours, the mouse and the
display. A canvas draws into its own pixels; rendering shows what changed.

## Canvas {#Canvas}

Takes the framebuffer of a display: by default that of the program's output, or of another TTY (with its input for
the mouse), optionally with another background colour than black. The
display shows the canvas until it closes or the program ends. Fails with `ENODEV` without a display, `EPERM` for a job
in the background and `EBUSY` while another program holds the display; mouse events need the input to be a TTY
(`ENOTTY`).

## width {#Canvas.width}

The width in pixels: 6 per column.

## height {#Canvas.height}

The height in pixels: 9 per row.

## columns {#Canvas.columns}

The width of the display in character cells.

## rows {#Canvas.rows}

The height of the display in character cells.

## background {#Canvas.background}

The colour of a cleared canvas, a palette index.

## colorIndex {#Canvas.colorIndex}

The palette index of a colour: an index as it is, an RGB colour the index whose colour is nearest.

## setPixel {#Canvas.setPixel}

Sets one pixel to a colour.

## getPixel {#Canvas.getPixel}

The palette index of a pixel, or nothing outside the canvas.

## getPixels {#Canvas.getPixels}

A copy of a rectangle of pixels (by default the whole canvas), row by row; pixels outside the canvas read as 0.

## putPixels {#Canvas.putPixels}

Copies palette indices onto the canvas, row by row with a given number of pixels per row, from a top left corner: the
fast way to draw a whole picture that `getPixels` gave.

## clear {#Canvas.clear}

Fills the whole canvas with a colour (by default the background).

## line {#Canvas.line}

Draws a straight line between two pixels, both included, optionally thicker.

## rect {#Canvas.rect}

Draws a rectangle from a top left corner, a width and a height: outlined (optionally thicker) or filled.

## circle {#Canvas.circle}

Draws a circle around a pixel with a radius: outlined (optionally thicker) or filled.

## floodFill {#Canvas.floodFill}

Fills the area of pixels of one colour around a pixel with another colour, as a paint bucket does.

## text {#Canvas.text}

Draws text in the display's font from a top left pixel, 6 × 9 pixels per character (characters 0 to 255, as on the
TTY). With a background colour the cells are filled, without one only the strokes are drawn. Gives the x after the last
character.

## drawImage {#Canvas.drawImage}

Draws an image from a top left pixel: rows of colours, or a flat list with its width. Missing pixels are transparent
and keep what is there; with dithering, colours the palette lacks are mixed from those it has.

## getPaletteColor {#Canvas.getPaletteColor}

The colour a palette index shows.

## setPaletteColor {#Canvas.setPaletteColor}

Lets a palette index show another colour on this display, until the palette is reset or the canvas closes.

## resetPalette {#Canvas.resetPalette}

Gives every palette index its default colour again.

## adaptPalette {#Canvas.adaptPalette}

Chooses the palette for some colours (an image's pixels, say): the given palette indices (by default all 16) get the
colours that represent them best (median cut). Done before drawing: pixels keep their index, which then shows the new
colour.

## render {#Canvas.render}

Shows what was drawn since the last render: the rectangle around every changed pixel.

## close {#Canvas.close}

Gives the display and its palette back to the TTY; the program's end does this too.

## on {#Canvas.on}

Calls a function for every event of a type: `resize`, `mouse` or `mousemove`.

## once {#Canvas.once}

Like `on`, but only for the next event.
