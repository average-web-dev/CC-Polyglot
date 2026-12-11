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

<!-- seed -->
Anything with integer `r`, `g` and `b` channels (0–255), and optionally alpha `a` (0–1, default 1).

- `r` (number)
- `g` (number)
- `b` (number)
- `a` (number, optional)
