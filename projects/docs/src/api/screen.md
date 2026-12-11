---
module: screen
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# screen

<!-- seed -->
The computer's screen and its virtual consoles: `import screen from 'screen'`. `show(n)` shows a console (Alt+1…9
does the same), `getConsole(n)` is its TTY.

### Scrollback

Each console keeps the last rows that scrolled off its top (`scrollback_lines` in the server config, 500 by default),
with their colours. Shift+PageUp / Shift+PageDown scroll back and forth by half a screen, Shift+Up / Shift+Down by a
row, Shift+Home / Shift+End jump to the oldest row and back to the bottom; the mouse wheel scrolls too, unless a
program asked for the mouse. While scrolled back, `[+n]` in the top right corner says how many rows, the view stays put
as output arrives, and any other key returns to the bottom. Programs do not see these keys.

Full-screen programs on the alternate screen (`vi`, `less`, `man`) have no scrollback: there the keys go to the
program, and the wheel sends cursor up / down keys (`CSI.alternateScroll(false)` stops that). `clear` empties the
scrollback (`clear -x` keeps it), as does `CSI.clearScrollback`.

## activate {#activate}

<!-- seed -->
Take over the screen: from now on it shows the visible console, and keyboard and mouse input go to it.

## isActive {#isActive}

<!-- seed -->
Whether the screen shows the consoles yet.

## getConsoles {#getConsoles}

<!-- seed -->
The TTYs of the virtual consoles, in order.

## getConsole {#getConsole}

<!-- seed -->
The TTY of a virtual console.

## getConsoleCount {#getConsoleCount}

<!-- seed -->
The number of virtual consoles.

## getVisible {#getVisible}

<!-- seed -->
The console that is shown.

## show {#show}

<!-- seed -->
Show another console.

## isColor {#isColor}

<!-- seed -->
Whether the screen can show colours (an advanced computer).
