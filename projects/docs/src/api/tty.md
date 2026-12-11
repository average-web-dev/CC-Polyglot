---
module: tty
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# tty

Terminals: the streams a program reads keys from and writes text to, the escape sequences that control a terminal,
and terminals of a program's own. The module follows Node.js's `tty`, with the computer's additions: key events, the
mouse, pastes and drawing pixels on a display.

### Input
In raw mode a terminal hands over every key at once instead of whole lines. The input stream then emits key events
(a key pressed, held or released, with its character, its physical key and the modifiers held), pastes, and mouse
events once the program asked for them (with the escape sequences of `CSI`). Mouse positions are cells of the
terminal, or, when the program asked for pixels, pixels of the display (6 × 9 per cell), with or without drawing on
it. Mouse moves without a button held are reported only when asked for, at most once a tick and only to another
cell (or pixel); a computer's screen and a pocket computer report them, a monitor has no pointer and reports touches
only.

### Output
Text written to a terminal wraps at its right edge and scrolls. Control characters and escape sequences (colours,
cursor movement, erasing, the alternate screen) are interpreted; the 16 colours are the computer's palette. The
output stream reports when the terminal's size changes.

### Drawing pixels
A computer's screen, a pocket computer and a monitor can also show pixels instead of the terminal (a framebuffer):
6 × 9 pixels per cell, each one of 16 colours of its own palette, until the program closes it or ends. Only the
program in the foreground of the terminal may take it (`EPERM`), only one at a time (`EBUSY`), and a terminal that no
device shows has none (`ENODEV`). The `canvas` module draws on it.

## CSI {#CSI}

The escape sequences that control a terminal, as text to write to it: moving the cursor, colours, erasing, the
alternate screen, the mouse reports (in cells or pixels, with or without moves), bracketed paste, the bell, the
palette.

## decodeInput {#decodeInput}

Splits the input of a terminal in raw mode into its keys, pastes and mouse events, in order: the other direction of
`CSI`. Told that the terminal reports the mouse in pixels, its mouse events are in pixels.

## InputType {#InputType}

The kinds of input event: a key pressed, a key released, the mouse, a paste.

## MouseAction {#MouseAction}

What a mouse event reports: a button pressed, released, moved while held (drag), a move without a button, scrolling.

## MouseButton {#MouseButton}

The mouse buttons: left, middle, right.

## Key {#Key}

The physical keys of the keyboard, as key events name them (independent of the character a key types).

## KeyboardFlag {#KeyboardFlag}

What a terminal reports about keys in raw mode (the kitty keyboard protocol): ambiguous keys as escape codes, repeats
and releases, the shifted key, every key as an escape code.

## isatty {#isatty}

Whether one of the program's standard streams (0: input, 1: output, 2: error output) is a terminal rather than a pipe
or a file.

## TtyMouseInput {#TtyMouseInput}

A mouse report, from `decodeInput`, a terminal's input reading and the input's mouse event. Reports are only sent after
the program turned them on (`CSI.mouse`); they are in cells, or in pixels when it asked for pixels.

- `type` (string): always `mouse`.
- `action` (string): what happened: `press`, `release`, `drag`, `scroll`, or `move` (no button held; only when moves
  were asked for).
- `button` (string, optional): the button pressed, released or dragged with: `left`, `middle` or `right`; none for a
  scroll, a move and a release the terminal does not name.
- `direction` (number): for a scroll, -1 up and 1 down; otherwise 0.
- `x` (number): the column, counted from 0; with `pixels`, the pixel column (6 pixels per cell).
- `y` (number): the row, counted from 0; with `pixels`, the pixel row (9 pixels per cell).
- `pixels` (boolean): whether `x` and `y` are pixels.
- `ctrlKey` (boolean): whether Ctrl was held.
- `shiftKey` (boolean): whether Shift was held.
- `altKey` (boolean): whether Alt was held.
- `metaKey` (boolean): never reported by terminals; always false.
- `sequence` (string): the characters of the report.

## TtyKeyInput {#TtyKeyInput}

A key, from `decodeInput`, a terminal's key and input reading and the input's key events, like a browser's keyboard
event.

- `type` (string): `keydown` or `keyup`.
- `key` (string): what the key types (`a`, `A`, `ä`), or its name (`Enter`, `ArrowUp`, `Shift`, `F1`, …).
- `code` (string): the physical key, as in a browser; compare it with the constants of `Key`. With Ctrl or Alt held it
  is the key of the keyboard layout, so a shortcut follows the key's label (Ctrl+Z is the Z key on a German keyboard
  too).
- `repeat` (boolean): whether the key is held and repeats.
- `ctrlKey` (boolean): whether Ctrl was held.
- `shiftKey` (boolean): whether Shift was held.
- `altKey` (boolean): whether Alt was held.
- `metaKey` (boolean): whether the Super key (Windows, Command) was held.
- `sequence` (string): the characters the terminal sent for the key.

## TtyPasteInput {#TtyPasteInput}

Pasted text, from `decodeInput`, a terminal's input reading and the input's paste event. It only arrives as a paste
after the program turned bracketed paste on (`CSI.bracketedPaste`), so it can be told apart from typing; otherwise a
paste arrives as typed text.

- `type` (string): always `paste`.
- `text` (string): the pasted text, with carriage returns as line ends.
- `sequence` (string): the characters of the bracketed paste.

## TtyReadStreamOptions {#TtyReadStreamOptions}

How a new terminal input stream decides who gets its input; the system's job control uses these.

- `owner` (function, optional): gives the process id of the program that adds listeners now; removing all listeners
  only removes that program's.
- `onFlowing` (function, optional): called with true when the stream starts flowing, false when it stops.
- `accept` (function, optional): given a process id, says whether input may reach that program's listeners now (only
  the terminal's foreground process group, for job control).

## TtyDecodeOptions {#TtyDecodeOptions}

How `decodeInput` reads mouse reports.

- `mousePixels` (boolean, optional): the terminal reports the mouse in pixels.

## TtySize {#TtySize}

<!-- seed -->
The size of a TTY.

- `columns` (number): The width in characters.
- `rows` (number): The height in characters.

## FramebufferSize {#FramebufferSize}

<!-- seed -->
The size of a framebuffer: width × height pixels, columns × rows character cells of 6 × 9 pixels.

- `width` (number): The width in pixels.
- `height` (number): The height in pixels.
- `columns` (number): The width in characters.
- `rows` (number): The height in characters.
