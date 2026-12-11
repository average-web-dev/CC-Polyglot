---
module: image
group: Terminal and graphics
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# image

<!-- seed -->
Pictures on a terminal: `import image from 'image'`.

- `loadNfp(path)` / `parseNfp(text)` and `loadNft` / `parseNft` read paint's `.nfp` and text `.nft` images.
- `drawImage(term, image, { x, y })`, `drawPixel`, `drawLine(term, from, to, color)`, `drawBox`, `drawFilledBox`.

## parseNfp {#parseNfp}

<!-- seed -->
Parse .nfp text: one blit digit (`0` white … `f` black) per pixel; anything else is transparent.

## loadNfp {#loadNfp}

<!-- seed -->
Read and parse an .nfp file.

## parseNft {#parseNft}

<!-- seed -->
Parse .nft text: `\x1F<digit>` sets the text colour, `\x1E<digit>` the background; each line starts white on black.

## loadNft {#loadNft}

<!-- seed -->
Read and parse an .nft file.

## blitDigit {#blitDigit}

<!-- seed -->
The blit digit of a color index (`ColorIndex.WHITE` → `'0'`, `ColorIndex.BLACK` → `'f'`).

## drawPixel {#drawPixel}

<!-- seed -->
Colour one cell. Cells outside the Term are skipped, as by every function here.

## drawLine {#drawLine}

<!-- seed -->
A straight line from `from` to `to` (both included).

## drawBox {#drawBox}

<!-- seed -->
The outline of the box with the corners `from` and `to`.

## drawFilledBox {#drawFilledBox}

<!-- seed -->
The box with the corners `from` and `to`, filled.

## drawImage {#drawImage}

<!-- seed -->
A pixel or text image with its top left corner at `at` (transparent pixels keep what is there).
