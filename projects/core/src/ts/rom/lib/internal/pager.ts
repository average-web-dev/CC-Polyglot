// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/pager.ts — show styled text a screen at a time (man; less later). On a TTY: the alternate screen,
// scrolled with the arrows / j k, Space / PageDown / f, b / PageUp, g / Home, G / End, quit with q. Elsewhere (a pipe,
// a file) the text is written as it is, without styles.

import { Term, ColorIndex } from '/rom/lib/term';
import { CSI, Key } from '/rom/lib/tty';

/** A piece of text in one colour. */
export interface Span {
    text: string;
    color?: ColorIndex;
}

/** One row of the screen. */
export type Line = Span[];

/** Plain text as lines (one span each, no colour). */
export function plainLines(text: string, color?: ColorIndex): Line[] {
    return text.split('\n').map((row) => [{ text: row, color }]);
}

/**
 * Wrap spans at word boundaries to `width` columns; rows after the first start with `indent` spaces. Words longer than
 * a row are broken.
 */
export function wrapSpans(spans: Span[], width: number, indent = 0): Line[] {
    let lines: Line[] = [];
    let line: Line = [];
    let column = 0;
    let push = (text: string, color: ColorIndex | undefined) => {
        let last = line[line.length - 1];
        if (last !== undefined && last.color === color) last.text += text;
        else line.push({ text, color });
        column += text.length;
    };
    let newLine = () => {
        lines.push(line);
        line = indent > 0 ? [{ text: ' '.repeat(indent) }] : [];
        column = indent;
    };
    let available = Math.max(1, width);
    for (let span of spans) {
        for (let token of span.text.split(/( +)/)) {
            if (token === '') continue;
            if (/^ +$/.test(token)) {
                // Spaces at the end of a row are dropped.
                if (column + token.length <= available) push(token, span.color);
                else if (column > indent) newLine();
                continue;
            }
            if (column + token.length > available && column > indent) newLine();
            while (column + token.length > available) {
                let room = Math.max(1, available - column);
                push(token.slice(0, room), span.color);
                token = token.slice(room);
                newLine();
            }
            if (token !== '') push(token, span.color);
        }
    }
    lines.push(line);
    return lines;
}

/** The text of the lines, without styles. */
export function linesToText(lines: Line[]): string {
    return lines.map((line) => line.map((span) => span.text).join('').replace(/ +$/, '')).join('\n');
}

/**
 * Show the lines `render(width)` returns: paged on a TTY (re-rendered when the terminal is resized; the program ends
 * with q), written as plain text otherwise. `title` is shown in the status row.
 */
export function page(title: string, render: (width: number) => Line[]): void {
    if (!process.stdout.isTTY || !process.stdin.isTTY) {
        process.stdout.write(linesToText(render(80)) + '\n');
        return;
    }
    let term = new Term();
    process.stdout.write(CSI.alternateScreen(true));
    process.stdin.setRawMode(true);
    term.setCursorBlink(false);

    let { width, height } = term.getSize();
    let lines = render(width);
    let top = 0;
    let rows = () => Math.max(1, height - 1);
    let maxTop = () => Math.max(0, lines.length - rows());

    let draw = () => {
        term.setBackgroundColor(ColorIndex.BLACK);
        term.clear();
        for (let row = 0; row < rows(); row++) {
            let line = lines[top + row];
            if (line === undefined) break;
            term.setCursorPos({ x: 0, y: row });
            for (let span of line) {
                term.setTextColor(span.color ?? ColorIndex.WHITE);
                term.write(span.text);
            }
        }
        let last = Math.min(lines.length, top + rows());
        let position = lines.length <= rows() ? '(END)' : last >= lines.length ? `lines ${top + 1}-${last}/${lines.length} (END)`
            : `lines ${top + 1}-${last}/${lines.length}`;
        let status = ` ${title} ${position}  q to quit `.slice(0, width);
        term.setCursorPos({ x: 0, y: height - 1 });
        term.setBackgroundColor(ColorIndex.LIGHT_GRAY);
        term.setTextColor(ColorIndex.BLACK);
        term.write(status + ' '.repeat(Math.max(0, width - status.length)));
        term.setBackgroundColor(ColorIndex.BLACK);
        term.setTextColor(ColorIndex.WHITE);
    };
    let scrollTo = (next: number) => {
        next = Math.max(0, Math.min(maxTop(), next));
        if (next !== top) {
            top = next;
            draw();
        }
    };

    process.stdin.on('keydown', (key) => {
        if (key.ctrlKey) {
            if (key.code === Key.KEY_C || key.code === Key.KEY_D) process.exit();
            return;
        }
        switch (key.code) {
            case Key.ARROW_DOWN: case Key.ENTER: scrollTo(top + 1); return;
            case Key.ARROW_UP: scrollTo(top - 1); return;
            case Key.PAGE_DOWN: case Key.SPACE: scrollTo(top + rows()); return;
            case Key.PAGE_UP: scrollTo(top - rows()); return;
            case Key.HOME: scrollTo(0); return;
            case Key.END: scrollTo(maxTop()); return;
            case Key.ESCAPE: process.exit(); return;
        }
        switch (key.key) {
            case 'q': case 'Q': process.exit(); return;
            case 'j': scrollTo(top + 1); return;
            case 'k': scrollTo(top - 1); return;
            case 'f': scrollTo(top + rows()); return;
            case 'b': scrollTo(top - rows()); return;
            case 'd': scrollTo(top + Math.ceil(rows() / 2)); return;
            case 'u': scrollTo(top - Math.ceil(rows() / 2)); return;
            case 'g': scrollTo(0); return;
            case 'G': scrollTo(maxTop()); return;
        }
    });
    process.stdout.on('resize', () => {
        ({ width, height } = term.getSize());
        lines = render(width);
        top = Math.min(top, maxTop());
        draw();
    });
    draw();
}
