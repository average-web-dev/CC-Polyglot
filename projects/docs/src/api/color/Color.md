---
module: color
class: Color
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Color

An RGBA colour: red, green and blue from 0 to 255, and an opacity (alpha) from 0 (transparent) to 1 (opaque, the
default), as in CSS. A colour has no name and cannot be changed: its methods give new colours.

## Color {#Color}

Makes a colour from its red, green, blue and opacity. A colour can also be made from text (`#rrggbb`, `#rrggbbaa`,
`#rgb`, `#rgba`), from a number `0xRRGGBB` (opaque), from anything with the channels, or from a list of them; two
colours can be compared.

## from {#Color.from}

A colour from a hex string (`#rrggbb`, `#rrggbbaa`, `#rgb`, `#rgba`), a `0xRRGGBB` number (opaque), a table or object
with r, g, b and an optional a, or a list of them; a colour is returned as it is.

## a {#Color.a}

The opacity: 0 transparent to 1 opaque.

## equals {#Color.equals}

Whether another colour has the same channels, opacity included.

## add {#Color.add}

Two colours added, as light mixes, each in proportion to its opacity: the opacities add up (to at most 1), the
channels are the sum weighted by opacity, divided by that (at most 255). Two opaque colours simply add up; adding a
transparent one changes nothing.

## lighten {#Color.lighten}

A brighter colour: red, green and blue moved a share (0 to 1) of the way to 255 (1 is white). The opacity stays.

## darken {#Color.darken}

A darker colour: red, green and blue moved a share (0 to 1) of the way to 0 (1 is black). The opacity stays.

## withAlpha {#Color.withAlpha}

The same colour with another opacity.

## toNumber {#Color.toNumber}

The colour as a number `0xRRGGBB`, without its opacity.

## toString {#Color.toString}

The colour as text: `#rrggbb`, or `#rrggbbaa` when it is not opaque.

## toJSON {#Color.toJSON}

The colour as text, for JSON.

## r {#Color.r}

The red channel, 0 to 255.

## g {#Color.g}

The green channel, 0 to 255.

## b {#Color.b}

The blue channel, 0 to 255.

## toHex {#Color.toHex}

The colour as text in Lua: `#rrggbb`, or `#rrggbbaa` when it is not opaque. `tostring(c)` gives the same.
