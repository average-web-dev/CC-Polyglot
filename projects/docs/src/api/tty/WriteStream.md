---
module: tty
class: WriteStream
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# WriteStream

<!-- seed -->
process.stdout / process.stderr: the terminal as a Node `tty.WriteStream`. Text wraps at the right edge and scrolls;
`\n \r \t \b` and ANSI escape sequences (SGR colours mapped onto the 16 CC colours, cursor movement and erasing)
are interpreted. stderr writes in red on colour terminals.

## WriteStream {#WriteStream}

<!-- seed -->


## fd {#WriteStream.fd}

<!-- seed -->


## isTTY {#WriteStream.isTTY}

<!-- seed -->
False when the stream is a pipe or a file (a child started with stdio 'pipe', a service writing to its log): then
only write / end and the 'finish' / 'close' / 'error' events work, as for a Node process whose stdout is no TTY.

## writable {#WriteStream.writable}

<!-- seed -->


## end {#WriteStream.end}

<!-- seed -->
End the stream (a pipe: its reader sees the end; a TTY stays usable).

## columns {#WriteStream.columns}

<!-- seed -->
Width of the terminal.

## rows {#WriteStream.rows}

<!-- seed -->
Height of the terminal.

## cursorTo {#WriteStream.cursorTo}

<!-- seed -->


## moveCursor {#WriteStream.moveCursor}

<!-- seed -->


## clearLine {#WriteStream.clearLine}

<!-- seed -->
-1: left of the cursor, 1: right of it, 0: the whole line.

## clearScreenDown {#WriteStream.clearScreenDown}

<!-- seed -->


## getWindowSize {#WriteStream.getWindowSize}

<!-- seed -->


## hasColors {#WriteStream.hasColors}

<!-- seed -->
Whether the stream shows colours (a colour TTY).

## getColorDepth {#WriteStream.getColorDepth}

<!-- seed -->


## getPaletteColor {#WriteStream.getPaletteColor}

<!-- seed -->
CC extension: the color index `index` (0–15) shows on the device (see Term.setPaletteColor), or `undefined` for
a virtual TTY.

## hasFramebuffer {#WriteStream.hasFramebuffer}

<!-- seed -->
CC extension (a TTY only): whether the device has a display to draw on directly (openFramebuffer()).

## openFramebuffer {#WriteStream.openFramebuffer}

<!-- seed -->
CC extension (a TTY only): take the device's display for direct drawing (#91); see Framebuffer.

## on {#WriteStream.on}

<!-- seed -->
`'resize'` fires when the TTY changes its size (the native `tty_resize` event: a monitor that grew or changed its
text scale, a virtual TTY given a new size; the consoles of the screen never change size). Its listeners belong
to the calling thread, like `system.on` listeners. Other events are accepted but never fired.

## addListener {#WriteStream.addListener}

<!-- seed -->


## once {#WriteStream.once}

<!-- seed -->


## off {#WriteStream.off}

<!-- seed -->


## removeListener {#WriteStream.removeListener}

<!-- seed -->


## removeAllListeners {#WriteStream.removeAllListeners}

<!-- seed -->


## emit {#WriteStream.emit}

<!-- seed -->


## listenerCount {#WriteStream.listenerCount}

<!-- seed -->


## write {#WriteStream.write}

<!-- seed -->

