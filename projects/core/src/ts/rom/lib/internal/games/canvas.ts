// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/games/canvas.ts — a cell buffer the games draw into; flush() writes the rows that changed (one
// batched write of blit runs), and a resize starts from a cleared buffer.

import { ColorIndex, type Term } from '/rom/lib/term';
import { CSI } from '/rom/lib/tty';

/** Blit digit of a colour index: index c is digit 15 - c. */
const DIGITS = '0123456789abcdef';
const digit = (color: ColorIndex): string => DIGITS.charAt(15 - color);

export class Canvas {
    width = 0;
    height = 0;
    #text: string[][] = [];
    #fg: ColorIndex[][] = [];
    #bg: ColorIndex[][] = [];
    #dirty: boolean[] = [];
    readonly #term: Term;

    constructor(term: Term) {
        this.#term = term;
        this.resize();
    }

    /** Take the Term's current size; everything is blank and redrawn by the next flush(). */
    resize(): void {
        let { width, height } = this.#term.getSize();
        this.width = width;
        this.height = height;
        this.#text = [];
        this.#fg = [];
        this.#bg = [];
        for (let y = 0; y < height; y++) {
            this.#text.push(new Array<string>(width).fill(' '));
            this.#fg.push(new Array<ColorIndex>(width).fill(ColorIndex.WHITE));
            this.#bg.push(new Array<ColorIndex>(width).fill(ColorIndex.BLACK));
        }
        this.#dirty = new Array<boolean>(height).fill(true);
    }

    /** Write every row again on the next flush() (the screen was cleared behind the canvas's back). */
    invalidate(): void {
        this.#dirty.fill(true);
    }

    /** Blank the canvas; rows that end up unchanged are not written again. */
    clear(bg: ColorIndex = ColorIndex.BLACK): void {
        for (let y = 0; y < this.height; y++) this.#set(y, 0, this.width, ' ', ColorIndex.WHITE, bg);
    }

    #set(y: number, from: number, to: number, ch: string | undefined, fg: ColorIndex, bg: ColorIndex | undefined, text?: string): void {
        let texts = this.#text[y], fgs = this.#fg[y], bgs = this.#bg[y];
        for (let x = from; x < to; x++) {
            let c = text !== undefined ? text.charAt(x - from) : ch as string;
            let nb = bg ?? bgs[x];
            if (texts[x] !== c || fgs[x] !== fg || bgs[x] !== nb) {
                texts[x] = c;
                fgs[x] = fg;
                bgs[x] = nb;
                this.#dirty[y] = true;
            }
        }
    }

    /** Write `text` at (x, y), clipped to the canvas; `bg` undefined keeps the background there. */
    put(x: number, y: number, text: string, fg: ColorIndex, bg?: ColorIndex): void {
        if (y < 0 || y >= this.height) return;
        let skip = Math.max(0, -x);
        let from = x + skip, to = Math.min(this.width, x + text.length);
        if (from >= to) return;
        this.#set(y, from, to, undefined, fg, bg, text.slice(skip, skip + to - from));
    }

    /** A solid block of `w` × `h` cells. */
    fill(x: number, y: number, w: number, h: number, bg: ColorIndex): void {
        for (let j = 0; j < h; j++) {
            let row = y + j;
            if (row < 0 || row >= this.height) continue;
            let from = Math.max(0, x), to = Math.min(this.width, x + w);
            if (from < to) this.#set(row, from, to, ' ', ColorIndex.WHITE, bg);
        }
    }

    /** Centered text on row `y`. */
    center(y: number, text: string, fg: ColorIndex, bg?: ColorIndex): void {
        this.put(Math.floor((this.width - text.length) / 2), y, text, fg, bg);
    }

    /** Lines of text as a centered block (a message box), each padded by a space. */
    banner(lines: string[], fg: ColorIndex, bg: ColorIndex): void {
        let top = Math.floor((this.height - lines.length) / 2);
        let width = Math.max(...lines.map((l) => l.length)) + 2;
        lines.forEach((line, i) => {
            let padded = (' ' + line).padEnd(width, ' ');
            this.center(top + i, padded, fg, bg);
        });
    }

    flush(): void {
        let out = '';
        for (let y = 0; y < this.height; y++) {
            if (!this.#dirty[y]) continue;
            this.#dirty[y] = false;
            let fg = '', bg = '';
            for (let x = 0; x < this.width; x++) {
                fg += digit(this.#fg[y][x]);
                bg += digit(this.#bg[y][x]);
            }
            out += CSI.cursorTo(0, y) + CSI.blit(this.#text[y].join(''), fg, bg);
        }
        if (out !== '') process.stdout.write(out);
    }
}
