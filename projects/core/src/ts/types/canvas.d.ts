// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `canvas` — pixel graphics on a display (ROM module /rom/lang/js/lib/canvas, #90) through its framebuffer (#91): 6 × 9
// pixels per character cell, 16 palette colours.

declare module "canvas" {
    import { EventEmitter } from "events";

    /** The width of a character in pixels, of text() and of a character cell. */
    export const CHAR_WIDTH: 6;
    /** The height of a character in pixels. */
    export const CHAR_HEIGHT: 9;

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

    /** An image: rows of pixels (a PixelImage too), or a flat array with `width` in the options; null / undefined is transparent. */
    export type CanvasImage = readonly (readonly (CanvasColor | null | undefined)[])[] | readonly (CanvasColor | null | undefined)[];

    /**
     * Pixel graphics on a display: a screen console, a pocket computer or a monitor, CHAR_WIDTH × CHAR_HEIGHT pixels
     * per character cell (a computer screen: 306 × 171). Creating a canvas takes the display's framebuffer (see
     * `Framebuffer`): the display shows the canvas instead of the TTY until close() or the program's end. Drawing
     * changes the canvas's own pixels, render() shows the rectangle that changed. Pixels hold palette indices. A pipe,
     * a file or a virtual TTY has no display: the constructor throws an `ENODEV` error (as it passes on `EPERM` for a
     * background job and `EBUSY` while another program holds the display).
     *
     * Events:
     * - `'resize'` when the display changed size (a monitor): the canvas is cleared to the new size; draw again.
     * - `'mouse'`: clicks, drags, releases and the wheel on the display, with `x` / `y` in canvas pixels (`pixels` is
     *   true; the stdin 'mouse' event otherwise). The first listener puts the input in raw mode and asks the terminal
     *   for mouse reports in pixels (`CSI.mouse(true, { pixels: true })`); removing the last one or close() switches
     *   them off again. On a monitor (`monitor right prog`) a touch is a press and a release. The input must be a
     *   TTY (`ENOTTY` otherwise).
     * - `'mousemove'`: the mouse moved without a button held (`action: 'move'`, `button` undefined, `x` / `y` in canvas
     *   pixels), at most once a tick and only to another pixel. The first listener asks the terminal for every motion
     *   as well (`CSI.mouse(true, { pixels: true, move: true })`, mode 1003), the last one's removal, close() or the
     *   program's end stop it; 'mouse' listeners never get moves. Only a computer's screen and a pocket computer (in
     *   the hand or on a lectern) have a pointer that moves: a monitor sends no moves.
     */
    export class Canvas extends EventEmitter {
        /** A canvas on the display of `options.output` (default process.stdout), which it takes until close(). */
        constructor(options?: CanvasOptions);
        /** The width in pixels: CHAR_WIDTH per column. */
        readonly width: number;
        /** The height in pixels: CHAR_HEIGHT per row. */
        readonly height: number;
        /** The width of the display in character cells. */
        readonly columns: number;
        /** The height of the display in character cells. */
        readonly rows: number;
        /** The colour of a cleared canvas, a palette index. */
        readonly background: number;
        /** The palette index of a colour: an index as it is, an RGB colour the index whose palette colour is nearest. */
        colorIndex(color: CanvasColor): number;
        /** Set one pixel; pixels outside the canvas are skipped, as by every drawing method. */
        setPixel(x: number, y: number, color: CanvasColor): void;
        /** The palette index of a pixel, or undefined outside the canvas. */
        getPixel(x: number, y: number): number | undefined;
        /** A copy of a rectangle of pixels (default the whole canvas), row by row; pixels outside read as 0. */
        getPixels(x?: number, y?: number, width?: number, height?: number): Uint8Array;
        /**
         * Copy palette indices onto the canvas, row by row with `width` pixels per row, its top left corner at (x, y)
         * (getPixels() gives them back): the fast way to draw a whole picture.
         */
        putPixels(x: number, y: number, width: number, pixels: ArrayLike<number>): void;
        /** Fill the whole canvas with one colour (default the background). */
        clear(color?: CanvasColor): void;
        /** A straight line from (x1, y1) to (x2, y2), both included. */
        line(x1: number, y1: number, x2: number, y2: number, color: CanvasColor, options?: ShapeOptions): void;
        /** A rectangle of `width` × `height` pixels with its top left corner at (x, y). */
        rect(x: number, y: number, width: number, height: number, color: CanvasColor, options?: ShapeOptions): void;
        /** A circle around pixel (cx, cy) with radius `radius`. */
        circle(cx: number, cy: number, radius: number, color: CanvasColor, options?: ShapeOptions): void;
        /** Fill the area of pixels of one colour around (x, y), as a paint bucket does. */
        floodFill(x: number, y: number, color: CanvasColor): void;
        /**
         * Text in the display's font with its top left corner at pixel (x, y), CHAR_WIDTH × CHAR_HEIGHT pixels per
         * character (characters 0–255, as on the TTY). Without a background colour only the strokes are drawn.
         * Returns the x after the last character.
         */
        text(x: number, y: number, text: string, color: CanvasColor, background?: CanvasColor): number;
        /** An image with its top left corner at pixel (x, y); transparent pixels keep what is there. */
        drawImage(x: number, y: number, image: CanvasImage, options?: ImageOptions): void;
        /** The colour a palette index shows. */
        getPaletteColor(index: number): Color;
        /** Let a palette index show another colour on this display (until resetPalette() or close()). */
        setPaletteColor(index: number, color: ColorLike): void;
        /** Give every palette index its default colour again. */
        resetPalette(): void;
        /**
         * Choose the palette for these colours (an image's pixels, say): the palette indices `indices` (default all 16)
         * get the colours that represent them best (median cut). Call it before drawing: pixels keep their index, which
         * then shows the new colour.
         */
        adaptPalette(colors: Iterable<CanvasColor | null | undefined>, indices?: readonly number[]): void;
        /** Show what was drawn since the last render(): the rectangle around every changed pixel. */
        render(): void;
        /** Give the display back to the TTY, with its palette; the program's end does this too. */
        close(): void;
        on(event: "mouse", listener: (event: TtyMouseInput) => void): this;
        on(event: "mousemove", listener: (event: TtyMouseInput) => void): this;
        on(event: "resize", listener: () => void): this;
        on(event: string | symbol, listener: (...args: any[]) => void): this;
        once(event: "mouse", listener: (event: TtyMouseInput) => void): this;
        once(event: "mousemove", listener: (event: TtyMouseInput) => void): this;
        once(event: "resize", listener: () => void): this;
        once(event: string | symbol, listener: (...args: any[]) => void): this;
    }
}

declare function require(id: "canvas"): typeof import("canvas");
