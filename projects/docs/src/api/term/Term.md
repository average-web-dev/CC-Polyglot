---
module: term
class: Term
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Term

<!-- seed -->
A drawing and input API over a TTY: it writes ANSI escape sequences into the TTY (and reads from it), so it works
on any TTY (a console of the screen, a monitor, a virtual TTY). Colors apply to what is written through this Term
only; write() cuts text off at the Term's width, print() wraps; the Term tracks its cursor itself.

## Term {#Term}

<!-- seed -->
A Term over `tty`, or (without one) over the calling program's process.stdin / process.stdout.

## tty {#Term.tty}

<!-- seed -->
The TTY this Term draws on, if it was given one (otherwise it uses process.stdin / process.stdout).

## getSize {#Term.getSize}

<!-- seed -->
The size print() wraps and write() cuts off at: the TTY's, unless set with setSize.

## setSize {#Term.setSize}

<!-- seed -->
Wrap text at `width` and treat `height` as the last row.

## isColor {#Term.isColor}

<!-- seed -->


## getCursorPos {#Term.getCursorPos}

<!-- seed -->


## setCursorPos {#Term.setCursorPos}

<!-- seed -->


## getCursorBlink {#Term.getCursorBlink}

<!-- seed -->


## setCursorBlink {#Term.setCursorBlink}

<!-- seed -->


## getTextColor {#Term.getTextColor}

<!-- seed -->


## setTextColor {#Term.setTextColor}

<!-- seed -->
The color index (0–15, see ColorIndex) text is written in.

## getBackgroundColor {#Term.getBackgroundColor}

<!-- seed -->


## setBackgroundColor {#Term.setBackgroundColor}

<!-- seed -->
The color index (0–15, see ColorIndex) behind the text.

## setPaletteColor {#Term.setPaletteColor}

<!-- seed -->
Let color `index` (0–15) show `color` on the whole TTY, also what is already on screen, until resetPalette() (it
stays after the program ends, as on Linux). A translucent color is taken over black: #ff0000 with alpha 0.5 is
#7f0000.

## getPaletteColor {#Term.getPaletteColor}

<!-- seed -->
The color index `index` (0–15) shows on the device, or `undefined` on a virtual TTY.

## resetPalette {#Term.resetPalette}

<!-- seed -->
Let color `index` (or, without one, every color) show its default again.

## write {#Term.write}

<!-- seed -->
Write text at the cursor in this Term's colors, cut off at the right edge (never wraps, so drawing on the last row
does not scroll); `\n` starts a new row. The cursor moves behind the text, also past the edge.

## print {#Term.print}

<!-- seed -->
Write text and start a new row, wrapping at the Term's width (scrolling at the bottom), like console.log.

## blit {#Term.blit}

<!-- seed -->
Write `text` with one color per character (blit digits `0` … `f`), without wrapping.

## clear {#Term.clear}

<!-- seed -->
Clear the whole TTY in the background color (the cursor stays).

## clearLine {#Term.clearLine}

<!-- seed -->
Clear the cursor's row in the background color (the cursor stays).

## scroll {#Term.scroll}

<!-- seed -->
Scroll the contents up by `n` rows (down if negative).

## tabulate {#Term.tabulate}

<!-- seed -->
Print lists of words in columns as wide as the longest word (like `ls`): each list starts on a new row; a
ColorIndex in between switches the text color for the lists after it (restored afterwards).

## page {#Term.page}

<!-- seed -->
Print text a screen at a time, asking to "Press any key to continue" after each; false if `q` was pressed or the
input ended.

## readInput {#Term.readInput}

<!-- seed -->
Wait for the next input: a keyboard event ('keydown' / 'keyup') or (after `CSI.mouse(true)`) a mouse event, or
`undefined` at end of input. Compare `type` against InputType, `code` against Key, `action` against MouseAction,
`button` against MouseButton.

## readKey {#Term.readKey}

<!-- seed -->
Wait for a key press (a 'keydown' event), or `undefined` at end of input. Releases and mouse are skipped.

## readChar {#Term.readChar}

<!-- seed -->
Wait for one character of input, or `undefined` at end of input.

## readLine {#Term.readLine}

<!-- seed -->
Wait for a line of input (without its line ending), or `undefined` at end of input.
