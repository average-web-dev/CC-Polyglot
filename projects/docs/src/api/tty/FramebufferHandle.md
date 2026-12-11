---
module: tty
class: FramebufferHandle
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# FramebufferHandle

## FramebufferHandle {#FramebufferHandle}

The display of a screen console or monitor, taken for drawing pixels: 6 × 9 pixels per character cell, each pixel a
colour index of the display's own palette. While a program holds it, the display shows the pixels instead of the
terminal, which keeps working off screen.

## getSize {#FramebufferHandle.getSize}

The size of the display, in pixels and in character cells.

## isColor {#FramebufferHandle.isColor}

Whether the display shows colours; otherwise every colour shows as grey.

## isOpen {#FramebufferHandle.isOpen}

Whether the framebuffer is still open.

## setPixels {#FramebufferHandle.setPixels}

Copies a rectangle of pixels onto the display, cut off at its edges.

## getPixels {#FramebufferHandle.getPixels}

Reads a rectangle of pixels; pixels outside the display read as 0.

## fill {#FramebufferHandle.fill}

Fills a rectangle with one colour, cut off at the display's edges.

## clear {#FramebufferHandle.clear}

Fills the whole display with one colour.

## getFont {#FramebufferHandle.getFont}

The display's font, to draw text in pixels: 9 bytes per character (0 to 255), one per row from the top, in which bit 1
<< x is set where column x (0 to 5, from the left) is drawn.

## getPaletteColor {#FramebufferHandle.getPaletteColor}

The colour a colour index shows while the framebuffer is open: the terminal's palette when it was opened, until changed.

## setPaletteColor {#FramebufferHandle.setPaletteColor}

Changes the colour a colour index shows while the framebuffer is open; the terminal's palette stays as it is.

## resetPalette {#FramebufferHandle.resetPalette}

Gives every colour index its default colour.

## close {#FramebufferHandle.close}

Gives the display back to the terminal, which shows what was written to it meanwhile.
