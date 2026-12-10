// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/games/falling.ts — the rules of `falling` without a terminal: pieces of five to three cells fall into
// a well, full rows disappear. The pieces are our own set: a bar of three, a corner, a square, a long bar, a tee, a
// zigzag and a plus.

export interface Cell { x: number; y: number }

export interface PieceKind {
    name: string;
    color: ColorIndex;
    /** Cells of the unrotated piece, in a box of `size` × `size`. */
    cells: Cell[];
    size: number;
}

const kind = (name: string, color: ColorIndex, size: number, rows: string[]): PieceKind => {
    let cells: Cell[] = [];
    rows.forEach((row, y) => { for (let x = 0; x < row.length; x++) if (row.charAt(x) === '#') cells.push({ x, y }); });
    return { name, color, size, cells };
};

export const PIECES: readonly PieceKind[] = [
    kind('bar', 14, 3, ['...', '###', '...']),
    kind('corner', 10, 2, ['#.', '##']),
    kind('block', 11, 2, ['##', '##']),
    kind('long', 12, 4, ['....', '####', '....', '....']),
    kind('tee', 13, 3, ['.#.', '###', '...']),
    kind('zig', 9, 3, ['##.', '.##', '...']),
    kind('plus', 5, 3, ['.#.', '###', '.#.']),
];

export function rotate(piece: Cell[], size: number): Cell[] {
    return piece.map((c) => ({ x: size - 1 - c.y, y: c.x }));
}

export interface Falling { kind: PieceKind; cells: Cell[]; x: number; y: number }

export class FallingGame {
    readonly width: number;
    readonly height: number;
    /** Settled cells: the colour index, or -1 for empty. */
    grid: number[][];
    current: Falling | undefined;
    next: PieceKind;
    score = 0;
    lines = 0;
    over = false;
    readonly #random: () => number;

    constructor(width = 10, height = 18, random: () => number = Math.random) {
        this.width = width;
        this.height = height;
        this.#random = random;
        this.grid = Array.from({ length: height }, () => new Array<number>(width).fill(-1));
        this.next = this.#pick();
        this.spawn();
    }

    #pick(): PieceKind {
        return PIECES[Math.floor(this.#random() * PIECES.length)];
    }

    get level(): number {
        return 1 + Math.floor(this.lines / 8);
    }

    /** Ticks between two drops. */
    get interval(): number {
        return Math.max(2, 12 - this.level);
    }

    spawn(): void {
        let kind = this.next;
        this.next = this.#pick();
        let piece = { kind, cells: kind.cells.map((c) => ({ ...c })), x: Math.floor((this.width - kind.size) / 2), y: 0 };
        // Rows above the piece's first row stay empty: start so that its top cell is at row 0.
        piece.y = -Math.min(...piece.cells.map((c) => c.y));
        this.current = piece;
        if (!this.fits(piece.cells, piece.x, piece.y)) {
            this.over = true;
            this.current = undefined;
        }
    }

    fits(cells: Cell[], x: number, y: number): boolean {
        return cells.every((c) => {
            let gx = x + c.x, gy = y + c.y;
            return gx >= 0 && gx < this.width && gy < this.height && (gy < 0 || this.grid[gy][gx] < 0);
        });
    }

    move(dx: number): boolean {
        let p = this.current;
        if (p === undefined || !this.fits(p.cells, p.x + dx, p.y)) return false;
        p.x += dx;
        return true;
    }

    /** Rotate clockwise, nudging sideways up to two cells (or one row up) when the turned piece does not fit in place. */
    rotate(): boolean {
        let p = this.current;
        if (p === undefined) return false;
        let cells = rotate(p.cells, p.kind.size);
        for (let dy of [0, -1]) {
            for (let dx of [0, -1, 1, -2, 2]) {
                if (this.fits(cells, p.x + dx, p.y + dy)) {
                    p.cells = cells;
                    p.x += dx;
                    p.y += dy;
                    return true;
                }
            }
        }
        return false;
    }

    /** One row down; when the piece rests, it settles and the next one comes. Returns whether it moved. */
    drop(): boolean {
        let p = this.current;
        if (p === undefined) return false;
        if (this.fits(p.cells, p.x, p.y + 1)) {
            p.y++;
            return true;
        }
        this.settle();
        return false;
    }

    /** Drop the piece all the way; scores two points per row. */
    hardDrop(): void {
        let p = this.current;
        if (p === undefined) return;
        while (this.fits(p.cells, p.x, p.y + 1)) {
            p.y++;
            this.score += 2;
        }
        this.settle();
    }

    /** The row the piece would rest on (for the ghost). */
    landingY(): number {
        let p = this.current;
        if (p === undefined) return 0;
        let y = p.y;
        while (this.fits(p.cells, p.x, y + 1)) y++;
        return y;
    }

    settle(): void {
        let p = this.current;
        if (p === undefined) return;
        for (let c of p.cells) {
            let gy = p.y + c.y;
            if (gy < 0) { this.over = true; this.current = undefined; return; }
            this.grid[gy][p.x + c.x] = p.kind.color;
        }
        let cleared = this.clearRows();
        this.score += [0, 100, 300, 500, 800, 1200][Math.min(cleared, 5)] * (this.level);
        this.spawn();
    }

    clearRows(): number {
        let kept = this.grid.filter((row) => row.some((c) => c < 0));
        let cleared = this.height - kept.length;
        while (kept.length < this.height) kept.unshift(new Array<number>(this.width).fill(-1));
        this.grid = kept;
        this.lines += cleared;
        return cleared;
    }
}
