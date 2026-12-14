---
module: tty
class: TTY
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# TTY

A terminal: an input side that programs read (what is typed into it goes through its line editing) and two output
sides that programs write to. A terminal of a device (a screen console, a monitor) shows its output there; a virtual
terminal is shown nowhere, and its output is read by the program that made it.

## TTY {#TTY}

Makes a virtual terminal of a size (51 × 19 by default).

## from {#TTY.from}

Wraps a terminal of the computer (a screen console's, a monitor's) in a terminal object, with its streams.

## stdin {#TTY.stdin}

The input stream of the terminal, what programs on it read.

## stdout {#TTY.stdout}

The output stream of the terminal, what programs on it write.

## stderr {#TTY.stderr}

The error output stream of the terminal.

## handle {#TTY.handle}

The terminal of the computer behind the object, for passing it to the functions that take one (starting a program on
it).

## columns {#TTY.columns}

The width of the terminal, in columns.

## rows {#TTY.rows}

The height of the terminal, in rows.

## isRaw {#TTY.isRaw}

Whether the terminal is in raw mode: input is handed over key by key, without line editing.

## setRawMode {#TTY.setRawMode}

Switches raw mode on or off.

## isColor {#TTY.isColor}

Whether the terminal shows colours.

## setSize {#TTY.setSize}

Changes the size of a virtual terminal. Its output stream reports the new size.

## readOutput {#TTY.readOutput}

Waits for what programs write to a virtual terminal's output and gives it; nothing once the output has ended.

## readErrorOutput {#TTY.readErrorOutput}

The same for a virtual terminal's error output.

## input {#TTY.input}

Types text into the terminal: it goes through the terminal's line editing as if it had been typed.

## cursorColumn {#TTY.cursorColumn}

The column of the cursor on the device that shows the terminal (0 at the start of a line); nothing for a virtual
terminal.

## hasFramebuffer {#TTY.hasFramebuffer}

Whether the device that shows the terminal can show pixels (a screen console, a pocket computer, a monitor).

## openFramebuffer {#TTY.openFramebuffer}

Takes the display of the device that shows the terminal for drawing pixels (see Drawing pixels on the
[tty](../tty.md) page).
