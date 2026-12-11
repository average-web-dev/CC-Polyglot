// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/pager.ts — show styled text a screen at a time (man, less, more). page(), on a TTY: the alternate
// screen, scrolled with the arrows / j k, Space / PageDown / f, b / PageUp, d u, g / Home, G / End, searched with /
// (n N), quit with q, stopped with Ctrl+Z. more(): in the shell's own screen, stopping after every screenful. Elsewhere (a pipe, a file)
// the text is written as it is, without styles. The keys come from stdin, or from the controlling terminal when stdin
// is a pipe or a file (`ls | less`).

import { Term, ColorIndex } from '/rom/lib/term';
import { CSI, Key, type ReadStream } from '/rom/lib/tty';
import { current, foreground, killGroup } from '/rom/lib/internal/tty';
import { signalExitCode } from '/rom/lib/internal/constants';
import { isSuspendKey, suspend } from '/rom/lib/internal/program';
import { Signal, sleep } from '/rom/lib/system';
import { batched, writeRaw } from '/rom/lib/internal/term_output';

/** A piece of text in one colour. */
export interface Span {
    text: string;
    color?: ColorIndex;
}

/** One row of the screen. */
export type Line = Span[];

/** A row of a plain text: the line it is a piece of, so that a search sees the line and not the screen. */
type Row = Line & { source?: { text: string; room: number } };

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

/** Where a pager reads its keys: stdin if it is a terminal, else the controlling terminal (none: undefined). */
export function keyboard(): ReadStream | undefined {
    let job = current();
    return job.stdin.isTTY ? job.stdin as ReadStream : job.tty?.stdin;
}

/** A Term drawing on stdout that reads from `keys`. */
function termFor(keys: ReadStream): Term {
    return current().stdin === keys ? new Term() : new Term(current().tty!);
}

/** Tabs expanded to every 8th column and control characters as ^X, so a file cannot write to the terminal. */
function printable(text: string): string {
    if (!/[\t\x00-\x1f\x7f]/.test(text)) return text;
    let out = '';
    for (let i = 0; i < text.length; i++) {
        let code = text.charCodeAt(i);
        if (code === 9) out += ' '.repeat(8 - (out.length % 8));
        else if (code < 32 || code === 127) out += '^' + String.fromCharCode(code ^ 64);
        else out += text[i];
    }
    return out;
}

/** The rows of a plain text `width` columns wide: long lines are broken; `numbers` puts the line number before each. */
export function textRows(text: string, width: number, numbers = false): Line[] {
    let source = text.replace(/\r\n/g, '\n').split('\n');
    if (source.length > 1 && source[source.length - 1] === '') source.pop();
    let rows: Line[] = [];
    let gutter = numbers ? 7 : 0;
    let room = Math.max(1, width - gutter);
    source.forEach((line, index) => {
        let shown = printable(line);
        for (let at = 0; at === 0 || at < shown.length; at += room) {
            let spans: Row = [{ text: shown.slice(at, at + room) }];
            if (numbers) spans.unshift({ text: (at === 0 ? String(index + 1).padStart(6) : '      ') + ' ', color: ColorIndex.YELLOW });
            // The first row of a line carries it.
            if (at === 0) spans.source = { text: line, room };
            else spans.source = { text: '', room: 0 };
            rows.push(spans);
        }
    });
    return rows;
}

function textOf(line: Line): string {
    return line.map((span) => span.text).join('');
}

function writeRow(term: Term, line: Line): void {
    for (let span of line) {
        term.setTextColor(span.color ?? ColorIndex.WHITE);
        term.write(span.text);
    }
}

/** The rows in which a match of `pattern` (a global one) starts. */
function matchingRows(lines: Row[], pattern: RegExp): Set<number> {
    let found = new Set<number>();
    lines.forEach((row, index) => {
        let source = row.source;
        if (source !== undefined && source.room === 0) return;
        let text = source?.text ?? textOf(row);
        pattern.lastIndex = 0;
        let match: RegExpExecArray | null;
        while ((match = pattern.exec(text)) !== null) {
            let column = source === undefined ? 0 : printable(text.slice(0, match.index)).length;
            let wraps = source === undefined ? 0 : Math.floor(column / source.room);
            // A match at the very end of a full row does not start a new one.
            while (wraps > 0 && lines[index + wraps]?.source?.room !== 0) wraps--;
            found.add(index + wraps);
            if (match[0] === '') pattern.lastIndex++;
            if (pattern.lastIndex > text.length) break;
        }
    });
    return found;
}

/**
 * A pager started in the background stops, as on Unix (SIGTTOU), until it is brought to the foreground: it must not
 * take the screen of whoever has it.
 */
function waitForForeground(): void {
    let job = current();
    while (job.tty !== null && (foreground(job.tty) ?? job.pgid) !== job.pgid) {
        killGroup(job.pgid, 'SIGSTOP');
        // The stop takes hold when the process parks: a blocking call waits until it is continued.
        sleep(1);
    }
}

export interface PageOptions {
    /** Write the text and end at once if it fits on one screen (`less -F`). */
    quitIfFits?: boolean;
}

/**
 * Show the lines `render(width)` returns: paged on a TTY (re-rendered when the terminal is resized; the program ends
 * with q), written as plain text otherwise. `title` is shown in the status row.
 */
export function page(title: string, render: (width: number) => Line[], options: PageOptions = {}): void {
    let input = keyboard();
    if (!process.stdout.isTTY || input === undefined) {
        process.stdout.write(linesToText(render(80)) + '\n');
        return;
    }
    let keys: ReadStream = input;
    let term = termFor(keys);
    let { width, height } = term.getSize();
    let lines = render(width);
    if (options.quitIfFits && lines.length < height) {
        process.stdout.write(linesToText(lines) + '\n');
        return;
    }
    waitForForeground();
    // The terminal may have changed while the pager was stopped.
    ({ width, height } = term.getSize());
    lines = render(width);
    // The job only restores the terminal of a program that reads it: with stdin from a pipe, do it here.
    if (current().stdin !== keys) {
        let raw = keys.isRaw;
        let flowing = keys.readableFlowing;
        process.on('exit', () => {
            term.setCursorBlink(true);
            process.stdout.write(CSI.alternateScreen(false));
            keys.off('keydown', onKey);
            keys.setRawMode(raw);
            keys.setFlowing(flowing);
        });
    }
    process.stdout.write(CSI.alternateScreen(true));
    keys.setRawMode(true);
    term.setCursorBlink(false);

    let top = 0;
    let rows = () => Math.max(1, height - 1);
    let maxTop = () => Math.max(0, lines.length - rows());
    /** The pattern being typed after `/`, the last one searched, the row of its match and what the status says. */
    let typing: string | undefined;
    let pattern: RegExp | undefined;
    let match = -1;
    let message: string | undefined;

    let drawRow = (row: number) => {
        let line = lines[top + row];
        if (line === undefined) return;
        term.setCursorPos({ x: 0, y: row });
        writeRow(term, line);
    };
    let draw = () => batched(term, () => {
        term.setBackgroundColor(ColorIndex.BLACK);
        term.clear();
        for (let row = 0; row < rows(); row++) drawRow(row);
        drawStatus();
    });
    let drawStatus = () => {
        let last = Math.min(lines.length, top + rows());
        let position = lines.length <= rows() ? '(END)' : last >= lines.length ? `lines ${top + 1}-${last}/${lines.length} (END)`
            : `lines ${top + 1}-${last}/${lines.length}`;
        let status = (typing !== undefined ? `/${typing}` : ` ${message ?? `${title} ${position}  q to quit`} `).slice(0, width);
        term.setCursorPos({ x: 0, y: height - 1 });
        term.setBackgroundColor(ColorIndex.LIGHT_GRAY);
        term.setTextColor(ColorIndex.BLACK);
        term.write(status + ' '.repeat(Math.max(0, width - status.length)));
        term.setBackgroundColor(ColorIndex.BLACK);
        term.setTextColor(ColorIndex.WHITE);
    };
    /**
     * Move the view `shift` rows by scrolling the text rows within a scroll region, then draw only the rows that came
     * in and the status row; false (nothing drawn) when the terminal cannot be written to directly.
     */
    let scrollRows = (shift: number): boolean => batched(term, () => {
        if (!writeRaw(term, CSI.scrollRegion(0, rows() - 1) + CSI.scroll(shift) + CSI.scrollRegion())) return false;
        let [from, to] = shift > 0 ? [rows() - shift, rows()] : [0, -shift];
        for (let row = from; row < to; row++) drawRow(row);
        drawStatus();
        return true;
    });
    let scrollTo = (next: number) => {
        next = Math.max(0, Math.min(maxTop(), next));
        match = -1;
        if (next !== top || message !== undefined) {
            let shift = next - top;
            let scrolls = message === undefined && typing === undefined && shift !== 0 && Math.abs(shift) < rows();
            top = next;
            message = undefined;
            if (!scrolls || !scrollRows(shift)) draw();
        }
    };
    let found: Set<number> | undefined;
    /** Go to the next (`step` 1) or previous (-1) row matching the pattern. */
    let search = (step: number) => {
        if (pattern === undefined) return;
        if (found === undefined) found = matchingRows(lines, pattern);
        let from = match >= 0 ? match + step : step > 0 ? top : top - 1;
        for (let row = from; row >= 0 && row < lines.length; row += step) {
            if (!found.has(row)) continue;
            match = row;
            top = Math.min(row, maxTop());
            message = undefined;
            draw();
            return;
        }
        message = 'Pattern not found';
        draw();
    };

    let onKey = (key: TtyKeyInput) => {
        if (isSuspendKey(key)) return suspend();
        if (key.ctrlKey && !key.altKey) {
            if (key.code === Key.KEY_C || key.code === Key.KEY_D) process.exit();
            return;
        }
        if (typing !== undefined) {
            if (key.code === Key.ENTER) {
                if (typing !== '') {
                    try {
                        pattern = new RegExp(typing, 'g');
                    } catch {
                        pattern = new RegExp(typing.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'g');
                    }
                    found = undefined;
                }
                typing = undefined;
                match = -1;
                search(1);
                return;
            }
            if (key.code === Key.ESCAPE) typing = undefined;
            else if (key.code === Key.BACKSPACE) typing = typing === '' ? undefined : typing.slice(0, -1);
            else if (key.key.length === 1) typing += key.key;
            draw();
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
            case '/': typing = ''; message = undefined; draw(); return;
            case 'n': search(1); return;
            case 'N': search(-1); return;
        }
    };
    keys.on('keydown', onKey);
    // A pipeline's reader of the terminal finds it paused by the shell.
    keys.resume();
    let refit = () => {
        ({ width, height } = term.getSize());
        lines = render(width);
        top = Math.min(top, maxTop());
        match = -1;
        found = undefined;
        draw();
    };
    process.stdout.on('resize', refit);
    // Continued after Ctrl+Z: the alternate screen is blank again, and the terminal may have changed meanwhile.
    process.on('SIGCONT', refit);
    draw();
}

/**
 * Write a plain text a screenful at a time into the shell's screen, as `more` does: after each, `--More--` waits for
 * Space (the next screen), Enter (the next line) or q. Off a terminal the text is written at once.
 */
export function more(text: string): void {
    let keys = keyboard();
    if (!process.stdout.isTTY || keys === undefined) {
        process.stdout.write(text);
        return;
    }
    waitForForeground();
    let term = termFor(keys);
    let { width, height } = term.getSize();
    let lines = textRows(text, width);
    let raw = keys.isRaw;
    let left = Math.max(1, height - 1);
    for (let i = 0; i < lines.length; i++) {
        if (left === 0) {
            let prompt = `--More--(${Math.floor(i * 100 / lines.length)}%)`;
            process.stdout.write(CSI.sgr(7) + prompt + CSI.sgr(0));
            keys.setRawMode(true);
            let key: TtyKeyInput | undefined;
            do {
                key = term.readKey();
                if (key !== undefined && isSuspendKey(key)) {
                    suspend();
                    process.stdout.write(CSI.sgr(7) + prompt + CSI.sgr(0));
                }
            } while (key !== undefined && !(key.key === 'q' || key.key === 'Q' || key.key === ' ' || key.key === 'f'
                || key.key === 'j' || key.code === Key.ENTER || key.code === Key.ARROW_DOWN || key.ctrlKey && key.code === Key.KEY_C));
            keys.setRawMode(raw);
            process.stdout.write('\r' + ' '.repeat(prompt.length) + '\r');
            if (key !== undefined && key.ctrlKey) process.exitCode = signalExitCode(Signal.SIGINT);
            if (key === undefined || key.key === 'q' || key.key === 'Q' || key.ctrlKey) return;
            left = key.key === ' ' || key.key === 'f' ? Math.max(1, height - 1) : 1;
        }
        process.stdout.write(textOf(lines[i]!) + '\n');
        left--;
    }
}
