---
module: term
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# term

Drawing text on a terminal and reading its keys: the cursor, colours, the palette, columns and pages. A
[`Term`](term/Term.md) draws by writing escape sequences to a terminal, so it works on any terminal: a console of the
computer's screen, a monitor, a virtual terminal.

## ColorIndex {#ColorIndex}

The names of the 16 colours of a terminal, by their number, in the order of the ANSI colours: black (0), red,
green, brown, blue, purple, cyan, light grey, grey, pink, lime, yellow, light blue, magenta, orange, white (15).

## Key {#Key}

The physical keys of the keyboard, as key events name them; the same as `tty`'s.

## InputType {#InputType}

The kinds of input event; the same as `tty`'s.

## MouseAction {#MouseAction}

What a mouse event reports; the same as `tty`'s.

## MouseButton {#MouseButton}

The mouse buttons; the same as `tty`'s.

## TermSize {#TermSize}

The size of a terminal.

- `width` (number): its width in characters.
- `height` (number): its height in lines.

## CursorPosition {#CursorPosition}

A cursor position.

- `x` (number): the column, counted from 0 (from 1 in Lua).
- `y` (number): the row, counted from 0 (from 1 in Lua).
