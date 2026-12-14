---
module: screen
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# screen

The computer's screen and its virtual consoles. Each console is a TTY of its own; one is shown at a time, and Alt+1 to
Alt+9 switch between them, as this module does. An advanced computer has several consoles (the server's
`advanced_consoles`, 4 by default), a normal computer one.

### Scrollback
Each console keeps the last rows that scrolled off its top (the server's `scrollback_lines`, 500 by default), with
their colours. Shift+PageUp and Shift+PageDown scroll back and forth by half a screen, Shift+Up and Shift+Down by a
row, Shift+Home and Shift+End jump to the oldest row and back to the bottom; the mouse wheel scrolls too, unless a
program asked for the mouse. While scrolled back, `[+n]` in the top right corner says by how many rows, the view stays
put as output arrives, and any other key returns to the bottom. Programs do not see these keys.

Full-screen programs on the alternate screen (`vi`, `less`, `man`) have no scrollback: there the keys go to the
program, and the wheel sends cursor keys up and down (an escape sequence turns that off). `clear` empties the
scrollback (`clear -x` keeps it), as does the escape sequence that clears it.

## activate {#activate}

Takes over the screen: from now on it shows the visible console, and keyboard and mouse input go to it.

## isActive {#isActive}

Whether the screen shows the consoles yet.

## getConsoles {#getConsoles}

The TTYs of the virtual consoles, in order.

## getConsole {#getConsole}

The TTY of a virtual console, counted from 0 (from 1 in Lua).

## getConsoleCount {#getConsoleCount}

The number of virtual consoles.

## getVisible {#getVisible}

The console that is shown, counted from 0 (from 1 in Lua).

## show {#show}

Shows another console; the bus announces `console_show`.

## isColor {#isColor}

Whether the screen can show colours (an advanced computer).
