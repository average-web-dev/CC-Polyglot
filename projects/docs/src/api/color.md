---
module: color
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# color

Colours: an RGBA [`Color`](color/Color.md), what a palette entry of a TTY or a canvas shows, and the ids of the 16
dyes.

## Dye {#Dye}

The 16 dyes of the game by id, from white (0) to black (15): white, orange, magenta, light blue, yellow, lime, pink,
grey, light grey, cyan, purple, blue, brown, green, red, black. They name the channels of a bundled cable and the
colours of wool.

## RgbaChannels {#RgbaChannels}

A colour as its channels: anything with these fields can be given where a colour is expected.

- `r` (number): red, a whole number from 0 to 255.
- `g` (number): green, from 0 to 255.
- `b` (number): blue, from 0 to 255.
- `a` (number, optional): the opacity, from 0 (transparent) to 1 (opaque); 1 if not given.

## new {#new}

A colour from its red, green and blue (whole numbers from 0 to 255) and an optional opacity (0 to 1, 1 if not
given), in Lua: Lua's form of `new Color(…)`. A colour is a table of its channels whose methods give new colours;
`==` compares two colours, `+` adds them and `tostring` gives the hex text.

## from {#from}

A colour from a hex string (`#rrggbb`, `#rrggbbaa`, `#rgb`, `#rgba`), a `0xRRGGBB` number (opaque), a table with r,
g, b and an optional a, or a list of them; a colour is returned as it is. In Lua: text that is no colour gives `nil`
and an error (`ERR_INVALID_ARG_VALUE`), as input a program must expect.

## isColor {#isColor}

Whether a value is a colour made by `new` or `from`, in Lua (where JavaScript has `instanceof Color`).

## dye {#dye}

The 16 dyes by id in Lua, as CC names its colours: `color.dye.white` (0) to `color.dye.black` (15), with `lightBlue`,
`lightGray` and the British `grey` / `lightGrey`. They are Minecraft's ids as in JavaScript, not CC's bit masks. The
table is read-only, and a name that is no dye is an error.

## DyeIds {#DyeIds}

The type of `color.dye` in Lua's type stubs: one field per dye, with its id.

- `white` (number): 0.
- `orange` (number): 1.
- `magenta` (number): 2.
- `lightBlue` (number): 3.
- `yellow` (number): 4.
- `lime` (number): 5.
- `pink` (number): 6.
- `gray` (number): 7.
- `grey` (number): 7.
- `lightGray` (number): 8.
- `lightGrey` (number): 8.
- `cyan` (number): 9.
- `purple` (number): 10.
- `blue` (number): 11.
- `brown` (number): 12.
- `green` (number): 13.
- `red` (number): 14.
- `black` (number): 15.
