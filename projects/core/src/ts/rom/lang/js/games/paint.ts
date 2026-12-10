// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/games/paint.ts — draw pictures in colour on the terminal and keep them as .nfp files (one blit digit per pixel,
// the format of the `image` module).
//
//   paint [file.nfp]     opens the file (a new one if it does not exist yet)
//
// Mouse: left button draws with the chosen colour, right button erases, a click on the palette chooses a colour; line and
// box tools take the press and the release as corners. Keyboard: arrows move the cursor, space (or Enter) uses the
// tool there, v puts the pen down for the pencil, p l b r g e choose pencil / line / box / filled box / fill / eraser,
// 0-9 and [ ] choose a colour, u undo, Ctrl+Y redo, s save, o open, q quit, ? help.

import fs from 'fs';
import { defineCommand } from 'util';
import { ColorIndex } from '/rom/lang/js/lib/term';
import { Key, MouseAction, MouseButton } from '/rom/lang/js/lib/tty';
import { blitDigit, parseNfp } from '/rom/lang/js/lib/image';
import { resolve } from '/rom/lang/js/lib/resolve';
import { takeScreen } from '/rom/lang/js/lib/internal/games/app';
import { Canvas } from '/rom/lang/js/lib/internal/games/canvas';
import { Picture, linePoints, type Pixel, type Point, type Tool } from '/rom/lang/js/lib/internal/games/paint';

export const command = defineCommand({
    name: 'paint',
    description: 'Draw pictures and save them as .nfp files (the image module reads them).',
    positionals: [{ name: 'file', placeholder: 'file.nfp', description: 'The picture to open (or create when saved)' }],
    examples: ['paint', 'paint house.nfp'],
});
/** The picture may grow up to this many pixels each way. */
const LIMIT = 256;
const HELP = [
    'arrows      move the cursor (Shift: 8 cells)',
    'space       use the tool at the cursor',
    'v           pen down / up (pencil, eraser)',
    'p l b r g e pencil line box filled fill eraser',
    '0-9 [ ]     choose a colour (or click it)',
    'mouse       left draws, right erases',
    'u  Ctrl+Y   undo / redo',
    's  o        save / open',
    'q           quit (twice with unsaved changes)',
    'any key closes this help',
];
const COLOR_COUNT = 16;
/** The color index of blit digit `digit` (the other direction of image.blitDigit). */
const colorOfDigit = (digit: number): ColorIndex => (COLOR_COUNT - 1 - digit) as ColorIndex;
const TOOL_KEYS: Record<string, Tool> = { p: 'pencil', l: 'line', b: 'box', r: 'filled', g: 'fill', e: 'eraser' };
/** Colours the cursor mark is dark on. */
const LIGHT = new Set<number>([ColorIndex.WHITE, ColorIndex.YELLOW, ColorIndex.LIME, ColorIndex.PINK, ColorIndex.LIGHT_BLUE, ColorIndex.LIGHT_GRAY, ColorIndex.ORANGE]);

interface Prompt { label: string; text: string; done: (text: string) => void }
interface Stroke { color: Pixel; last: Point; anchor: Point | undefined }

export function main(argv: string[], cwd: string): void {
    let picture = new Picture();
    let name: string | undefined = command.parse(argv).positionals.file;
    if (name !== undefined) {
        let file = resolve(cwd, name);
        try {
            if (fs.existsSync(file)) picture = new Picture(parseNfp(fs.readFileSync(file, 'utf8')));
        } catch (e) {
            console.error(`paint: ${name}: ${(e as Error).message}`);
            process.exitCode = 1;
            return;
        }
    }

    let term = takeScreen({ mouse: true });
    let canvas = new Canvas(term);
    let tool: Tool = 'pencil';
    let color: ColorIndex = ColorIndex.RED;
    let cursor: Point = { x: 0, y: 0 };
    let left = 0, top = 0;
    let anchor: Point | undefined;
    let penDown = false;
    let stroke: Stroke | undefined;
    let prompt: Prompt | undefined;
    let message = 'Press ? for help';
    let warned: 'quit' | 'open' | undefined;
    let help = false;

    const viewW = (): number => canvas.width;
    const viewH = (): number => Math.max(0, canvas.height - 3);
    const paletteRow = (): number => canvas.height - 2;
    const swatch = (): number => Math.max(1, Math.min(3, Math.floor(canvas.width / COLOR_COUNT)));

    function follow(): void {
        if (cursor.x < left) left = cursor.x;
        if (cursor.x >= left + viewW()) left = cursor.x - viewW() + 1;
        if (cursor.y < top) top = cursor.y;
        if (cursor.y >= top + viewH()) top = cursor.y - viewH() + 1;
    }

    function limit(): Point {
        return { x: Math.max(viewW() + left, picture.width), y: Math.max(viewH() + top, picture.height) };
    }

    /** What the tool would make from `from` to `to`, on a copy of the picture. */
    function shape(from: Point, to: Point, paint: Pixel, kind: Tool): Picture {
        let copy = new Picture(picture.rows());
        applyShape(copy, from, to, paint, kind);
        return copy;
    }

    function applyShape(target: Picture, from: Point, to: Point, paint: Pixel, kind: Tool): void {
        if (kind === 'line') target.line(from, to, paint);
        else target.box(from, to, paint, kind === 'filled');
    }

    function draw(): void {
        canvas.clear();
        let w = viewW(), h = viewH();
        if (w < 20 || h < 3) {
            canvas.put(0, 0, 'paint: too small', ColorIndex.RED);
            canvas.flush();
            return;
        }
        let shown = picture;
        let end = stroke !== undefined ? stroke.last : cursor;
        let start = stroke !== undefined ? stroke.anchor : anchor;
        if (start !== undefined && (tool === 'line' || tool === 'box' || tool === 'filled')) {
            shown = shape(start, end, stroke !== undefined ? stroke.color : color, tool);
        }
        for (let y = 0; y < h; y++) {
            for (let x = 0; x < w; x++) {
                let pixel = shown.get(x + left, y + top);
                if (pixel === null) canvas.put(x, y + 1, '.', ColorIndex.GRAY, ColorIndex.BLACK);
                else canvas.put(x, y + 1, ' ', ColorIndex.WHITE, pixel);
            }
        }
        if (prompt === undefined) {
            let at = shown.get(cursor.x, cursor.y);
            let dark = at !== null && LIGHT.has(at);
            canvas.put(cursor.x - left, cursor.y - top + 1, penDown ? '#' : '+', dark ? ColorIndex.BLACK : ColorIndex.WHITE);
        }
        canvas.fill(0, 0, w, 1, ColorIndex.GRAY);
        canvas.put(0, 0, ` colour ${blitDigit(color)}  ${name ?? '(unnamed)'}${picture.modified ? '*' : ''}  ${tool}  ${cursor.x},${cursor.y}${penDown ? '  pen down' : ''}`, ColorIndex.WHITE);
        let sw = swatch();
        for (let digit = 0; digit < COLOR_COUNT; digit++) {
            let c = colorOfDigit(digit);
            let selected = c === color;
            let label = sw >= 3 ? (selected ? '[' + digit.toString(16) + ']' : ' ' + digit.toString(16) + ' ')
                : sw === 2 ? (selected ? '>' : ' ') + digit.toString(16)
                : selected ? '*' : ' ';
            canvas.put(digit * sw, paletteRow(), label, c === ColorIndex.WHITE || LIGHT.has(c) ? ColorIndex.BLACK : ColorIndex.WHITE, c);
        }
        if (help) {
            canvas.banner(HELP, ColorIndex.WHITE, ColorIndex.BLUE);
        }
        canvas.put(0, canvas.height - 1, prompt !== undefined ? `${prompt.label}${prompt.text}_` : message, ColorIndex.YELLOW);
        canvas.flush();
    }

    function toPicture(x: number, y: number): Point {
        return { x: x + left, y: y - 1 + top };
    }

    function inCanvas(x: number, y: number): boolean {
        return y >= 1 && y <= viewH() && x >= 0 && x < viewW();
    }

    /** Use the tool for a press at `at` with `paint` (null erases). */
    function press(at: Point, paint: Pixel): void {
        if (at.x >= LIMIT || at.y >= LIMIT) return;
        picture.checkpoint();
        if (tool === 'fill') {
            picture.fill(at, paint, limit());
        } else if (tool === 'line' || tool === 'box' || tool === 'filled') {
            stroke = { color: paint, last: at, anchor: at };
        } else {
            let value = tool === 'eraser' ? null : paint;
            picture.set(at.x, at.y, value);
            stroke = { color: value, last: at, anchor: undefined };
        }
        warned = undefined;
    }

    function drag(at: Point): void {
        if (stroke === undefined) return;
        if (stroke.anchor === undefined) {
            if (at.x < LIMIT && at.y < LIMIT && at.x >= 0 && at.y >= 0) {
                for (let p of linePoints(stroke.last, at)) picture.set(p.x, p.y, stroke.color);
                stroke.last = at;
            }
        } else {
            stroke.last = at;
        }
    }

    function release(): void {
        if (stroke === undefined) return;
        if (stroke.anchor !== undefined) {
            applyShape(picture, stroke.anchor, stroke.last, stroke.color, tool);
        }
        stroke = undefined;
    }

    function clampCursor(): void {
        cursor.x = Math.max(0, Math.min(LIMIT - 1, cursor.x));
        cursor.y = Math.max(0, Math.min(LIMIT - 1, cursor.y));
        follow();
    }

    function save(file: string): void {
        try {
            fs.writeFileSync(resolve(cwd, file), picture.toNfp());
            name = file;
            picture.modified = false;
            message = `Wrote ${file}`;
        } catch (e) {
            message = `${file}: ${(e as Error).message}`;
        }
    }

    function open(file: string): void {
        try {
            let rows = parseNfp(fs.readFileSync(resolve(cwd, file), 'utf8'));
            picture = new Picture(rows);
            name = file;
            cursor = { x: 0, y: 0 };
            left = 0;
            top = 0;
            anchor = undefined;
            message = `Opened ${file}`;
        } catch (e) {
            message = `${file}: ${(e as Error).message}`;
        }
    }

    function ask(label: string, initial: string, done: (text: string) => void): void {
        prompt = { label, text: initial, done };
    }

    function promptKey(key: TtyKeyInput, current: Prompt): void {
        if (key.code === Key.ENTER) {
            prompt = undefined;
            if (current.text !== '') current.done(current.text);
        } else if (key.code === Key.ESCAPE) {
            prompt = undefined;
            message = 'Cancelled';
        } else if (key.code === Key.BACKSPACE) {
            current.text = current.text.slice(0, -1);
        } else if (key.key.length === 1 && !key.ctrlKey && !key.altKey) {
            current.text += key.key;
        }
    }

    /** Whether losing the changes is fine: unmodified, or asked for twice in a row. */
    function confirmDiscard(action: 'quit' | 'open'): boolean {
        if (!picture.modified || warned === action) {
            warned = undefined;
            return true;
        }
        warned = action;
        message = `Unsaved changes: ${action === 'quit' ? 'q' : 'o'} again to ${action === 'quit' ? 'quit' : 'open'} anyway, s saves`;
        return false;
    }

    function saveCommand(): void {
        if (name !== undefined) save(name); else ask('Save as: ', '', save);
    }

    function keyDown(key: TtyKeyInput): void {
        if (key.ctrlKey) {
            if (key.code === Key.KEY_Z) message = picture.undo() ? 'Undone' : 'Nothing to undo';
            else if (key.code === Key.KEY_Y) message = picture.redo() ? 'Redone' : 'Nothing to redo';
            else if (key.code === Key.KEY_S) saveCommand();
            return;
        }
        let arrow = ({ [Key.ARROW_LEFT]: [-1, 0], [Key.ARROW_RIGHT]: [1, 0], [Key.ARROW_UP]: [0, -1], [Key.ARROW_DOWN]: [0, 1] } as Record<string, number[]>)[key.code];
        if (arrow !== undefined) {
            let step = key.shiftKey ? 8 : 1;
            cursor.x += arrow[0] * step;
            cursor.y += arrow[1] * step;
            clampCursor();
            if (penDown && (tool === 'pencil' || tool === 'eraser')) picture.set(cursor.x, cursor.y, tool === 'eraser' ? null : color);
            return;
        }
        let k = key.key.toLowerCase();
        if (key.code === Key.ESCAPE) {
            anchor = undefined;
            penDown = false;
        } else if (key.key === ' ' || key.code === Key.ENTER) {
            if (tool === 'line' || tool === 'box' || tool === 'filled') {
                if (anchor === undefined) {
                    anchor = { ...cursor };
                } else {
                    picture.checkpoint();
                    applyShape(picture, anchor, cursor, color, tool);
                    anchor = undefined;
                }
            } else {
                press({ ...cursor }, color);
                stroke = undefined;
            }
        } else if (k === 'v') {
            penDown = !penDown;
            if (penDown && (tool === 'pencil' || tool === 'eraser')) {
                picture.checkpoint();
                picture.set(cursor.x, cursor.y, tool === 'eraser' ? null : color);
            }
        } else if (TOOL_KEYS[k] !== undefined) {
            tool = TOOL_KEYS[k];
            anchor = undefined;
            message = `Tool: ${tool}`;
        } else if (/^[0-9]$/.test(k)) {
            color = colorOfDigit(Number(k));
        } else if (k === '[' || k === ']') {
            color = ((color + (k === ']' ? COLOR_COUNT - 1 : 1)) % COLOR_COUNT) as ColorIndex;
        } else if (k === 'u') {
            message = picture.undo() ? 'Undone' : 'Nothing to undo';
        } else if (k === 's') {
            saveCommand();
        } else if (k === 'o') {
            if (confirmDiscard('open')) ask('Open: ', '', open);
        } else if (k === '?') {
            help = true;
        }
    }

    process.stdin.on('keydown', (key) => {
        if (key.ctrlKey && (key.code === Key.KEY_C || key.code === Key.KEY_D)) process.exit();
        if (help) {
            help = false;
        } else if (prompt !== undefined) {
            promptKey(key, prompt);
        } else {
            let lower = key.ctrlKey ? '' : key.key.toLowerCase();
            let action = lower === 'q' ? 'quit' : lower === 'o' ? 'open' : undefined;
            if (action !== warned) warned = undefined;
            if (action === 'quit') {
                if (confirmDiscard('quit')) process.exit();
            } else {
                keyDown(key);
            }
        }
        draw();
    });
    process.stdin.on('mouse', (mouse) => {
        if (prompt !== undefined || mouse.action === MouseAction.MOVE || mouse.action === MouseAction.SCROLL) return;
        let paint: Pixel = mouse.button === MouseButton.RIGHT ? null : color;
        if (mouse.action === MouseAction.PRESS && mouse.y === paletteRow() && mouse.button === MouseButton.LEFT) {
            let digit = Math.floor(mouse.x / swatch());
            if (digit < COLOR_COUNT) color = colorOfDigit(digit);
        } else if (mouse.action === MouseAction.PRESS && inCanvas(mouse.x, mouse.y)
            && (mouse.button === MouseButton.LEFT || mouse.button === MouseButton.RIGHT)) {
            cursor = toPicture(mouse.x, mouse.y);
            press(cursor, paint);
        } else if (mouse.action === MouseAction.DRAG) {
            let at = toPicture(Math.max(0, Math.min(viewW() - 1, mouse.x)), Math.max(1, Math.min(viewH(), mouse.y)));
            drag(at);
            cursor = at;
        } else if (mouse.action === MouseAction.RELEASE) {
            release();
        }
        draw();
    });
    process.stdout.on('resize', () => {
        canvas.resize();
        follow();
        draw();
    });
    draw();
}
