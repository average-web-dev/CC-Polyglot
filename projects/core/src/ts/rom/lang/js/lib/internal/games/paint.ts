// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/games/paint.ts — the picture of `paint` without a terminal: a pixel grid with drawing tools, undo
// and the .nfp text format (the loading half is image.parseNfp).

import { blitDigit } from '/rom/lang/js/lib/image';

export type Pixel = ColorIndex | null;

export type Tool = 'pencil' | 'line' | 'box' | 'filled' | 'fill' | 'eraser';

export const TOOLS: readonly Tool[] = ['pencil', 'line', 'box', 'filled', 'fill', 'eraser'];

export interface Point { x: number; y: number }

const MAX_UNDO = 50;

export class Picture {
    #rows: Pixel[][];
    #undo: Pixel[][][] = [];
    #redo: Pixel[][][] = [];
    /** Unsaved changes. */
    modified = false;

    constructor(rows: Pixel[][] = []) {
        this.#rows = rows.map((row) => row.slice());
    }

    get width(): number {
        return this.#rows.reduce((w, row) => Math.max(w, row.length), 0);
    }

    get height(): number {
        return this.#rows.length;
    }

    get(x: number, y: number): Pixel {
        return this.#rows[y]?.[x] ?? null;
    }

    /** A copy of the pixels, rows padded to the width. */
    rows(): Pixel[][] {
        let w = this.width;
        return this.#rows.map((row) => { let r = row.slice(); while (r.length < w) r.push(null); return r; });
    }

    /** Remember the picture for undo; call before a change (a whole stroke is one step). */
    checkpoint(): void {
        this.#undo.push(this.rows());
        if (this.#undo.length > MAX_UNDO) this.#undo.shift();
        this.#redo = [];
    }

    undo(): boolean {
        let previous = this.#undo.pop();
        if (previous === undefined) return false;
        this.#redo.push(this.rows());
        this.#rows = previous;
        this.modified = true;
        return true;
    }

    redo(): boolean {
        let next = this.#redo.pop();
        if (next === undefined) return false;
        this.#undo.push(this.rows());
        this.#rows = next;
        this.modified = true;
        return true;
    }

    /** Set a pixel, growing the picture as needed; null erases (rows are trimmed on save). */
    set(x: number, y: number, color: Pixel): void {
        if (x < 0 || y < 0) return;
        if (color === null && this.get(x, y) === null) return;
        while (this.#rows.length <= y) this.#rows.push([]);
        let row = this.#rows[y];
        while (row.length <= x) row.push(null);
        row[x] = color;
        this.modified = true;
    }

    line(a: Point, b: Point, color: Pixel): void {
        for (let p of linePoints(a, b)) this.set(p.x, p.y, color);
    }

    box(a: Point, b: Point, color: Pixel, filled: boolean): void {
        let left = Math.min(a.x, b.x), right = Math.max(a.x, b.x);
        let top = Math.min(a.y, b.y), bottom = Math.max(a.y, b.y);
        for (let y = top; y <= bottom; y++) {
            for (let x = left; x <= right; x++) {
                if (filled || x === left || x === right || y === top || y === bottom) this.set(x, y, color);
            }
        }
    }

    /** Flood fill (4-connected) of the region around `at`, within `limit` (the canvas), also over empty space. */
    fill(at: Point, color: Pixel, limit: Point): void {
        let target = this.get(at.x, at.y);
        if (target === color || at.x < 0 || at.y < 0 || at.x >= limit.x || at.y >= limit.y) return;
        let stack = [at];
        while (stack.length > 0) {
            let { x, y } = stack.pop() as Point;
            if (x < 0 || y < 0 || x >= limit.x || y >= limit.y || this.get(x, y) !== target) continue;
            this.set(x, y, color);
            stack.push({ x: x + 1, y }, { x: x - 1, y }, { x, y: y + 1 }, { x, y: y - 1 });
        }
    }

    /** .nfp text: one blit digit per pixel, a space for a transparent one; trailing blanks and rows are dropped. */
    toNfp(): string {
        let lines = this.#rows.map((row) => row.map((p) => p === null ? ' ' : blitDigit(p)).join('').replace(/ +$/, ''));
        while (lines.length > 0 && lines[lines.length - 1] === '') lines.pop();
        return lines.map((l) => l + '\n').join('');
    }
}

/** Bresenham: the cells from a to b, both included. */
export function linePoints(a: Point, b: Point): Point[] {
    let out: Point[] = [];
    let dx = Math.abs(b.x - a.x), dy = -Math.abs(b.y - a.y);
    let sx = a.x < b.x ? 1 : -1, sy = a.y < b.y ? 1 : -1;
    let error = dx + dy;
    let x = a.x, y = a.y;
    while (true) {
        out.push({ x, y });
        if (x === b.x && y === b.y) break;
        let e2 = 2 * error;
        if (e2 >= dy) { error += dy; x += sx; }
        if (e2 <= dx) { error += dx; y += sy; }
    }
    return out;
}
