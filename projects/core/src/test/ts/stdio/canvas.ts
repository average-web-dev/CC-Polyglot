// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The canvas module (#90) and the pixel framebuffer of a TTY (#91). Run by StdioLibraryTest.

import * as prelude from './prelude';
import { Canvas, CHAR_HEIGHT, CHAR_WIDTH } from 'canvas';
import { Color } from 'color';
import { ColorIndex } from 'term';
import { TTY } from 'tty';

const eq = prelude.eq, throws = prelude.throws;
const { RED, BLACK, WHITE, BLUE } = ColorIndex;

// ── The real framebuffer of a console: pixels, palette, font ────────────────────────────────────────────────────────

const screen = requireInternal('internal/screen') as typeof import('internal/screen');
let console1 = screen.getConsole(1);
eq(console1.hasFramebuffer(), true);
let framebuffer = console1.openFramebuffer();
eq(framebuffer.isOpen(), true);
let size = framebuffer.getSize();
eq([size.width, size.height].join(), [size.columns * 6, size.rows * 9].join(), '6 × 9 pixels per cell');
throws(() => console1.openFramebuffer(), 'EBUSY', 'one holder at a time');

eq(Array.from(framebuffer.getPixels(0, 0, 2, 2)).join(), '0,0,0,0', 'starts black');
framebuffer.setPixels(1, 1, 2, 2, new Uint8Array([RED, BLUE, WHITE, RED]));
eq(Array.from(framebuffer.getPixels(0, 0, 3, 3)).join(), [0, 0, 0, 0, RED, BLUE, 0, WHITE, RED].join(), 'a rectangle');
framebuffer.setPixels(0, 0, 2, 2, new Uint8Array([1, 2, 9, 3, 4, 9]), 3);
eq(Array.from(framebuffer.getPixels(0, 0, 2, 2)).join(), '1,2,3,4', 'a stride skips the rest of each row');
framebuffer.setPixels(-1, -1, 2, 2, new Uint8Array([9, 9, 9, 5]));
eq(framebuffer.getPixels(0, 0, 1, 1)[0], 5, 'clipped to the display');
eq(Array.from(framebuffer.getPixels(-1, 0, 2, 1)).join(), '0,5', 'outside reads as 0');
throws(() => framebuffer.setPixels(0, 0, 2, 2, new Uint8Array([1, 2, 3])), undefined, 'too few pixels');
throws(() => framebuffer.setPixels(0, 0, 1, 1, new Uint8Array([16])), undefined, 'not a palette index');
framebuffer.fill(0, 0, 3, 1, WHITE);
eq(Array.from(framebuffer.getPixels(0, 0, 4, 1)).join(), [WHITE, WHITE, WHITE, 0].join());
framebuffer.clear(BLUE);
eq(framebuffer.getPixels(size.width - 1, size.height - 1, 1, 1)[0], BLUE);
throws(() => framebuffer.fill(0, 0, 1, 1, 16));

let font = framebuffer.getFont();
eq(font.length, 256 * 9, '9 rows per character');
eq(Array.from(font.subarray(65 * 9, 65 * 9 + 3)).join(), '14,17,31', "'A': .###.. / #...#. / #####.");

eq(framebuffer.getPaletteColor(RED), 0xcc4c4c);
framebuffer.setPaletteColor(RED, 0x123456);
eq(framebuffer.getPaletteColor(RED), 0x123456);
framebuffer.resetPalette();
eq(framebuffer.getPaletteColor(RED), 0xcc4c4c);
framebuffer.close();
eq(framebuffer.isOpen(), false);
framebuffer.setPixels(0, 0, 1, 1, new Uint8Array([1])); // closed: ignored

// Every console has a framebuffer of its own.
let first = screen.getConsole(1).openFramebuffer();
let second = screen.getConsole(2).openFramebuffer();
first.fill(0, 0, 1, 1, RED);
second.fill(0, 0, 1, 1, BLUE);
eq([first.getPixels(0, 0, 1, 1)[0], second.getPixels(0, 0, 1, 1)[0]].join(), [RED, BLUE].join());
first.close();
second.close();

eq(new TTY().hasFramebuffer(), false);
throws(() => new TTY().openFramebuffer(), 'ENODEV');

// ── Canvas on a real console ─────────────────────────────────────────────────────────────────────────────────────────

let canvas = new Canvas({ output: TTY.from(screen.getConsole(1)).stdout });
eq([canvas.width, canvas.height].join(), [canvas.columns * CHAR_WIDTH, canvas.rows * CHAR_HEIGHT].join());
canvas.circle(20, 20, 10, RED, { fill: true });
canvas.render();
throws(() => new Canvas({ output: TTY.from(screen.getConsole(1)).stdout }), 'EBUSY');
canvas.close();
canvas.close();
canvas.render(); // closed: nothing happens
screen.getConsole(1).openFramebuffer().close();

// Mouse events in canvas pixels: the first listener switches raw mode and SGR-Pixels on, the last one off.
{
    let tty = TTY.from(screen.getConsole(1));
    let mouseCanvas = new Canvas({ output: tty.stdout, input: tty.stdin });
    let seen: string[] = [];
    let onMouse = (e: TtyMouseInput) => { seen.push(`${e.action} ${e.x},${e.y} ${e.pixels}`); };
    eq(tty.isRaw, false);
    mouseCanvas.on('mouse', onMouse);
    eq(tty.isRaw, true, 'raw mode for the mouse');
    eq(tty.stdin.isMousePixels(), true, 'reports in pixels');
    // Reports reach the canvas through its input. A virtual TTY as input reports cells (no device to ask for
    // pixels): the canvas turns them into the cell's top left pixel. Pixel reports on a display: StdioFramebufferTest.
    let virtual = new TTY();
    let virtualCanvas = new Canvas({ output: TTY.from(screen.getConsole(2)).stdout, input: virtual.stdin });
    virtualCanvas.on('mouse', onMouse);
    eq(virtual.isRaw, true);
    eq(virtual.stdin.readableFlowing, true, "a 'mouse' listener starts the flow");
    virtual.input('\x1b[<0;3;2M\x1b[<0;3;2m');
    await new Promise<void>((resolve) => setTimeout(resolve, 1));
    eq(seen.join('|'), 'press 12,9 true|release 12,9 true');
    virtualCanvas.close();
    eq(virtual.isRaw, false);
    mouseCanvas.off('mouse', onMouse);
    eq(tty.isRaw, false, 'raw mode as before');
    eq(tty.stdin.isMousePixels(), false);
    eq(/\[\?100[0-3]h/.test(tty.handle.getModes() ?? ''), false, 'no mouse reports');

    mouseCanvas.once('mouse', onMouse);
    eq(tty.stdin.isMousePixels(), true);
    mouseCanvas.close();
    eq(tty.stdin.isMousePixels(), false, 'close() switches the mouse off');
    eq(tty.isRaw, false);
}

// No display: a virtual TTY, a pipe.
throws(() => new Canvas({ output: new TTY().stdout }), 'ENODEV');
throws(() => new Canvas({ output: { isTTY: false } as unknown as TtyWriteStream }), 'ENODEV');

// ── Drawing, through a stand-in framebuffer that records what render() sends ────────────────────────────────────────

let sent: string[] = [];
let closed = false;
let palette = [0x111111, 0xcc4c4c, 0x57a64e, 0x7f664c, 0x3366cc, 0xb266e5, 0x4c99b2, 0x999999,
    0x4c4c4c, 0xf2b2cc, 0x7fcc19, 0xdede6c, 0x99b2f2, 0xe57fd8, 0xf2b233, 0xf0f0f0];
let fake = {
    getSize: () => ({ width: 12, height: 9, columns: 2, rows: 1 }), isColor: () => true, isOpen: () => !closed,
    setPixels: (x: number, y: number, width: number, height: number, pixels: Uint8Array, stride = width) => {
        let rows: string[] = [];
        for (let j = 0; j < height; j++) rows.push(Array.from(pixels.subarray(j * stride, j * stride + width)).join(''));
        sent.push(`${x},${y},${width}x${height}:${rows.join('/')}`);
    },
    getFont: () => font,
    getPaletteColor: (i: number) => palette[i], setPaletteColor: (i: number, rgb: number) => { palette[i] = rgb; },
    resetPalette() {}, close: () => { closed = true; },
};
let listeners = 0;
let display = { isTTY: true, hasFramebuffer: () => true, openFramebuffer: () => fake,
    on() { listeners++; }, off() { listeners--; } };
canvas = new Canvas({ output: display as unknown as TtyWriteStream });
eq([canvas.width, canvas.height, canvas.columns, canvas.rows].join(), '12,9,2,1', "the framebuffer's size");
eq(listeners, 1, "listens for 'resize'");

canvas.render();
eq(sent.length, 0, 'nothing drawn, nothing sent (the display starts black)');
canvas.setPixel(2, 1, RED);
canvas.setPixel(4, 2, BLUE);
canvas.render();
eq(sent.join('|'), `2,1,3x2:${RED}00/00${BLUE}`, 'the rectangle around the changed pixels');
sent = [];
canvas.setPixel(2, 1, RED);
canvas.render();
eq(sent.length, 0, 'a pixel set to what it is changes nothing');

// Colours: an index as it is, RGB the nearest palette entry.
eq(canvas.colorIndex(RED), RED);
eq(canvas.colorIndex('#cc4c4c'), RED);
eq(canvas.colorIndex([250, 250, 250]), WHITE);
eq(canvas.colorIndex(Color.from('#3366cd')), BLUE);
throws(() => canvas.colorIndex(16), 'ERR_OUT_OF_RANGE');

// Shapes.
canvas.clear(BLACK);
canvas.line(0, 0, 5, 5, WHITE);
eq([0, 1, 2, 3, 4, 5].map((i) => canvas.getPixel(i, i)).join(), Array(6).fill(WHITE).join(), 'a diagonal line');
eq(canvas.getPixel(1, 0), BLACK);
canvas.clear(BLACK);
canvas.circle(4, 4, 2, RED, { fill: true });
eq([canvas.getPixel(4, 4), canvas.getPixel(4, 2), canvas.getPixel(0, 0)].join(), [RED, RED, BLACK].join());
canvas.clear(BLACK);
canvas.circle(4, 4, 2, RED);
eq([canvas.getPixel(4, 4), canvas.getPixel(6, 4)].join(), [BLACK, RED].join(), 'an outline leaves the middle');
canvas.clear(BLACK);
canvas.rect(1, 1, 4, 4, WHITE);
eq([canvas.getPixel(1, 1), canvas.getPixel(2, 2), canvas.getPixel(4, 4)].join(), [WHITE, BLACK, WHITE].join());
canvas.floodFill(2, 2, RED);
eq([canvas.getPixel(2, 2), canvas.getPixel(3, 3), canvas.getPixel(1, 1), canvas.getPixel(0, 0)].join(),
    [RED, RED, WHITE, BLACK].join(), 'flood fill stops at the outline');
eq(canvas.getPixel(-1, 0), undefined);
canvas.setPixel(100, 100, RED); // skipped
sent = [];
canvas.clear(BLACK);
canvas.rect(8, 3, 10, 2, BLUE, { fill: true });
canvas.render();
eq(sent.join('|'), '0,0,12x9:' + Array.from({ length: 9 }, (_, y) =>
    Array.from({ length: 12 }, (_, x) => x >= 8 && (y === 3 || y === 4) ? BLUE : BLACK).join('')).join('/'),
'clear() sends everything, a rectangle is clipped');

// Text in the display's font.
canvas.clear(BLACK);
eq(canvas.text(0, 0, 'A', WHITE), CHAR_WIDTH, 'returns the x after the text');
eq([0, 1, 2, 3, 4, 5].map((x) => canvas.getPixel(x, 0) === WHITE ? '#' : '.').join(''), '.###..', "the top row of 'A'");
eq(canvas.getPixel(0, 0), BLACK, 'without a background only the strokes');
canvas.text(6, 0, 'A', WHITE, BLUE);
eq(canvas.getPixel(6, 0), BLUE, 'with a background the whole cell');

// Whole pictures as palette indices.
canvas.clear(BLACK);
canvas.putPixels(10, 7, 3, [RED, BLUE, WHITE, WHITE, BLUE, RED]);
eq(Array.from(canvas.getPixels(9, 7, 4, 2)).join(), [BLACK, RED, BLUE, 0, BLACK, WHITE, BLUE, 0].join(),
    'clipped on the right, outside reads as 0');
eq(canvas.getPixels().length, 12 * 9);
throws(() => canvas.putPixels(0, 0, 1, [16]), 'ERR_INVALID_ARG_VALUE');

// Images: rows or flat with a width; null is transparent.
canvas.clear(BLACK);
canvas.drawImage(1, 1, [RED, null, '#f0f0f0', BLUE], { width: 2 });
eq([canvas.getPixel(1, 1), canvas.getPixel(2, 1), canvas.getPixel(1, 2), canvas.getPixel(2, 2)].join(),
    [RED, BLACK, WHITE, BLUE].join());
canvas.drawImage(0, 0, [[WHITE, WHITE]]);
eq(canvas.getPixel(1, 0), WHITE);
throws(() => canvas.drawImage(0, 0, [RED]), 'ERR_INVALID_ARG_VALUE');

// Dithering: a grey between black and white becomes a mix of the two (black and white only, so nothing else is near).
canvas.clear(BLACK);
for (let i = 0; i < 16; i++) if (i !== BLACK && i !== WHITE) canvas.setPaletteColor(i, '#ff0000');
canvas.drawImage(0, 0, Array(54).fill('#808080'), { width: 6, dither: true });
let whites = 0;
for (let y = 0; y < 9; y++) for (let x = 0; x < 6; x++) if (canvas.getPixel(x, y) === WHITE) whites++;
eq(whites > 15 && whites < 39, true, 'about half white: ' + whites);

// An adaptive palette: the colours drawn become palette entries of the display.
canvas.adaptPalette(['#102030', '#102030', '#f0e0d0'], [RED, BLUE]);
eq([palette[RED], palette[BLUE]].sort().join(), [0x102030, 0xf0e0d0].sort().join(), 'set on the framebuffer');
eq(canvas.colorIndex('#f0e0d0') === RED || canvas.colorIndex('#f0e0d0') === BLUE, true);

canvas.close();
eq(closed, true);
eq(listeners, 0);
