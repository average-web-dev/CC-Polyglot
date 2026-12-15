---
module: image
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# image

Pictures in character cells on a [`Term`](./term/Term.md): pixel images, where each cell is one pixel of a colour, and
text images, where each cell has a character, a text colour and a background. The module reads the `.nfp` (paint) and
`.nft` (text) formats and draws pixels, lines, boxes and images. Cells outside the terminal are skipped.

## parseNfp {#parseNfp}

A pixel image from `.nfp` text: one digit per pixel (`0` white to `f` black, as blit colours go); anything else is
transparent.

## loadNfp {#loadNfp}

Reads an `.nfp` file into a pixel image.

## parseNft {#parseNft}

A text image from `.nft` text: the control character 0x1F followed by a digit sets the text colour, 0x1E followed by a
digit the background; every line starts white on black.

## loadNft {#loadNft}

Reads an `.nft` file into a text image.

## blitDigit {#blitDigit}

The blit digit of a colour index: white is `0`, black `f`.

## drawPixel {#drawPixel}

Colours one cell.

## drawLine {#drawLine}

Draws a straight line of cells between two cells, both included.

## drawBox {#drawBox}

Draws the outline of the box with two corners.

## drawFilledBox {#drawFilledBox}

Draws the box with two corners, filled.

## drawImage {#drawImage}

Draws a pixel or text image from a top left cell; transparent pixels keep what is there.

## TextImageRow {#TextImageRow}

A row of a text image: three strings of the same length, one character per cell.

- `text` (string): the characters.
- `textColor` (string): the colour of each character, as a colour digit.
- `backgroundColor` (string): the background of each character, as a colour digit.

## parseImage {#parseImage}

A pixel image from `.nfp` text, in Lua (Lua's form of `parseNfp`, named after `paintutils`): a row per line, a colour
index per pixel. A pixel that is no colour digit is transparent, `false`, as a Lua table cannot hold `nil`.

## loadImage {#loadImage}

A pixel image read from an `.nfp` file, in Lua (Lua's form of `loadNfp`); `nil` and the error when the file cannot be
read.

## NftRow {#NftRow}

A row of a text image in Lua, named as CC's `nft` names it.

- `text` (string): the characters.
- `foreground` (string): the colour of each character, as a colour digit.
- `background` (string): the background of each character, as a colour digit.
