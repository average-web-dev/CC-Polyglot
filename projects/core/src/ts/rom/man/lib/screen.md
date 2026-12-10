# screen

The computer's screen and its virtual consoles: `getConsoleCount()`, `getConsoles()`, `getVisible()`, `show(n)`
(Alt+1…9 does the same), `isColor()`, `getConsole(n)` (its TTY).

## Scrollback

Each console keeps the last rows that scrolled off its top (`scrollback_lines` in the server config, 500 by default),
with their colours. Shift+PageUp / Shift+PageDown scroll back and forth by half a screen, Shift+Up / Shift+Down by a
row, Shift+Home / Shift+End jump to the oldest row and back to the bottom; the mouse wheel scrolls too, unless a
program asked for the mouse. While scrolled back, `[+n]` in the top right corner says how many rows, the view stays put
as output arrives, and any other key returns to the bottom. Programs do not see these keys.

Full-screen programs on the alternate screen (`vi`, `less`, `man`) have no scrollback: there the keys go to the
program, and the wheel sends cursor up / down keys (`CSI.alternateScroll(false)` stops that). `clear` empties the
scrollback (`clear -x` keeps it), as does `CSI.clearScrollback`.

## See also

`chvt`, `tty`.
