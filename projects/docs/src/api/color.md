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
