---
module: tty
class: TtyHandle
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# TtyHandle

<!-- seed -->

## TtyHandle {#TtyHandle}

<!-- seed -->


## getId {#TtyHandle.getId}

<!-- seed -->
The id of this TTY.

## getStdin {#TtyHandle.getStdin}

<!-- seed -->
What programs read; writing to it is like typing.

## getStdout {#TtyHandle.getStdout}

<!-- seed -->
What programs write.

## getStderr {#TtyHandle.getStderr}

<!-- seed -->
What programs write as errors.

## isRaw {#TtyHandle.isRaw}

<!-- seed -->
Whether the TTY is in raw mode (input is passed through as typed) rather than cooked mode (line editing and echo).

## setRaw {#TtyHandle.setRaw}

<!-- seed -->
Switch raw mode on or off.

## getSize {#TtyHandle.getSize}

<!-- seed -->
The size of the TTY.

## isColor {#TtyHandle.isColor}

<!-- seed -->
Whether the device showing this TTY shows colours (virtual TTYs do).

## getCursorColumn {#TtyHandle.getCursorColumn}

<!-- seed -->
The cursor column of the device showing this TTY.

## getModes {#TtyHandle.getModes}

<!-- seed -->
The escape sequences that switch on the modes programs asked the device showing this TTY for and that are on now (alternate screen, mouse reports, bracketed paste): job control saves them when a program is stopped and writes them again when it continues.

## isMousePixels {#TtyHandle.isMousePixels}

<!-- seed -->
Whether the device showing this TTY reports the mouse in pixels (SGR-Pixels, ESC [ ? 1016 h): the coordinates of its mouse reports are then pixels of its framebuffer grid (6 × 9 per cell), not cells.

## getPaletteColor {#TtyHandle.getPaletteColor}

<!-- seed -->
The colour the device showing this TTY uses for a colour index (what ESC ] 4 set, else the default).

## setSize {#TtyHandle.setSize}

<!-- seed -->
Change the size of a virtual TTY.

## isResizable {#TtyHandle.isResizable}

<!-- seed -->
Whether the size can be changed with setSize.

## hasFramebuffer {#TtyHandle.hasFramebuffer}

<!-- seed -->
Whether the device showing this TTY has a display a program can draw on directly (openFramebuffer): screen consoles and monitors do, virtual TTYs do not.

## openFramebuffer {#TtyHandle.openFramebuffer}

<!-- seed -->
Take the display of the device showing this TTY for direct drawing (#91), until the framebuffer is closed or the calling process ends.
