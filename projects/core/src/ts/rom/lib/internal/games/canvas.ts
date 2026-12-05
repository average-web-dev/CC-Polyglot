// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/games/canvas.ts — a cell buffer the games draw into; flush() writes the rows that changed as blit
// runs (so the games never move the cursor cell by cell), and a resize starts from a cleared buffer.

import { ColorIndex, type Term } from '/rom/lib/term';
import { blitDigit } from '/rom/lib/image';

export class Canvas {
    width: number;
    height: number;
    #text: string[][] = [];
    #fg: ColorIndex[][] = [];
    #bg: ColorIndex[][] = [];
    #shown: (string | undefined)[] = [];
    readonly #term: Term;

    constructor(term: Term) {
        this.#term = term;
        this.width = 0;
        this.height = 0;
        this.resize();
    }

    /** Take the Term's current size; everything is blank and redrawn by the next flush(). */
    resize(): void {
        let { width, height } = this.#term.getSize();
        this.width = width;
        this.height = height;
        this.#shown = [];
        this.clear();
    }

    clear(bg: ColorIndex = ColorIndex.BLACK): void {
        this.#text = [];
        this.#fg = [];
        this.#bg = [];
        for (let y = 0; y < this.height; y++) {
            this.#text.push(new Array<string>(this.width).fill(' '));
            this.#fg.push(new Array<ColorIndex>(this.width).fill(ColorIndex.WHITE));
            this.#bg.push(new Array<ColorIndex>(this.width).fill(bg));
        }
    }

    /** Write `text` at (x, y), clipped to the canvas; `bg` undefined keeps the background there. */
    put(x: number, y: number, text: string, fg: ColorIndex, bg?: ColorIndex): void {
        if (y < 0 || y >= this.height) return;
        for (let i = 0; i < text.length; i++) {
            let cx = x + i;
            if (cx < 0 || cx >= this.width) continue;
            this.#text[y][cx] = text.charAt(i);
            this.#fg[y][cx] = fg;
            if (bg !== undefined) this.#bg[y][cx] = bg;
        }
    }

    /** A solid block of `w` × `h` cells. */
    fill(x: number, y: number, w: number, h: number, bg: ColorIndex): void {
        for (let j = 0; j < h; j++) this.put(x, y + j, ' '.repeat(w), 15, bg);
    }

    /** Centered text on row `y`. */
    center(y: number, text: string, fg: ColorIndex, bg?: ColorIndex): void {
        this.put(Math.floor((this.width - text.length) / 2), y, text, fg, bg);
    }

    flush(): void {
        let term = this.#term;
        for (let y = 0; y < this.height; y++) {
            let text = this.#text[y].join('');
            let fg = this.#fg[y].map(blitDigit).join('');
            let bg = this.#bg[y].map(blitDigit).join('');
            let key = text + '\0' + fg + '\0' + bg;
            if (this.#shown[y] === key) continue;
            this.#shown[y] = key;
            term.setCursorPos({ x: 0, y });
            term.blit(text, fg, bg);
        }
    }
}
