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

<!-- seed -->
A mouse report from tty.decodeInput() / Term.readInput() / stdin's 'mouse' event (only sent after `CSI.mouse(true)`):
in cells, or in pixels after `CSI.mouse(true, { pixels: true })` (then `pixels` is true).

- `type` (`"mouse"`)
- `action` (`TtyMouseAction`): What happened; `'move'` (no button held) only after `CSI.mouse(true, { move: true })`.
- `button` (`TtyMouseButton | undefined`): The button pressed, released or dragged with (undefined for scroll, move and an X10 release).
- `direction` (`-1 | 0 | 1`): For scroll: -1 up, 1 down; otherwise 0.
- `x` (number): Column, starting at 0 (as Term's cursor); with `pixels`, the pixel column of the display's framebuffer grid (6 pixels per cell, as canvas / Framebuffer).
- `y` (number): Row, starting at 0; with `pixels`, the pixel row (9 pixels per cell).
- `pixels` (boolean): Whether x / y are pixels (the terminal reports the mouse in pixels: xterm's SGR-Pixels, `CSI ? 1016 h`).
- `ctrlKey` (boolean)
- `shiftKey` (boolean)
- `altKey` (boolean)
- `metaKey` (boolean): Never reported by terminals; false.
- `sequence` (string): The characters of the report.

## TtyKeyInput {#TtyKeyInput}

<!-- seed -->
A key from tty.decodeInput(), Term.readKey() / readInput() and the stdin events 'keydown' / 'keyup', like the
browser's KeyboardEvent.

- `type` (`"keydown" | "keyup"`)
- `key` (string): What the key types (`"a"`, `"A"`, `"ä"`), or its name (`"Enter"`, `"ArrowUp"`, `"Shift"`, `"F1"`, …).
- `code` (string): The physical key, as KeyboardEvent.code: compare against Key (`Key.KEY_A`, `Key.ARROW_UP`, …). With Ctrl or Alt held it is the key of the keyboard layout, so a shortcut follows the key's label (Ctrl+Z is `Key.KEY_Z` on QWERTZ too).
- `repeat` (boolean): Whether the key is held and repeats.
- `ctrlKey` (boolean)
- `shiftKey` (boolean)
- `altKey` (boolean)
- `metaKey` (boolean): The Super (Windows / Command) key.
- `sequence` (string): The characters the terminal sent for the key.

## TtyPasteInput {#TtyPasteInput}

<!-- seed -->
Pasted text, from tty.decodeInput() / Term.readInput() / stdin's 'paste' event: only sent bracketed (so it can be
told apart from typing) after `CSI.bracketedPaste(true)`; otherwise a paste arrives as typed text.

- `type` (`"paste"`)
- `text` (string): The pasted text, line endings as `"\r"`.
- `sequence` (string): The characters of the bracketed paste (`ESC [ 200 ~ … ESC [ 201 ~`).

## TtyReadStreamOptions {#TtyReadStreamOptions}

<!-- seed -->
Options for a tty.ReadStream (used by process.stdin) and the ROM's pipe streams.

- `owner` (`() => number`, optional): Who adds listeners now (the running job): removeAllListeners() only removes the current owner's.
- `onFlowing` (`(flowing: boolean) => void`, optional): Called when the stream starts (true) or stops (false) flowing.
- `accept` (`(owner: number) => boolean`, optional): Whether input may reach the listeners of `owner` now (job control: only the TTY's foreground process group).

## TtyDecodeOptions {#TtyDecodeOptions}

<!-- seed -->
- `mousePixels` (boolean, optional): The terminal reports the mouse in pixels.
