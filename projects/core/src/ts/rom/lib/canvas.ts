// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/canvas.ts — `canvas`: pixel graphics on a TTY (#90). The display is one framebuffer of
// `columns × 2` by `rows × 3` square pixels, drawn with CC's 2×3 block characters (128–159).
//
//   import { Canvas } from 'canvas';
//   const canvas = new Canvas();                         // process.stdout; takes the display until close()
//   canvas.circle(40, 25, 12, ColorIndex.YELLOW, { fill: true });
//   canvas.line(0, 0, canvas.width - 1, canvas.height - 1, '#ff8000', { thickness: 2 });
//   canvas.text(1, 0, 'Score: 3', ColorIndex.WHITE);
//   canvas.render();                                     // only the cells that changed
//
// Backends: the display itself (a framebuffer, #91: screen consoles and monitors, nothing goes through the TTY), or
// ANSI on the alternate screen (CC's characters through the cc-blit sequence) for a virtual TTY; a pipe or a file gets
// Unicode sextants with truecolor SGR, one frame per render().
//
// Pixels hold palette indices (ColorIndex); RGB colours ('#rrggbb', [r, g, b], a Color) take the index whose palette
// colour is nearest. A character cell shows two colours: the two most common of its pixels (the background colour wins
// a tie), every other pixel the nearer of them.

import { Color, type ColorLike } from '/rom/lib/color';
import { EventEmitter } from '/rom/lib/internal/emitter';
import { CSI } from '/rom/lib/internal/csi';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE } from '/rom/lib/internal/errors';
import { validateInteger, validateNumber, validateObject, validateString } from '/rom/lib/internal/validators';
import {
    CELL_HEIGHT, CELL_WIDTH, digit, distanceTable, encodeCell, nearestIndex, sextant,
} from '/rom/lib/internal/canvas/encode';

const PALETTE_SIZE = 16;
const BLOCK_BASE = 128;
const NO_TEXT = -1;
const RESIZE = 'resize';

/** CC's default colours by palette index (blit digit = 15 - index). */
const DEFAULT_PALETTE = [
    0x111111, 0xcc4c4c, 0x57a64e, 0x7f664c, 0x3366cc, 0xb266e5, 0x4c99b2, 0x999999,
    0x4c4c4c, 0xf2b2cc, 0x7fcc19, 0xdede6c, 0x99b2f2, 0xe57fd8, 0xf2b233, 0xf0f0f0,
];

/** A colour to draw with: a palette index (ColorIndex, 0–15), or an RGB colour that becomes the nearest index. */
export type CanvasColor = number | Exclude<ColorLike, number>;

export interface CanvasOptions {
    /** Where to draw (default process.stdout). */
    output?: TtyWriteStream;
    /** Use the display directly when it has one (default true); false draws through the TTY with ANSI. */
    direct?: boolean;
    /** The colour of a cleared canvas (default ColorIndex.BLACK). */
    background?: CanvasColor;
}

export interface ShapeOptions {
    /** Fill the shape instead of drawing its outline. */
    fill?: boolean;
    /** The width of lines and outlines in pixels (default 1). */
    thickness?: number;
}

export interface ImageOptions {
    /** The width of a flat image (an array of colours, row after row); not needed for rows of pixels. */
    width?: number;
    /** Spread the error of colours the palette lacks onto the neighbouring pixels (Floyd–Steinberg). */
    dither?: boolean;
}

/** An image: rows of pixels, or a flat array with `width` in the options; null / undefined is transparent. */
export type CanvasImage = readonly (readonly (CanvasColor | null | undefined)[])[] | readonly (CanvasColor | null | undefined)[];

type Backend =
    | { kind: 'direct'; framebuffer: FramebufferHandle }
    | { kind: 'tty' }
    | { kind: 'text' };

export class Canvas extends EventEmitter {
    /** The width in pixels: twice the columns. */
    width = 0;
    /** The height in pixels: three times the rows. */
    height = 0;
    columns = 0;
    rows = 0;
    readonly #output: TtyWriteStream;
    readonly #backend: Backend;
    #background: number;
    #pixels = new Uint8Array(0);
    #textChar: number[] = [];
    #textFg = new Int8Array(0);
    #textBg = new Int8Array(0);
    #dirty = new Uint8Array(0);
    #shown: { text: string; fg: string; bg: string }[] = [];
    #palette = DEFAULT_PALETTE.slice();
    #distances = distanceTable(DEFAULT_PALETTE);
    readonly #counts = new Uint8Array(PALETTE_SIZE);
    #paletteChanged = false;
    #closed = false;
    readonly #onResize = (): void => this.#resized();
    readonly #onExit = (): void => this.close();

    constructor(options: CanvasOptions = {}) {
        super();
        validateObject(options, 'options');
        let output = options.output ?? process.stdout;
        this.#output = output;
        let framebuffer = options.direct !== false ? openFramebuffer(output) : undefined;
        if (framebuffer !== undefined) {
            this.#backend = { kind: 'direct', framebuffer };
        } else if (output.isTTY) {
            this.#backend = { kind: 'tty' };
            output.write(CSI.alternateScreen(true) + CSI.hideCursor);
        } else {
            this.#backend = { kind: 'text' };
        }
        this.#readPalette();
        this.#background = 0;
        this.#background = this.colorIndex(options.background ?? 0);
        this.#resize();
        if (output.isTTY) output.on(RESIZE, this.#onResize);
        process.on('exit', this.#onExit);
    }

    /** Whether the canvas draws on the display directly (a framebuffer) rather than through the TTY. */
    get direct(): boolean { return this.#backend.kind === 'direct'; }

    /** The colour of a cleared canvas. */
    get background(): number { return this.#background; }

    /** The palette index of a colour: an index as it is, an RGB colour the index whose palette colour is nearest. */
    colorIndex(color: CanvasColor): number {
        if (typeof color === 'number') {
            validateInteger(color, 'color', 0, PALETTE_SIZE - 1);
            return color;
        }
        return nearestIndex(this.#palette, Color.from(color).toNumber());
    }

    /** Set one pixel; pixels outside the canvas are skipped, as by every drawing method. */
    setPixel(x: number, y: number, color: CanvasColor): void {
        this.#set(Math.floor(x), Math.floor(y), this.colorIndex(color));
    }

    /** The palette index of a pixel, or undefined outside the canvas. */
    getPixel(x: number, y: number): number | undefined {
        x = Math.floor(x);
        y = Math.floor(y);
        if (x < 0 || y < 0 || x >= this.width || y >= this.height) return undefined;
        return this.#pixels[y * this.width + x];
    }

    /** Fill the whole canvas with one colour (default the background) and remove all text. */
    clear(color: CanvasColor = this.#background): void {
        let index = this.colorIndex(color);
        this.#pixels.fill(index);
        this.#textChar.fill(NO_TEXT);
        this.#dirty.fill(1);
    }

    /** A straight line from (x1, y1) to (x2, y2), both included. */
    line(x1: number, y1: number, x2: number, y2: number, color: CanvasColor, options: ShapeOptions = {}): void {
        let index = this.colorIndex(color);
        let thickness = shapeThickness(options);
        if (thickness <= 1 && [x1, y1, x2, y2].every(Number.isInteger)) {
            this.#bresenham(x1, y1, x2, y2, index);
            return;
        }
        // Every pixel whose centre lies within half the thickness of the segment (at least one connected pixel).
        let half = Math.max(thickness / 2, 0.71);
        let ax = x1 + 0.5, ay = y1 + 0.5, dx = x2 - x1, dy = y2 - y1, length2 = dx * dx + dy * dy;
        let minX = Math.floor(Math.min(x1, x2) - half), maxX = Math.ceil(Math.max(x1, x2) + half);
        let minY = Math.floor(Math.min(y1, y2) - half), maxY = Math.ceil(Math.max(y1, y2) + half);
        for (let y = Math.max(0, minY); y <= Math.min(this.height - 1, maxY); y++) {
            for (let x = Math.max(0, minX); x <= Math.min(this.width - 1, maxX); x++) {
                let px = x + 0.5, py = y + 0.5;
                let t = length2 === 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / length2));
                let ex = px - (ax + t * dx), ey = py - (ay + t * dy);
                if (ex * ex + ey * ey <= half * half) this.#set(x, y, index);
            }
        }
    }

    /** A rectangle of `width` × `height` pixels with its top left corner at (x, y). */
    rect(x: number, y: number, width: number, height: number, color: CanvasColor, options: ShapeOptions = {}): void {
        let index = this.colorIndex(color);
        let thickness = Math.max(1, Math.round(shapeThickness(options)));
        x = Math.floor(x);
        y = Math.floor(y);
        width = Math.floor(width);
        height = Math.floor(height);
        for (let row = Math.max(0, y); row < Math.min(this.height, y + height); row++) {
            let edgeRow = options.fill === true || row < y + thickness || row >= y + height - thickness;
            for (let column = Math.max(0, x); column < Math.min(this.width, x + width); column++) {
                if (edgeRow || column < x + thickness || column >= x + width - thickness) this.#set(column, row, index);
            }
        }
    }

    /** A circle around pixel (cx, cy) with radius `radius`. */
    circle(cx: number, cy: number, radius: number, color: CanvasColor, options: ShapeOptions = {}): void {
        let index = this.colorIndex(color);
        validateNumber(radius, 'radius', 0);
        let half = shapeThickness(options) / 2;
        let outer = options.fill === true ? radius + 0.5 : radius + Math.max(half, 0.5);
        let inner = options.fill === true ? -1 : radius - Math.max(half, 0.5);
        for (let y = Math.max(0, Math.floor(cy - outer)); y <= Math.min(this.height - 1, Math.ceil(cy + outer)); y++) {
            for (let x = Math.max(0, Math.floor(cx - outer)); x <= Math.min(this.width - 1, Math.ceil(cx + outer)); x++) {
                let distance = Math.hypot(x - cx, y - cy);
                if (distance < outer && distance >= inner) this.#set(x, y, index);
            }
        }
    }

    /** Fill the area of pixels of one colour around (x, y), as a paint bucket does. */
    floodFill(x: number, y: number, color: CanvasColor): void {
        let index = this.colorIndex(color);
        let target = this.getPixel(x, y);
        if (target === undefined || target === index) return;
        let stack = [Math.floor(y) * this.width + Math.floor(x)];
        while (stack.length > 0) {
            let at = stack.pop() as number;
            if (this.#pixels[at] !== target) continue;
            let px = at % this.width, py = (at - px) / this.width;
            this.#set(px, py, index);
            if (px > 0) stack.push(at - 1);
            if (px < this.width - 1) stack.push(at + 1);
            if (py > 0) stack.push(at - this.width);
            if (py < this.height - 1) stack.push(at + this.width);
        }
    }

    /**
     * Text in character cells (column, row) over the pixels, until clear() or until it is overwritten; without a
     * background colour each cell keeps the background of its pixels.
     */
    text(column: number, row: number, text: string, color: CanvasColor, background?: CanvasColor): void {
        validateInteger(column, 'column');
        validateInteger(row, 'row');
        validateString(text, 'text');
        let fg = this.colorIndex(color);
        let bg = background === undefined ? NO_TEXT : this.colorIndex(background);
        if (row < 0 || row >= this.rows) return;
        for (let i = 0; i < text.length; i++) {
            let x = column + i;
            if (x < 0 || x >= this.columns) continue;
            let cell = row * this.columns + x;
            this.#textChar[cell] = text.charCodeAt(i) & 0xff;
            this.#textFg[cell] = fg;
            this.#textBg[cell] = bg;
        }
        this.#dirty[row] = 1;
    }

    /** Remove the text from a range of cells of a row (default the whole row). */
    clearText(row: number, column = 0, length = this.columns): void {
        if (row < 0 || row >= this.rows) return;
        for (let x = Math.max(0, column); x < Math.min(this.columns, column + length); x++) {
            this.#textChar[row * this.columns + x] = NO_TEXT;
        }
        this.#dirty[row] = 1;
    }

    /** An image with its top left corner at pixel (x, y); transparent pixels keep what is there. */
    drawImage(x: number, y: number, image: CanvasImage, options: ImageOptions = {}): void {
        if (!Array.isArray(image)) throw new ERR_INVALID_ARG_TYPE('image', 'Array', image);
        let rows = toRows(image, options.width);
        x = Math.floor(x);
        y = Math.floor(y);
        if (options.dither === true) {
            this.#drawDithered(x, y, rows);
            return;
        }
        for (let j = 0; j < rows.length; j++) {
            let row = rows[j];
            for (let i = 0; i < row.length; i++) {
                let color = row[i];
                if (color !== null && color !== undefined) this.#set(x + i, y + j, this.colorIndex(color));
            }
        }
    }

    /** The colour a palette index shows. */
    getPaletteColor(index: number): Color {
        validateInteger(index, 'index', 0, PALETTE_SIZE - 1);
        return Color.from(this.#palette[index]);
    }

    /** Let a palette index show another colour (until resetPalette() or close()). */
    setPaletteColor(index: number, color: Exclude<ColorLike, number> | number): void {
        validateInteger(index, 'index', 0, PALETTE_SIZE - 1);
        this.#setPalette(index, Color.from(color).toNumber());
        this.#paletteDone();
    }

    /** Give every palette index its default colour again. */
    resetPalette(): void {
        this.#palette = DEFAULT_PALETTE.slice();
        this.#distances = distanceTable(this.#palette);
        let backend = this.#backend;
        if (backend.kind === 'direct') backend.framebuffer.resetPalette();
        else if (backend.kind === 'tty') this.#output.write(CSI.resetPalette());
        this.#paletteChanged = false;
        this.#dirty.fill(1);
    }

    /**
     * Choose the palette for these colours (an image's pixels, say): the palette indices `indices` (default all 16)
     * get the colours that represent them best (median cut), so they show (nearly) exactly. Call it before drawing:
     * pixels keep their index, which then shows the new colour.
     */
    adaptPalette(colors: Iterable<CanvasColor | null | undefined>, indices: readonly number[] = ALL_INDICES): void {
        let rgb: number[] = [];
        for (let color of colors) {
            if (color === null || color === undefined) continue;
            rgb.push(typeof color === 'number' ? this.#palette[this.colorIndex(color)] : Color.from(color).toNumber());
        }
        indices.forEach((index) => validateInteger(index, 'index', 0, PALETTE_SIZE - 1));
        medianCut(rgb, indices.length).forEach((color, i) => this.#setPalette(indices[i], color));
        this.#paletteDone();
    }

    /** Show what was drawn since the last render(): only rows that changed, one run of cells per row. */
    render(): void {
        if (this.#closed) return;
        let backend = this.#backend;
        if (backend.kind === 'direct' && !backend.framebuffer.isOpen()) return;
        if (backend.kind === 'text') {
            this.#output.write(this.#textFrame());
            this.#dirty.fill(0);
            return;
        }
        let out = '';
        for (let row = 0; row < this.rows; row++) {
            if (this.#dirty[row] === 0) continue;
            this.#dirty[row] = 0;
            let next = this.#encodeRow(row);
            let shown = this.#shown[row];
            let from = 0, to = this.columns;
            if (shown !== undefined) {
                while (from < to && same(shown, next, from)) from++;
                while (to > from && same(shown, next, to - 1)) to--;
                if (from === to) continue;
            }
            this.#shown[row] = next;
            let text = next.text.slice(from, to), fg = next.fg.slice(from, to), bg = next.bg.slice(from, to);
            if (backend.kind === 'direct') backend.framebuffer.blit(from, row, text, fg, bg);
            else out += CSI.cursorTo(from, row) + CSI.blit(text, fg, bg);
        }
        if (out !== '') this.#output.write(out + CSI.hideCursor);
    }

    /**
     * Give the display back: the TTY shows what it showed before (and what was written to it meanwhile), with its
     * palette. The program's end does this too.
     */
    close(): void {
        if (this.#closed) return;
        this.#closed = true;
        process.off('exit', this.#onExit);
        if (this.#output.isTTY) this.#output.off(RESIZE, this.#onResize);
        let backend = this.#backend;
        if (backend.kind === 'direct') {
            backend.framebuffer.close();
        } else if (backend.kind === 'tty') {
            this.#output.write((this.#paletteChanged ? CSI.resetPalette() : '') + CSI.alternateScreen(false));
        }
    }

    #set(x: number, y: number, index: number): void {
        if (x < 0 || y < 0 || x >= this.width || y >= this.height) return;
        let at = y * this.width + x;
        if (this.#pixels[at] === index) return;
        this.#pixels[at] = index;
        this.#dirty[(y / CELL_HEIGHT) | 0] = 1;
    }

    #bresenham(x1: number, y1: number, x2: number, y2: number, index: number): void {
        let dx = Math.abs(x2 - x1), dy = -Math.abs(y2 - y1);
        let sx = x1 < x2 ? 1 : -1, sy = y1 < y2 ? 1 : -1;
        let error = dx + dy;
        for (;;) {
            this.#set(x1, y1, index);
            if (x1 === x2 && y1 === y2) return;
            let e2 = 2 * error;
            if (e2 >= dy) { error += dy; x1 += sx; }
            if (e2 <= dx) { error += dx; y1 += sy; }
        }
    }

    #drawDithered(x: number, y: number, rows: readonly (readonly (CanvasColor | null | undefined)[])[]): void {
        let height = rows.length;
        let width = rows.reduce((max, row) => Math.max(max, row.length), 0);
        let r = new Float64Array(width * height), g = new Float64Array(width * height), b = new Float64Array(width * height);
        let opaque = new Uint8Array(width * height);
        rows.forEach((row, j) => row.forEach((color, i) => {
            if (color === null || color === undefined) return;
            let rgb = typeof color === 'number' ? this.#palette[this.colorIndex(color)] : Color.from(color).toNumber();
            let at = j * width + i;
            r[at] = rgb >> 16;
            g[at] = (rgb >> 8) & 0xff;
            b[at] = rgb & 0xff;
            opaque[at] = 1;
        }));
        let spread = (at: number, er: number, eg: number, eb: number, weight: number): void => {
            if (opaque[at] === 0) return;
            r[at] += er * weight;
            g[at] += eg * weight;
            b[at] += eb * weight;
        };
        for (let j = 0; j < height; j++) {
            for (let i = 0; i < width; i++) {
                let at = j * width + i;
                if (opaque[at] === 0) continue;
                let wanted = clampChannel(r[at]) << 16 | clampChannel(g[at]) << 8 | clampChannel(b[at]);
                let index = nearestIndex(this.#palette, wanted);
                this.#set(x + i, y + j, index);
                let got = this.#palette[index];
                let er = r[at] - (got >> 16), eg = g[at] - ((got >> 8) & 0xff), eb = b[at] - (got & 0xff);
                if (i + 1 < width) spread(at + 1, er, eg, eb, 7 / 16);
                if (j + 1 < height) {
                    if (i > 0) spread(at + width - 1, er, eg, eb, 3 / 16);
                    spread(at + width, er, eg, eb, 5 / 16);
                    if (i + 1 < width) spread(at + width + 1, er, eg, eb, 1 / 16);
                }
            }
        }
    }

    #encodeRow(row: number): { text: string; fg: string; bg: string } {
        let text = '', fg = '', bg = '';
        let stride = this.width;
        for (let column = 0; column < this.columns; column++) {
            let code = encodeCell(this.#pixels, row * CELL_HEIGHT * stride + column * CELL_WIDTH, stride, this.#background,
                this.#distances, this.#counts);
            let cell = row * this.columns + column;
            let char = this.#textChar[cell];
            if (char === NO_TEXT) {
                text += String.fromCharCode(code & 0xff);
                fg += digit((code >> 8) & 0xf);
                bg += digit((code >> 12) & 0xf);
            } else {
                text += String.fromCharCode(char);
                fg += digit(this.#textFg[cell]);
                bg += digit(this.#textBg[cell] === NO_TEXT ? (code >> 12) & 0xf : this.#textBg[cell]);
            }
        }
        return { text, fg, bg };
    }

    /** The whole canvas as lines of sextants and truecolor SGR, for a pipe or a file. */
    #textFrame(): string {
        let out = '';
        for (let row = 0; row < this.rows; row++) {
            let { text, fg, bg } = this.#encodeRow(row);
            let lastFg = '', lastBg = '';
            for (let i = 0; i < text.length; i++) {
                let f = fg.charAt(i), b = bg.charAt(i);
                if (f !== lastFg || b !== lastBg) {
                    out += `\x1b[38;2;${channels(this.#palette[15 - parseInt(f, 16)])};48;2;${channels(this.#palette[15 - parseInt(b, 16)])}m`;
                    lastFg = f;
                    lastBg = b;
                }
                let code = text.charCodeAt(i);
                out += code >= BLOCK_BASE && code < BLOCK_BASE + 32 ? sextant(code) : text.charAt(i);
            }
            out += '\x1b[0m\n';
        }
        return out;
    }

    #readPalette(): void {
        let backend = this.#backend;
        for (let i = 0; i < PALETTE_SIZE; i++) {
            let rgb = backend.kind === 'direct'
                ? backend.framebuffer.getPaletteColor(i)
                : this.#output.getPaletteColor?.(i)?.toNumber();
            this.#palette[i] = rgb ?? DEFAULT_PALETTE[i];
        }
        this.#distances = distanceTable(this.#palette);
    }

    #setPalette(index: number, rgb: number): void {
        this.#palette[index] = rgb;
        let backend = this.#backend;
        if (backend.kind === 'direct') backend.framebuffer.setPaletteColor(index, rgb);
        else if (backend.kind === 'tty') this.#output.write(CSI.setPaletteColor(index, Color.from(rgb)));
        this.#paletteChanged = true;
    }

    #paletteDone(): void {
        this.#distances = distanceTable(this.#palette);
        // The choice of each cell's two colours depends on the palette.
        this.#dirty.fill(1);
    }

    #resize(): void {
        let backend = this.#backend;
        let size = backend.kind === 'direct'
            ? backend.framebuffer.getSize()
            : { columns: this.#output.columns, rows: this.#output.rows };
        this.columns = size.columns;
        this.rows = size.rows;
        this.width = size.columns * CELL_WIDTH;
        this.height = size.rows * CELL_HEIGHT;
        this.#pixels = new Uint8Array(this.width * this.height).fill(this.#background);
        this.#textChar = new Array<number>(this.columns * this.rows).fill(NO_TEXT);
        this.#textFg = new Int8Array(this.columns * this.rows);
        this.#textBg = new Int8Array(this.columns * this.rows);
        this.#dirty = new Uint8Array(this.rows).fill(1);
        this.#shown = [];
    }

    #resized(): void {
        if (this.#closed) return;
        this.#resize();
        if (this.#backend.kind === 'tty') this.#output.write(CSI.clearScreen);
        this.emit(RESIZE);
    }
}

const ALL_INDICES: readonly number[] = Object.freeze(Array.from({ length: PALETTE_SIZE }, (_, i) => i));

function shapeThickness(options: ShapeOptions): number {
    validateObject(options, 'options');
    let thickness = options.thickness ?? 1;
    validateNumber(thickness, 'options.thickness', 0);
    return thickness;
}

function same(a: { text: string; fg: string; bg: string }, b: { text: string; fg: string; bg: string }, i: number): boolean {
    return a.text.charCodeAt(i) === b.text.charCodeAt(i) && a.fg.charCodeAt(i) === b.fg.charCodeAt(i)
        && a.bg.charCodeAt(i) === b.bg.charCodeAt(i);
}

function toRows(image: CanvasImage, width: number | undefined): readonly (readonly (CanvasColor | null | undefined)[])[] {
    if (image.length === 0 || Array.isArray(image[0])) {
        return image as readonly (readonly (CanvasColor | null | undefined)[])[];
    }
    if (width === undefined) throw new ERR_INVALID_ARG_VALUE('options.width', width, 'is needed for a flat image');
    validateInteger(width, 'options.width', 1);
    let flat = image as readonly (CanvasColor | null | undefined)[];
    let rows: (CanvasColor | null | undefined)[][] = [];
    for (let i = 0; i < flat.length; i += width) rows.push(flat.slice(i, i + width));
    return rows;
}

function clampChannel(value: number): number {
    return value < 0 ? 0 : value > 255 ? 255 : Math.round(value);
}

function channels(rgb: number): string {
    return `${rgb >> 16};${(rgb >> 8) & 0xff};${rgb & 0xff}`;
}

/** At most `count` colours representing `colors` (median cut: split the box with the widest channel at its median). */
function medianCut(colors: readonly number[], count: number): number[] {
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

/** The display of `output` for direct drawing, or undefined (no display, or a program holds it). */
function openFramebuffer(output: TtyWriteStream): FramebufferHandle | undefined {
    if (output.isTTY !== true || output.hasFramebuffer?.() !== true || output.openFramebuffer === undefined) {
        return undefined;
    }
    return output.openFramebuffer();
}
