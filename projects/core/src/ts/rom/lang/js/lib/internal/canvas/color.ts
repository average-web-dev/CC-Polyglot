// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/canvas/color.ts — mapping RGB colours onto a 16-colour palette (#90).

const PALETTE_SIZE = 16;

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

/** At most `count` colours representing `colors` (median cut: split the box with the widest channel at its median). */
export function medianCut(colors: readonly number[], count: number): number[] {
    if (colors.length === 0 || count <= 0) return [];
    let unique = [...new Set(colors)];
    if (unique.length <= count) return unique;
    let boxes: number[][] = [colors.slice()];
    let channel = (c: number, shift: number): number => (c >> shift) & 0xff;
    let widest = (box: number[]): [number, number] => {
        let best = 16, range = -1;
        for (let shift of [16, 8, 0]) {
            let lo = 255, hi = 0;
            for (let c of box) { let v = channel(c, shift); if (v < lo) lo = v; if (v > hi) hi = v; }
            if (hi - lo > range) { range = hi - lo; best = shift; }
        }
        return [best, range];
    };
    while (boxes.length < count) {
        let pick = -1, pickRange = 0, pickShift = 16;
        boxes.forEach((box, i) => {
            let [shift, range] = widest(box);
            if (range > pickRange) { pick = i; pickRange = range; pickShift = shift; }
        });
        if (pick < 0) break;
        let box = boxes[pick].sort((a, b) => channel(a, pickShift) - channel(b, pickShift));
        let middle = box.length >> 1;
        boxes.splice(pick, 1, box.slice(0, middle), box.slice(middle));
    }
    return boxes.map((box) => {
        let r = 0, g = 0, b = 0;
        for (let c of box) { r += c >> 16; g += (c >> 8) & 0xff; b += c & 0xff; }
        let n = box.length;
        return Math.round(r / n) << 16 | Math.round(g / n) << 8 | Math.round(b / n);
    });
}
