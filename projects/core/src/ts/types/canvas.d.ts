// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `canvas` — pixel graphics on a TTY (ROM module /rom/lib/canvas, #90): the display as `columns × 2` by `rows × 3`
// square pixels, drawn with CC's 2×3 block characters, on the display directly (a framebuffer, #91) or through ANSI.

declare module "canvas" {
    import { EventEmitter } from "events";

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

    /** An image: rows of pixels (a PixelImage too), or a flat array with `width` in the options; null / undefined is transparent. */
    export type CanvasImage = readonly (readonly (CanvasColor | null | undefined)[])[] | readonly (CanvasColor | null | undefined)[];

    /**
     * A framebuffer of square pixels over a TTY. Creating it takes the display: the device's own (a framebuffer, when it
     * has one) or, through ANSI, the alternate screen of a TTY; close() or the program's end gives it back. Drawing
     * changes the pixels, render() shows what changed. Pixels hold palette indices; a character cell shows two colours,
     * the two most common of its pixels (the background colour wins a tie), every other pixel the nearer of them. A pipe
     * or a file gets a whole frame of Unicode sextants with truecolor SGR per render().
     *
     * Events: `'resize'` when the TTY changed size (a monitor): the canvas is cleared to the new size; draw again.
     */
    export class Canvas extends EventEmitter {
        /** A canvas over `options.output` (default process.stdout), taking its display. */
        constructor(options?: CanvasOptions);
        /** The width in pixels: twice the columns. */
        readonly width: number;
        /** The height in pixels: three times the rows. */
        readonly height: number;
        readonly columns: number;
        readonly rows: number;
        /** Whether the canvas draws on the display directly (a framebuffer) rather than through the TTY. */
        readonly direct: boolean;
        /** The colour of a cleared canvas, a palette index. */
        readonly background: number;
        /** The palette index of a colour: an index as it is, an RGB colour the index whose palette colour is nearest. */
        colorIndex(color: CanvasColor): number;
        /** Set one pixel; pixels outside the canvas are skipped, as by every drawing method. */
        setPixel(x: number, y: number, color: CanvasColor): void;
        /** The palette index of a pixel, or undefined outside the canvas. */
        getPixel(x: number, y: number): number | undefined;
        /** Fill the whole canvas with one colour (default the background) and remove all text. */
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
         * Text in character cells (column, row) over the pixels, until clear() or clearText(); without a background colour
         * each cell keeps the background of its pixels.
         */
        text(column: number, row: number, text: string, color: CanvasColor, background?: CanvasColor): void;
        /** Remove the text from a range of cells of a row (default the whole row). */
        clearText(row: number, column?: number, length?: number): void;
        /** An image with its top left corner at pixel (x, y); transparent pixels keep what is there. */
        drawImage(x: number, y: number, image: CanvasImage, options?: ImageOptions): void;
        /** The colour a palette index shows. */
        getPaletteColor(index: number): Color;
        /** Let a palette index show another colour (until resetPalette() or close()). */
        setPaletteColor(index: number, color: ColorLike): void;
        /** Give every palette index its default colour again. */
        resetPalette(): void;
        /**
         * Choose the palette for these colours (an image's pixels, say): the palette indices `indices` (default all 16)
         * get the colours that represent them best (median cut). Call it before drawing: pixels keep their index, which
         * then shows the new colour.
         */
        adaptPalette(colors: Iterable<CanvasColor | null | undefined>, indices?: readonly number[]): void;
        /** Show what was drawn since the last render(): only rows that changed, one run of cells per row. */
        render(): void;
        /** Give the display back, with its palette; the program's end does this too. */
        close(): void;
    }
}

declare function require(id: "canvas"): typeof import("canvas");
