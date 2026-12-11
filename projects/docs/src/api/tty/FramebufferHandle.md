---
module: tty
class: FramebufferHandle
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# FramebufferHandle

<!-- seed -->

## FramebufferHandle {#FramebufferHandle}

<!-- seed -->


## getSize {#FramebufferHandle.getSize}

<!-- seed -->
The size of the framebuffer.

## isColor {#FramebufferHandle.isColor}

<!-- seed -->
Whether the display shows colours (otherwise every colour shows as grey).

## isOpen {#FramebufferHandle.isOpen}

<!-- seed -->
Whether the framebuffer is still open.

## setPixels {#FramebufferHandle.setPixels}

<!-- seed -->
Copy a rectangle of pixels onto the display, clipped to it.

## getPixels {#FramebufferHandle.getPixels}

<!-- seed -->
Read a rectangle of pixels; pixels outside the display read as 0.

## fill {#FramebufferHandle.fill}

<!-- seed -->
Fill a rectangle of pixels with one colour, clipped to the display.

## clear {#FramebufferHandle.clear}

<!-- seed -->
Fill the whole framebuffer with one colour.

## getFont {#FramebufferHandle.getFont}

<!-- seed -->
The display's font, to draw text into pixels: 9 bytes per character (0–255), one per row from the top, bit 1 << x set where column x (0–5, from the left) is drawn.

## getPaletteColor {#FramebufferHandle.getPaletteColor}

<!-- seed -->
The colour a colour index shows on the display while the framebuffer is open (the TTY's palette when it was opened, until changed).

## setPaletteColor {#FramebufferHandle.setPaletteColor}

<!-- seed -->
Change the colour a colour index shows while the framebuffer is open; the TTY's palette is not changed.

## resetPalette {#FramebufferHandle.resetPalette}

<!-- seed -->
Give every colour index its default colour.

## close {#FramebufferHandle.close}

<!-- seed -->
Give the display back to the TTY, which shows what was written to it meanwhile.
