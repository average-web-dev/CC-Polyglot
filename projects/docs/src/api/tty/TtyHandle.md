---
module: tty
class: TtyHandle
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# TtyHandle

## TtyHandle {#TtyHandle}

A terminal of the computer as the system holds it: its three pipes, its modes and size, and the display of the device
that shows it. Every `TTY` holds one as its `handle`, and the `screen` module gives the consoles' ones; the programs
that run on it read and write its pipes.

## getId {#TtyHandle.getId}

The terminal's id.

## getStdin {#TtyHandle.getStdin}

The pipe programs read from; writing to it is like typing.

## getStdout {#TtyHandle.getStdout}

The pipe programs write their output to.

## getStderr {#TtyHandle.getStderr}

The pipe programs write their errors to.

## isRaw {#TtyHandle.isRaw}

Whether the terminal is in raw mode (input reaches programs as typed) rather than in cooked mode (line editing and
echo).

## setRaw {#TtyHandle.setRaw}

Switches raw mode on or off.

## getSize {#TtyHandle.getSize}

The terminal's size in characters.

## isColor {#TtyHandle.isColor}

Whether the device that shows the terminal shows colours; a virtual terminal does.

## getCursorColumn {#TtyHandle.getCursorColumn}

The column of the cursor on the device that shows the terminal.

## getModes {#TtyHandle.getModes}

The escape sequences that turn on the modes programs asked the device for and that are on now (alternate screen, mouse
reports, bracketed paste). Job control saves them when a program is stopped and writes them again when it continues.

## isMousePixels {#TtyHandle.isMousePixels}

Whether the device reports the mouse in pixels (6 × 9 per cell) rather than in cells.

## getPaletteColor {#TtyHandle.getPaletteColor}

The colour the device shows for a colour index: the one a program set, else the default.

## setSize {#TtyHandle.setSize}

Changes the size of a virtual terminal.

## isResizable {#TtyHandle.isResizable}

Whether the size can be changed with `setSize`: only a virtual terminal's can.

## hasFramebuffer {#TtyHandle.hasFramebuffer}

Whether the device that shows the terminal has a display a program can draw on directly: screen consoles and monitors
do, virtual terminals do not.

## openFramebuffer {#TtyHandle.openFramebuffer}

Takes the display of the device that shows the terminal for drawing pixels, until the framebuffer is closed or the
program ends. Only the program group in the terminal's foreground may (`EPERM` otherwise); fails with `EBUSY` while
another program holds it and `ENODEV` without a display.
