---
module: color
class: Color
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Color

<!-- seed -->
An RGBA color: r, g, b 0–255, alpha 0–1.

## Color {#Color}

<!-- seed -->


## a {#Color.a}

<!-- seed -->
Alpha: 0 transparent … 1 opaque.

## equals {#Color.equals}

<!-- seed -->
Whether `other` has the same channels (alpha included).

## add {#Color.add}

<!-- seed -->
The colors added (additive mixing, like light), each in proportion to its alpha: the result's alpha is the sum
(at most 1), its channels the alpha-weighted sum divided by that (at most 255). Two opaque colors simply add up;
adding something fully transparent changes nothing.

## lighten {#Color.lighten}

<!-- seed -->
Brighter: each of r, g, b moved `amount` (0–1) of the way to 255 (1 is white); alpha stays.

## darken {#Color.darken}

<!-- seed -->
Darker: each of r, g, b moved `amount` (0–1) of the way to 0 (1 is black); alpha stays.

## withAlpha {#Color.withAlpha}

<!-- seed -->
The same color with alpha `a` (0 transparent … 1 opaque).

## toNumber {#Color.toNumber}

<!-- seed -->
`0xRRGGBB` (without alpha).

## toString {#Color.toString}

<!-- seed -->
`'#rrggbb'`, or `'#rrggbbaa'` if not opaque.

## toJSON {#Color.toJSON}

<!-- seed -->
As toString.

## r {#Color.r}

<!-- seed -->


## g {#Color.g}

<!-- seed -->


## b {#Color.b}

<!-- seed -->

