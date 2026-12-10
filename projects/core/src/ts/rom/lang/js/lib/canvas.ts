// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/canvas.ts — `canvas`: pixel graphics on a display (#90) through its framebuffer (#91). The display shows
// 6 × 9 pixels per character cell (the font's), so a computer screen of 51 × 19 cells is 306 × 171 pixels.
//
//   import { Canvas } from 'canvas';
//   const canvas = new Canvas();                         // process.stdout's display, until close() or the end
//   canvas.circle(150, 85, 40, ColorIndex.YELLOW, { fill: true });
//   canvas.line(0, 0, canvas.width - 1, canvas.height - 1, '#ff8000', { thickness: 2 });
//   canvas.text(4, 4, 'Score: 3', ColorIndex.WHITE);
//   canvas.render();                                     // only the rectangle that changed
//
// Pixels hold palette indices (ColorIndex); RGB colours ('#rrggbb', [r, g, b], a Color) take the index whose palette
// colour is nearest. The canvas draws into its own buffer; render() copies the changed rectangle onto the display.
// Only displays have a framebuffer (screen consoles, pocket computers, monitors): on a pipe, a file or a virtual TTY
// creating a canvas fails with ENODEV.
//
//   canvas.on('mouse', (e) => { if (e.action === 'press') canvas.setPixel(e.x, e.y, ColorIndex.RED); });
//
// A 'mouse' listener turns mouse reports in pixels on (raw mode, CSI.mouse(true, { pixels: true })) until the last one
// is removed or the canvas closed; a 'mousemove' listener also motion without a button (mode 1003).

import { Color, type ColorLike } from '/rom/lang/js/lib/color';
import { CSI } from '/rom/lang/js/lib/internal/csi';
import { EventEmitter } from '/rom/lang/js/lib/internal/emitter';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE } from '/rom/lang/js/lib/internal/errors';
import { validateInteger, validateNumber, validateObject, validateString } from '/rom/lang/js/lib/internal/validators';
import { medianCut, nearestIndex } from '/rom/lang/js/lib/internal/canvas/color';

/** The width of a character in pixels, of text() and of a character cell. */
export const CHAR_WIDTH = 6;
/** The height of a character in pixels. */
export const CHAR_HEIGHT = 9;

const PALETTE_SIZE = 16;
const RESIZE = 'resize';
const MOUSE = 'mouse';
const MOUSE_MOVE = 'mousemove';
const MOVE = 'move';

/** A colour to draw with: a palette index (ColorIndex, 0–15), or an RGB colour that becomes the nearest index. */
export type CanvasColor = number | Exclude<ColorLike, number>;

export interface CanvasOptions {
    /** The display to draw on: a TTY stream (default process.stdout). */
    output?: TtyWriteStream;
    /** Where the display's mouse reports arrive, for 'mouse' listeners: its TTY's input (default process.stdin). */
    input?: TtyReadStream;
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

/** The font's glyphs (CHAR_HEIGHT bytes per character, bit 1 << x for column x), read once from the display. */
let font: Uint8Array | undefined;

export class Canvas extends EventEmitter {
    /** The width in pixels: CHAR_WIDTH per column. */
    width = 0;
    /** The height in pixels: CHAR_HEIGHT per row. */
    height = 0;
    /** The width of the display in character cells. */
    columns = 0;
    /** The height of the display in character cells. */
    rows = 0;
    readonly #output: TtyWriteStream;
    readonly #framebuffer: FramebufferHandle;
    #background: number;
    #pixels = new Uint8Array(0);
    // The rectangle changed since the last render(), empty when minX > maxX.
    #minX = 0;
    #minY = 0;
    #maxX = -1;
    #maxY = -1;
    readonly #palette: number[] = [];
    #closed = false;
    readonly #onResize = (): void => this.#resized();
    readonly #onExit = (): void => this.close();
    readonly #input: TtyReadStream;
    // Whether the mouse is on for 'mouse' / 'mousemove' listeners (and with moves), and whether the input was in raw
    // mode before.
    #mouse = false;
    #mouseMove = false;
    #wasRaw = false;
    readonly #onMouse = (event: TtyMouseInput): void => this.#mouseInput(event);

    /** A canvas on the display of `options.output` (default process.stdout), which it takes until close(). */
    constructor(options: CanvasOptions = {}) {
        super();
        validateObject(options, 'options');
        let output = options.output ?? process.stdout;
        this.#output = output;
        this.#input = options.input ?? process.stdin;
        this.#framebuffer = openFramebuffer(output);
        for (let i = 0; i < PALETTE_SIZE; i++) this.#palette.push(this.#framebuffer.getPaletteColor(i));
        this.#background = 0;
        this.#background = this.colorIndex(options.background ?? 0);
        this.#resize();
        output.on(RESIZE, this.#onResize);
        process.on('exit', this.#onExit);
        // 'newListener' comes before the listener is added, 'removeListener' after it was removed.
        this.on('newListener', (event: string | symbol) => {
            if (event === MOUSE || event === MOUSE_MOVE) this.#updateMouse(event);
        });
        this.on('removeListener', (event: string | symbol) => {
            if (event === MOUSE || event === MOUSE_MOVE) this.#updateMouse();
        });
    }

    /** The colour of a cleared canvas, a palette index. */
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

    /** A copy of a rectangle of pixels (default the whole canvas), row by row; pixels outside read as 0. */
    getPixels(x = 0, y = 0, width = this.width - x, height = this.height - y): Uint8Array {
        validateInteger(width, 'width', 0);
        validateInteger(height, 'height', 0);
        let result = new Uint8Array(width * height);
        let x0 = Math.max(0, x), x1 = Math.min(this.width, x + width);
        for (let row = Math.max(0, y); row < Math.min(this.height, y + height); row++) {
            if (x0 < x1) result.set(this.#pixels.subarray(row * this.width + x0, row * this.width + x1), (row - y) * width + x0 - x);
        }
        return result;
    }

    /**
     * Copy palette indices onto the canvas, row by row with `width` pixels per row, its top left corner at (x, y)
     * (getPixels() gives them back): the fast way to draw a whole picture.
     */
    putPixels(x: number, y: number, width: number, pixels: ArrayLike<number>): void {
        validateInteger(x, 'x');
        validateInteger(y, 'y');
        validateInteger(width, 'width', 1);
        let height = Math.ceil(pixels.length / width);
        let x0 = Math.max(0, x), x1 = Math.min(this.width, x + width);
        let y0 = Math.max(0, y), y1 = Math.min(this.height, y + height);
        if (x0 >= x1 || y0 >= y1) return;
        for (let row = y0; row < y1; row++) {
            for (let column = x0; column < x1; column++) {
                let at = (row - y) * width + column - x;
                if (at >= pixels.length) break;
                let index = pixels[at];
                if (!(index >= 0 && index < PALETTE_SIZE && index === Math.floor(index))) {
                    throw new ERR_INVALID_ARG_VALUE(`pixels[${at}]`, index, 'must be a palette index (0-15)');
                }
                this.#pixels[row * this.width + column] = index;
            }
        }
        this.#dirty(x0, y0, x1 - 1, y1 - 1);
    }

    /** Fill the whole canvas with one colour (default the background). */
    clear(color: CanvasColor = this.#background): void {
        this.#pixels.fill(this.colorIndex(color));
        this.#dirtyAll();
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
        let x0 = Math.max(0, x), x1 = Math.min(this.width, x + width);
        let y0 = Math.max(0, y), y1 = Math.min(this.height, y + height);
        if (x0 >= x1 || y0 >= y1) return;
        for (let row = y0; row < y1; row++) {
            if (options.fill === true || row < y + thickness || row >= y + height - thickness) {
                this.#pixels.fill(index, row * this.width + x0, row * this.width + x1);
            } else {
                for (let column = x0; column < x1; column++) {
                    if (column < x + thickness || column >= x + width - thickness) this.#pixels[row * this.width + column] = index;
                }
            }
        }
        this.#dirty(x0, y0, x1 - 1, y1 - 1);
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
     * Text in the display's font with its top left corner at pixel (x, y), CHAR_WIDTH × CHAR_HEIGHT pixels per
     * character (characters 0–255, as on the TTY). Without a background colour only the strokes are drawn.
     *
     * @returns The x after the last character.
     */
    text(x: number, y: number, text: string, color: CanvasColor, background?: CanvasColor): number {
        validateString(text, 'text');
        x = Math.floor(x);
        y = Math.floor(y);
        let fg = this.colorIndex(color);
        let bg = background === undefined ? -1 : this.colorIndex(background);
        font ??= this.#framebuffer.getFont();
        for (let i = 0; i < text.length; i++) {
            let code = text.charCodeAt(i);
            let glyph = (code > 0xff ? 0x3f : code) * CHAR_HEIGHT;
            let left = x + i * CHAR_WIDTH;
            for (let row = 0; row < CHAR_HEIGHT; row++) {
                let bits = font[glyph + row];
                for (let column = 0; column < CHAR_WIDTH; column++) {
                    if ((bits & (1 << column)) !== 0) this.#set(left + column, y + row, fg);
                    else if (bg >= 0) this.#set(left + column, y + row, bg);
                }
            }
        }
        return x + text.length * CHAR_WIDTH;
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

    /** Let a palette index show another colour on this display (until resetPalette() or close()). */
    setPaletteColor(index: number, color: Exclude<ColorLike, number> | number): void {
        validateInteger(index, 'index', 0, PALETTE_SIZE - 1);
        this.#setPalette(index, Color.from(color).toNumber());
    }

    /** Give every palette index its default colour again. */
    resetPalette(): void {
        if (this.#closed) return;
        this.#framebuffer.resetPalette();
        for (let i = 0; i < PALETTE_SIZE; i++) this.#palette[i] = this.#framebuffer.getPaletteColor(i);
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
    }

    /** Show what was drawn since the last render(): the rectangle around every changed pixel. */
    render(): void {
        if (this.#closed || this.#minX > this.#maxX || !this.#framebuffer.isOpen()) return;
        let x = this.#minX, y = this.#minY;
        let width = this.#maxX - x + 1, height = this.#maxY - y + 1;
        this.#minX = this.#minY = 0;
        this.#maxX = this.#maxY = -1;
        this.#framebuffer.setPixels(x, y, width, height, this.#pixels.subarray(y * this.width + x), this.width);
    }

    /**
     * Give the display back: the TTY shows what it showed before (and what was written to it meanwhile), with its
     * palette. The program's end does this too.
     */
    close(): void {
        if (this.#closed) return;
        this.#closed = true;
        process.off('exit', this.#onExit);
        this.#output.off(RESIZE, this.#onResize);
        this.#stopMouse();
        this.#framebuffer.close();
    }

    /** Switch the mouse reports on, over to moves and back, or off, as the listeners need (`adding`: one comes). */
    #updateMouse(adding?: string): void {
        if (this.#closed) return;
        let move = adding === MOUSE_MOVE || this.listenerCount(MOUSE_MOVE) > 0;
        let on = move || adding === MOUSE || this.listenerCount(MOUSE) > 0;
        if (!on) {
            this.#stopMouse();
            return;
        }
        if (this.#mouse && move === this.#mouseMove) return;
        let input = this.#input;
        if (!this.#mouse) {
            if (input.isTTY !== true) {
                let error = new Error('ENOTTY: canvas mouse events need a TTY as input; this input is not one') as Error
                    & { code: string };
                error.code = 'ENOTTY';
                throw error;
            }
            this.#mouse = true;
            this.#wasRaw = input.isRaw;
            input.setRawMode(true);
            input.on(MOUSE, this.#onMouse);
        }
        this.#mouseMove = move;
        this.#output.write(CSI.mouse(true, { pixels: true, move }));
    }

    #stopMouse(): void {
        if (!this.#mouse) return;
        this.#mouse = false;
        this.#mouseMove = false;
        this.#input.off(MOUSE, this.#onMouse);
        this.#output.write(CSI.mouse(false));
        if (!this.#wasRaw) this.#input.setRawMode(false);
    }

    #mouseInput(event: TtyMouseInput): void {
        if (this.#closed) return;
        // A report sent before pixels were switched on is in cells: its cell's top left pixel.
        let pixelEvent = event.pixels ? event : { ...event, x: event.x * CHAR_WIDTH, y: event.y * CHAR_HEIGHT, pixels: true };
        this.emit(event.action === MOVE ? MOUSE_MOVE : MOUSE, pixelEvent);
    }

    #set(x: number, y: number, index: number): void {
        if (x < 0 || y < 0 || x >= this.width || y >= this.height) return;
        let at = y * this.width + x;
        if (this.#pixels[at] === index) return;
        this.#pixels[at] = index;
        if (this.#minX > this.#maxX) {
            this.#minX = this.#maxX = x;
            this.#minY = this.#maxY = y;
            return;
        }
        if (x < this.#minX) this.#minX = x;
        if (x > this.#maxX) this.#maxX = x;
        if (y < this.#minY) this.#minY = y;
        if (y > this.#maxY) this.#maxY = y;
    }

    #dirty(x0: number, y0: number, x1: number, y1: number): void {
        if (this.#minX > this.#maxX) {
            this.#minX = x0; this.#minY = y0; this.#maxX = x1; this.#maxY = y1;
            return;
        }
        this.#minX = Math.min(this.#minX, x0);
        this.#minY = Math.min(this.#minY, y0);
        this.#maxX = Math.max(this.#maxX, x1);
        this.#maxY = Math.max(this.#maxY, y1);
    }

    #dirtyAll(): void {
        if (this.width > 0 && this.height > 0) this.#dirty(0, 0, this.width - 1, this.height - 1);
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

    #setPalette(index: number, rgb: number): void {
        this.#palette[index] = rgb;
        if (!this.#closed) this.#framebuffer.setPaletteColor(index, rgb);
    }

    #resize(): void {
        let size = this.#framebuffer.getSize();
        this.columns = size.columns;
        this.rows = size.rows;
        this.width = size.width;
        this.height = size.height;
        this.#pixels = new Uint8Array(this.width * this.height).fill(this.#background);
        this.#minX = this.#minY = 0;
        this.#maxX = this.#maxY = -1;
        // The display starts black (index 0): another background has to be shown.
        if (this.#background !== 0) this.#dirtyAll();
    }

    #resized(): void {
        if (this.#closed) return;
        let size = this.#framebuffer.getSize();
        if (size.width === this.width && size.height === this.height) return;
        this.#resize();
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

/** The display of `output`; a pipe, a file or a virtual TTY has none (ENODEV). */
function openFramebuffer(output: TtyWriteStream): FramebufferHandle {
    if (output.isTTY !== true || output.openFramebuffer === undefined || output.hasFramebuffer?.() !== true) {
        let error = new Error('ENODEV: canvas needs a display (a screen console, a pocket computer or a monitor); '
            + 'this output has no framebuffer') as Error & { code: string };
        error.code = 'ENODEV';
        throw error;
    }
    return output.openFramebuffer();
}
