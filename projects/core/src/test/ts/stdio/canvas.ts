// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The canvas module (#90) and the framebuffer of a TTY (#91). Run by StdioLibraryTest.

import * as prelude from './prelude';
import { Canvas } from 'canvas';
import { Color } from 'color';
import { ColorIndex } from 'term';
import { CSI, TTY } from 'tty';

const eq = prelude.eq, throws = prelude.throws;
const { RED, BLACK, WHITE, BLUE } = ColorIndex;
const digit = (index: number): string => '0123456789abcdef'.charAt(15 - index);
const at = CSI.cursorTo;

// ── ANSI on a TTY without a display: the alternate screen, blit runs of CC's block characters ──────────────────────

const tty = new TTY(3, 2);
let canvas = new Canvas({ output: tty.stdout });
eq(tty.readOutput(), CSI.alternateScreen(true) + CSI.hideCursor, 'takes the alternate screen');
eq(canvas.direct, false, 'a virtual TTY has no display');
eq([canvas.width, canvas.height, canvas.columns, canvas.rows].join(), '6,6,3,2', '2×3 pixels per cell');

canvas.render();
const blank = CSI.blit('\x80\x80\x80', 'fff', 'fff');
eq(tty.readOutput(), at(0, 0) + blank + at(0, 1) + blank + CSI.hideCursor, 'the first render draws every row');
canvas.render(); // nothing changed: nothing written (the next read sees only the next change)

canvas.setPixel(0, 0, RED);
canvas.render();
eq(tty.readOutput(), at(0, 0) + CSI.blit('\x81', digit(RED), digit(BLACK)) + CSI.hideCursor, 'only the changed cell');

canvas.setPixel(3, 2, RED);
canvas.render();
eq(tty.readOutput(), at(1, 0) + CSI.blit('\x9f', digit(BLACK), digit(RED)) + CSI.hideCursor,
    'the bottom right pixel is the background: inverted, colours swapped');

canvas.clear();
canvas.rect(0, 0, 6, 6, BLUE, { fill: true });
canvas.setPixel(4, 3, RED);
canvas.setPixel(5, 3, WHITE);
canvas.setPixel(4, 4, WHITE);
canvas.render();
eq(tty.readOutput(), at(0, 0) + CSI.blit('\x80\x80\x80', 'bbb', 'bbb') + at(0, 1)
    + CSI.blit('\x80\x80\x86', 'bb' + digit(WHITE), 'bbb') + CSI.hideCursor,
    'a third colour takes the nearer of the cell\'s two (red is nearer to blue than to white)');

canvas.text(0, 1, 'hi', WHITE);
canvas.render();
eq(tty.readOutput(), at(0, 1) + CSI.blit('hi', '00', 'bb') + CSI.hideCursor, 'text keeps the background of its cells');
canvas.clearText(1);
canvas.render();
eq(tty.readOutput(), at(0, 1) + CSI.blit('\x80\x80', 'bb', 'bb') + CSI.hideCursor);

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
canvas.circle(3, 3, 2, RED, { fill: true });
eq(canvas.getPixel(3, 3), RED);
eq(canvas.getPixel(3, 1), RED);
eq(canvas.getPixel(0, 0), BLACK);
canvas.clear(BLACK);
canvas.circle(3, 3, 2, RED);
eq(canvas.getPixel(3, 3), BLACK, 'an outline leaves the middle');
eq(canvas.getPixel(5, 3), RED);
canvas.clear(BLACK);
canvas.rect(1, 1, 4, 4, WHITE);
canvas.floodFill(2, 2, RED);
eq([canvas.getPixel(2, 2), canvas.getPixel(3, 3), canvas.getPixel(1, 1), canvas.getPixel(0, 0)].join(),
    [RED, RED, WHITE, BLACK].join(), 'flood fill stops at the outline');
eq(canvas.getPixel(-1, 0), undefined);
canvas.setPixel(100, 100, RED); // skipped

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
tty.readOutput();
canvas.drawImage(0, 0, Array(36).fill('#808080'), { width: 6, dither: true });
let whites = 0;
for (let y = 0; y < 6; y++) for (let x = 0; x < 6; x++) if (canvas.getPixel(x, y) === WHITE) whites++;
eq(whites > 10 && whites < 26, true, 'about half white: ' + whites);

// An adaptive palette: the colours drawn become palette entries.
canvas.adaptPalette(['#102030', '#102030', '#f0e0d0'], [RED, BLUE]);
let palette = tty.readOutput() ?? '';
eq(palette.includes(CSI.setPaletteColor(RED, Color.from('#102030')))
    || palette.includes(CSI.setPaletteColor(BLUE, Color.from('#102030'))), true, 'OSC 4 for the new colours: ' + JSON.stringify(palette));
eq(canvas.colorIndex('#f0e0d0') === RED || canvas.colorIndex('#f0e0d0') === BLUE, true);

canvas.close();
eq(tty.readOutput(), CSI.resetPalette() + CSI.alternateScreen(false), 'gives the screen and palette back');
canvas.close();

// ── A pipe or a file: Unicode sextants with truecolor, a whole frame per render ────────────────────────────────────

let written = '';
let pipe = { isTTY: false, columns: 80, rows: 24, write(chunk: string) { written += chunk; return true; } };
canvas = new Canvas({ output: pipe as unknown as TtyWriteStream });
eq([canvas.columns, canvas.rows].join(), '80,24');
canvas.setPixel(0, 0, RED);
canvas.setPixel(1, 0, RED);
canvas.setPixel(0, 1, RED);
canvas.render();
let first = written.split('\n')[0];
eq(first.startsWith('\x1b[38;2;204;76;76;48;2;17;17;17m\u{1fb06}'), true, 'a sextant: ' + JSON.stringify(first.slice(0, 40)));
eq(written.split('\n').length, 25, 'every row, then a newline');
canvas.close();

// ── The direct mode, through a stand-in framebuffer ──────────────────────────────────────────────────────────────────

let blits: string[] = [];
let closed = false;
let fake = {
    getSize: () => ({ columns: 2, rows: 1 }), isColor: () => true, isOpen: () => !closed,
    blit: (x: number, y: number, text: string, fg: string, bg: string) => { blits.push([x, y, text, fg, bg].join()); },
    fill() {}, getPaletteColor: (i: number) => i === WHITE ? 0xffffff : 0x111111, setPaletteColor() {}, resetPalette() {},
    close: () => { closed = true; },
};
let display = { isTTY: true, hasFramebuffer: () => true, openFramebuffer: () => fake, columns: 9, rows: 9,
    write() { throw new Error('nothing goes through the TTY'); }, on() {}, off() {} };
canvas = new Canvas({ output: display as unknown as TtyWriteStream });
eq(canvas.direct, true);
eq([canvas.columns, canvas.rows].join(), '2,1', 'the framebuffer\'s size');
eq(canvas.getPaletteColor(WHITE).toNumber(), 0xffffff, 'the framebuffer\'s palette');
canvas.setPixel(2, 0, WHITE);
canvas.render();
eq(blits.join('|'), '0,0,\x80\x81,f0,ff', 'one blit per changed row');
blits = [];
canvas.setPixel(3, 0, WHITE);
canvas.render();
eq(blits.join('|'), '1,0,\x83,0,f', 'only the changed run');
canvas.close();
eq(closed, true);
canvas.render();

// ── The real framebuffers: a console has one, a virtual TTY has none ────────────────────────────────────────────────

const screen = requireInternal('internal/screen') as typeof import('internal/screen');
let console0 = screen.getConsole(0);
eq(console0.hasFramebuffer(), true);
let framebuffer = console0.openFramebuffer();
eq(framebuffer.isOpen(), true);
throws(() => console0.openFramebuffer(), 'EBUSY', 'one holder at a time');
framebuffer.blit(0, 0, 'ok', '00', 'ff');
throws(() => framebuffer.blit(0, 0, 'ok', '0', 'ff'), undefined, 'lengths must match');
throws(() => framebuffer.fill(0, 0, 1, 1, 'z'));
eq(framebuffer.getPaletteColor(RED), 0xcc4c4c);
framebuffer.setPaletteColor(RED, 0x123456);
eq(framebuffer.getPaletteColor(RED), 0x123456);
framebuffer.close();
eq(framebuffer.isOpen(), false);
console0.openFramebuffer().close();
eq(new TTY().hasFramebuffer(), false);
throws(() => new TTY().openFramebuffer(), 'ENODEV');
