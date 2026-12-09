// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/canvas/encode.ts — 2×3 pixels per character cell (#90): CC's block characters 128–159 and the
// Unicode sextants that show the same patterns, with two colours per cell.
//
// The pixels of a cell are bits, row by row: 1 2 / 4 8 / 16 32. CC's character for a pattern is 128 + bits with the
// bottom right pixel (32) always the background, so a pattern with that bit set is drawn inverted with the colours
// swapped. Colours are palette indices (0–15, as on the TTY); blit digit = 15 - index.

/** The number of pixels per cell: 2 columns × 3 rows. */
export const CELL_WIDTH = 2;
export const CELL_HEIGHT = 3;
const CELL_PIXELS = CELL_WIDTH * CELL_HEIGHT;
const BOTTOM_RIGHT = 32;
const ALL_PIXELS = 63;
const BLOCK_BASE = 128;
const PALETTE_SIZE = 16;
const DIGITS = '0123456789abcdef';

/** The blit digit of a palette index. */
export function digit(index: number): string {
    return DIGITS.charAt(15 - index);
}

/**
 * "Redmean": a cheap approximation of how different two colours (0xRRGGBB) look; the TTY uses the same to map RGB
 * onto its palette.
 */
export function colorDistance(a: number, b: number): number {
    let r1 = a >> 16, g1 = (a >> 8) & 0xff, b1 = a & 0xff;
    let r2 = b >> 16, g2 = (b >> 8) & 0xff, b2 = b & 0xff;
    let mean = (r1 + r2) / 2;
    let dr = r1 - r2, dg = g1 - g2, db = b1 - b2;
    return (2 + mean / 256) * dr * dr + 4 * dg * dg + (2 + (255 - mean) / 256) * db * db;
}

/** The palette index whose colour is nearest to `rgb`. */
export function nearestIndex(palette: ArrayLike<number>, rgb: number): number {
    let best = 0, bestDistance = Infinity;
    for (let i = 0; i < PALETTE_SIZE; i++) {
        let distance = colorDistance(palette[i], rgb);
        if (distance < bestDistance) {
            best = i;
            bestDistance = distance;
        }
    }
    return best;
}

/** For each pair of palette indices (a * 16 + b), how different their colours look. */
export function distanceTable(palette: ArrayLike<number>): Float64Array {
    let table = new Float64Array(PALETTE_SIZE * PALETTE_SIZE);
    for (let a = 0; a < PALETTE_SIZE; a++) {
        for (let b = 0; b < PALETTE_SIZE; b++) table[a * PALETTE_SIZE + b] = colorDistance(palette[a], palette[b]);
    }
    return table;
}

/**
 * Encode one cell: its six pixels (palette indices, row by row) as CC's block character and two colours, packed as
 * `char | fg << 8 | bg << 12` (char 128–159, fg / bg palette indices). The cell keeps its two most common colours
 * (on a tie `background` first, so shapes don't bleed into it); every other pixel takes the nearer of them.
 *
 * @param counts Scratch space of 16 entries, all 0 on entry and on return.
 */
export function encodeCell(
    pixels: ArrayLike<number>, offset: number, stride: number, background: number,
    distances: Float64Array, counts: Uint8Array,
): number {
    let p0 = pixels[offset], p1 = pixels[offset + 1];
    let p2 = pixels[offset + stride], p3 = pixels[offset + stride + 1];
    let p4 = pixels[offset + 2 * stride], p5 = pixels[offset + 2 * stride + 1];
    if (p0 === p1 && p0 === p2 && p0 === p3 && p0 === p4 && p0 === p5) return BLOCK_BASE | p0 << 8 | p0 << 12;

    counts[p0]++; counts[p1]++; counts[p2]++; counts[p3]++; counts[p4]++; counts[p5]++;
    let back = -1, fore = -1, backCount = 0, foreCount = 0;
    for (let i = 0; i < CELL_PIXELS; i++) {
        let c = pixels[offset + (i >> 1) * stride + (i & 1)];
        let n = counts[c];
        if (c === back || c === fore) continue;
        if (n > backCount || (n === backCount && c === background)) {
            fore = back;
            foreCount = backCount;
            back = c;
            backCount = n;
        } else if (n > foreCount || (n === foreCount && c === background)) {
            fore = c;
            foreCount = n;
        }
    }
    counts[p0] = 0; counts[p1] = 0; counts[p2] = 0; counts[p3] = 0; counts[p4] = 0; counts[p5] = 0;
    if (fore < 0) fore = back;

    let bits = 0;
    for (let i = 0; i < CELL_PIXELS; i++) {
        let c = pixels[offset + (i >> 1) * stride + (i & 1)];
        if (c === fore || (c !== back && distances[c * PALETTE_SIZE + fore] < distances[c * PALETTE_SIZE + back])) {
            bits |= 1 << i;
        }
    }
    if (bits & BOTTOM_RIGHT) {
        bits = ~bits & ALL_PIXELS;
        let swap = fore;
        fore = back;
        back = swap;
    }
    return (BLOCK_BASE + bits) | fore << 8 | back << 12;
}

/** The Unicode character showing the pattern of CC block character `code` (128–159): a sextant, ▌ or a space. */
export function sextant(code: number): string {
    let bits = code - BLOCK_BASE;
    if (bits === 0) return ' ';
    if (bits === (1 | 4 | 16)) return '▌';
    // The patterns of CC's characters never have the bottom right pixel, so ▐ and █ (which do) never come up.
    let index = bits - 1 - (bits > (1 | 4 | 16) ? 1 : 0);
    return String.fromCodePoint(0x1fb00 + index);
}
