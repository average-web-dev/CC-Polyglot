---
module: term
class: Term
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Term

Draws on a terminal and reads its input. It keeps its own cursor and colours: they apply to what is written through
it. `write` cuts text off at the edge, `print` wraps it, so drawing can fill a screen without scrolling it.

## Term {#Term}

Makes a term over a terminal, or, given none, over the program's own input and output.

## tty {#Term.tty}

The terminal the term draws on, if it was given one.

## getSize {#Term.getSize}

The width and height the term wraps and cuts off at: the terminal's, unless set otherwise.

## setSize {#Term.setSize}

Sets the width text wraps and is cut off at, and the height whose last row scrolls.

## isColor {#Term.isColor}

Whether the terminal shows colours.

## getCursorPos {#Term.getCursorPos}

The position of the cursor: its column and row, counted from 0 (from 1 in Lua).

## setCursorPos {#Term.setCursorPos}

Moves the cursor to a column and row, counted from 0 (from 1 in Lua).

## getCursorBlink {#Term.getCursorBlink}

Whether the cursor blinks (is shown).

## setCursorBlink {#Term.setCursorBlink}

Shows or hides the blinking cursor.

## getTextColor {#Term.getTextColor}

The colour text is written in.

## setTextColor {#Term.setTextColor}

Sets the colour text is written in: one of the 16 colours (see `ColorIndex`).

## getBackgroundColor {#Term.getBackgroundColor}

The colour behind the text.

## setBackgroundColor {#Term.setBackgroundColor}

Sets the colour behind the text: one of the 16 colours.

## setPaletteColor {#Term.setPaletteColor}

Sets what one of the 16 colours looks like on the whole terminal, also on what is already shown, until the palette is
reset (it stays after the program ends, as on Linux). A colour with transparency is mixed with black.

## getPaletteColor {#Term.getPaletteColor}

What one of the 16 colours looks like on the device; nothing on a virtual terminal.

## resetPalette {#Term.resetPalette}

Gives one colour, or all of them, its default look again.

## write {#Term.write}

Writes text at the cursor in the term's colours, cut off at the right edge: it never wraps, so writing on the last row
does not scroll. A line break starts a new row. The cursor moves behind the text, also past the edge.

## print {#Term.print}

Writes text and starts a new row, wrapping at the term's width and scrolling at the bottom.

## blit {#Term.blit}

Writes text with a text and a background colour for each character (given as the hexadecimal digits `0` to `f`),
without wrapping.

## clear {#Term.clear}

Clears the whole terminal in the background colour. The cursor stays where it is.

## clearLine {#Term.clearLine}

Clears the cursor's row in the background colour. The cursor stays where it is.

## scroll {#Term.scroll}

Moves the contents up by a number of rows (down for a negative number).

## tabulate {#Term.tabulate}

Prints lists of words in columns as wide as the longest word, as `ls` does; each list starts on a new row. A colour
between the lists sets the text colour of the lists after it.

## page {#Term.page}

Prints text a screen at a time, waiting for a key after each screen. False when `q` was pressed or the input ended.

## readInput {#Term.readInput}

Waits for the next input event and gives it: a key pressed or released, a paste, or a mouse event once the program
asked for them. Nothing at the end of the input.

## readKey {#Term.readKey}

Waits for a key press and gives it; releases and mouse events are skipped. Nothing at the end of the input.

## readChar {#Term.readChar}

Waits for one character of input. Nothing at the end of the input.

## readLine {#Term.readLine}

Waits for a line of input and gives it without its line ending. Nothing at the end of the input.
