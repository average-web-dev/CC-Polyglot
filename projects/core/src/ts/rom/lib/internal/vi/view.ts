// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/vi/view.ts — draws a vi Editor on a Term: the text rows (line numbers in front with 'number' /
// 'relativenumber', tabs expanded, '~' past the end of the file, the text colored by its syntax ('filetype', on a color
// screen), the Visual selection and the matches of the last search ('hlsearch') highlighted, the completion menu over
// the text), then the last row (the command line, a message, or the mode and the cursor position). Only rows that
// changed since the last draw are written, so typing does not repaint the whole screen.

import { ColorIndex, type Term } from '/rom/lib/term';
import type { TextBuffer } from '/rom/lib/internal/vi/buffer';
import type { Editor } from '/rom/lib/internal/vi/editor';
import { Highlighter, kindsOf, languageNamed, SYNTAX_COLORS, type Span } from '/rom/lib/internal/syntax/index';
import { compile, matchesOn } from '/rom/lib/internal/vi/search';
import { displayCol, expandTabs } from '/rom/lib/internal/vi/tabs';
import { batched, writeRaw } from '/rom/lib/internal/term_output';
import { CSI } from '/rom/lib/internal/csi';

/** A run of cells in one color. */
interface Segment {
    text: string;
    fg: ColorIndex;
    bg: ColorIndex;
}

/** A row: its segments, and a key to compare it with what is on screen. */
interface Row {
    segments: Segment[];
    key: string;
}

/** A row being drawn, cell by cell. */
interface Cells {
    text: string[];
    fg: ColorIndex[];
    bg: ColorIndex[];
}

/** The most candidates the completion menu shows at once (it scrolls). */
const MENU_ROWS = 8;

const MODES: Record<string, string> = {
    insert: '-- INSERT --', replace: '-- REPLACE --', char: '-- VISUAL --', line: '-- VISUAL LINE --',
    block: '-- VISUAL BLOCK --',
};

/** How a cell looks: plain, a search match, or selected. */
const PLAIN = 0, MATCH = 1, SELECTED = 2;

function row(segments: Segment[]): Row {
    return { segments, key: segments.map((s) => `${s.fg},${s.bg}:${s.text}`).join('|') };
}

function cells(width: number): Cells {
    return {
        text: new Array<string>(width).fill(' '),
        fg: new Array<ColorIndex>(width).fill(ColorIndex.WHITE),
        bg: new Array<ColorIndex>(width).fill(ColorIndex.BLACK),
    };
}

/** Write `text` into `into` from cell `x` on (clipped at the edge). */
function put(into: Cells, x: number, text: string, fg: ColorIndex, bg: ColorIndex): void {
    let i = 0;
    for (let ch of text) {
        let at = x + i++;
        if (at < 0 || at >= into.text.length) continue;
        into.text[at] = ch;
        into.fg[at] = fg;
        into.bg[at] = bg;
    }
}

/** The cells as runs of the same colors. */
function toRow(from: Cells): Row {
    let segments: Segment[] = [];
    let start = 0;
    let width = from.text.length;
    for (let x = 1; x <= width; x++) {
        if (x < width && from.fg[x] === from.fg[start] && from.bg[x] === from.bg[start]) continue;
        segments.push({ text: from.text.slice(start, x).join(''), fg: from.fg[start], bg: from.bg[start] });
        start = x;
    }
    return row(segments);
}

export class View {
    readonly #term: Term;
    readonly #editor: Editor;
    #rows: Row[] = [];
    #width = -1;
    #highlighter: Highlighter | undefined;
    /** The buffer the highlighter is for (a new one after :e). */
    #buffer: TextBuffer | undefined;

    constructor(term: Term, editor: Editor) {
        this.#term = term;
        this.#editor = editor;
    }

    /** Forget what is on screen, so the next draw writes every row. */
    invalidate(): void {
        this.#rows = [];
    }

    draw(): void {
        let term = this.#term;
        let editor = this.#editor;
        let { width, height } = term.getSize();
        if (width !== this.#width || this.#rows.length !== height) {
            this.#width = width;
            this.invalidate();
        }
        editor.setSize(width, height - 1);
        let color = term.isColor();
        let gutter = editor.gutter();
        let regex = editor.highlight && editor.options.hlsearch && editor.lastSearch !== undefined
            ? compile(editor.lastSearch.pattern, editor.options) : undefined;

        let lastLine = Math.min(editor.top + height - 2, editor.buffer.lineCount - 1);
        let syntax = this.#syntaxSpans(color, editor.top, lastLine);

        let grid: Cells[] = [];
        for (let y = 0; y < height - 1; y++) {
            let line = editor.top + y;
            let into = cells(width);
            grid.push(into);
            if (line >= editor.buffer.lineCount) {
                put(into, 0, '~', color ? ColorIndex.BLUE : ColorIndex.WHITE, ColorIndex.BLACK);
                continue;
            }
            if (gutter > 0) {
                let number = editor.options.relativenumber && line !== editor.cursor.line
                    ? Math.abs(line - editor.cursor.line) : line + 1;
                let fg = color ? ColorIndex.YELLOW : ColorIndex.WHITE;
                put(into, 0, String(number).padStart(gutter - 1) + ' ', fg, ColorIndex.BLACK);
            }
            this.#text(into, gutter, line, typeof regex === 'string' ? undefined : regex, color, syntax?.[y]);
        }
        this.#menu(grid, gutter, color);
        let rows = grid.map(toRow);
        rows.push(this.#lastRow(width));

        // One write per frame: the whole redraw reaches the terminal at once.
        batched(term, () => {
            term.setCursorBlink(false);
            this.#scrollRows(rows, height - 1);
            for (let y = 0; y < rows.length; y++) {
                let next = rows[y];
                if (this.#rows[y]?.key === next.key) continue;
                term.setCursorPos({ x: 0, y });
                for (let segment of next.segments) {
                    term.setTextColor(segment.fg);
                    term.setBackgroundColor(segment.bg);
                    term.write(segment.text);
                }
            }
            term.setTextColor(ColorIndex.WHITE);
            term.setBackgroundColor(ColorIndex.BLACK);
            this.#rows = rows;

            if (editor.mode === 'command') {
                term.setCursorPos({ x: Math.min(width - 1, 1 + editor.command.length), y: height - 1 });
            } else {
                let x = displayCol(editor.buffer.line(editor.cursor.line), editor.cursor.col) - editor.left + gutter;
                term.setCursorPos({ x, y: editor.cursor.line - editor.top });
            }
            term.setCursorBlink(true);
        });
    }

    /**
     * When the text rows on screen only moved (the view scrolled), scroll them on the terminal within a scroll region
     * over the text rows and shift what is known to be on screen, so only the rows that came in are drawn again.
     */
    #scrollRows(next: Row[], textRows: number): void {
        let shown = this.#rows;
        if (shown.length !== next.length) return;
        let matches = (shift: number) => {
            let count = 0;
            for (let y = 0; y < textRows; y++) {
                let from = y + shift;
                if (from >= 0 && from < textRows && shown[from]?.key === next[y].key) count++;
            }
            return count;
        };
        let best = 0, bestMatches = matches(0);
        for (let shift = 1 - textRows; shift < textRows; shift++) {
            if (shift === 0) continue;
            let count = matches(shift);
            if (count > bestMatches) {
                best = shift;
                bestMatches = count;
            }
        }
        if (best === 0 || !writeRaw(this.#term, CSI.scrollRegion(0, textRows - 1) + CSI.scroll(best) + CSI.scrollRegion())) {
            return;
        }
        // Rows that came in are blank on screen: unknown, so they are drawn.
        let moved: Row[] = [];
        for (let y = 0; y < textRows; y++) moved.push(shown[y + best]);
        this.#rows = [...moved, ...shown.slice(textRows)];
    }

    /** The spans of lines `first` to `last` when they are highlighted (on a color screen, with a known filetype). */
    #syntaxSpans(color: boolean, first: number, last: number): Span[][] | undefined {
        let editor = this.#editor;
        let language = color && editor.syntax ? languageNamed(editor.options.filetype) : undefined;
        if (language === undefined) {
            this.#highlighter = undefined;
            return undefined;
        }
        let buffer = editor.buffer;
        if (buffer !== this.#buffer) {
            this.#buffer = buffer;
            this.#highlighter = undefined;
            buffer.onChange((start, end, inserted) => {
                if (this.#buffer !== buffer) return;
                this.#highlighter?.edited(start.line, end.line - start.line, inserted.split('\n').length - 1);
            });
        }
        if (this.#highlighter?.language !== language) this.#highlighter = new Highlighter(language);
        return this.#highlighter.spans(first, last, (i) => buffer.line(i));
    }

    /** Line `line` into the cells from `x0` on: colored by `spans`, the search matches and the selection on top. */
    #text(into: Cells, x0: number, line: number, regex: RegExp | undefined, color: boolean, spans?: Span[]): void {
        let editor = this.#editor;
        let source = editor.buffer.line(line);
        let width = into.text.length - x0;
        let looks = new Array<number>(width).fill(PLAIN);
        let mark = (from: number, to: number, look: number) => {
            for (let x = Math.max(0, from - editor.left); x < Math.min(width, to - editor.left); x++) looks[x] = look;
        };
        if (regex !== undefined) {
            for (let [start, end] of matchesOn(regex, source)) {
                mark(displayCol(source, start), displayCol(source, Math.max(end, start + 1)), MATCH);
            }
        }
        let [from, to] = this.#selected(line);
        mark(from, to, SELECTED);

        // The syntax color of each screen column (a tab covers several).
        let syntaxFg: (ColorIndex | undefined)[] = [];
        if (spans !== undefined && spans.length > 0) {
            let kinds = kindsOf(spans, source.length);
            for (let col = 0; col < source.length; col++) {
                let kind = kinds[col];
                let fg = kind === undefined ? undefined : SYNTAX_COLORS[kind];
                let cellsOf = displayCol(source, col + 1) - displayCol(source, col);
                for (let i = 0; i < cellsOf; i++) syntaxFg.push(fg);
            }
        }
        let text = expandTabs(source);
        for (let x = 0; x < width; x++) {
            let look = looks[x];
            let col = editor.left + x;
            let fg = look === PLAIN ? syntaxFg[col] ?? ColorIndex.WHITE : ColorIndex.BLACK;
            let bg = look === SELECTED ? (color ? ColorIndex.LIGHT_GRAY : ColorIndex.WHITE)
                : look === MATCH ? (color ? ColorIndex.YELLOW : ColorIndex.WHITE) : ColorIndex.BLACK;
            put(into, x0 + x, col < text.length ? text.charAt(col) : ' ', fg, bg);
        }
    }

    /** The completion menu: below the cursor's row (above it if there is no room), at the start of the word. */
    #menu(grid: Cells[], gutter: number, color: boolean): void {
        let editor = this.#editor;
        let menu = editor.completion;
        if (menu === undefined || menu.items.length < 2) return;
        let width = grid[0]?.text.length ?? 0;
        let shown = Math.min(menu.items.length, MENU_ROWS, grid.length - 1);
        if (shown <= 0) return;
        // The window of candidates shown keeps the selected one in it.
        let first = Math.max(0, Math.min(menu.selected - shown + 1, menu.items.length - shown));
        if (menu.selected < first) first = Math.max(0, menu.selected);
        let items = menu.items.slice(first, first + shown);
        let cellWidth = Math.min(width, Math.max(...items.map((item) => item.length)) + 2);
        let y = editor.cursor.line - editor.top;
        let top = y + 1 + shown <= grid.length ? y + 1 : Math.max(0, y - shown);
        let text = editor.buffer.line(menu.start.line);
        let x = Math.max(0, Math.min(displayCol(text, menu.start.col) - editor.left + gutter - 1, width - cellWidth));
        items.forEach((item, i) => {
            let selected = first + i === menu.selected;
            let fg = selected ? ColorIndex.BLACK : ColorIndex.WHITE;
            let bg = selected ? (color ? ColorIndex.LIGHT_GRAY : ColorIndex.WHITE) : (color ? ColorIndex.GRAY : ColorIndex.BLACK);
            put(grid[top + i], x, (' ' + item).padEnd(cellWidth).slice(0, cellWidth), fg, bg);
        });
    }

    /** The screen columns [from, to) of `line` the Visual selection covers ([0, 0) if none). */
    #selected(line: number): [number, number] {
        let editor = this.#editor;
        let selection = editor.selection();
        if (selection === undefined || line < selection.start.line || line > selection.end.line) return [0, 0];
        let text = editor.buffer.line(line);
        // A selected line break shows as one cell after the text.
        let width = displayCol(text, text.length);
        switch (selection.kind) {
            case 'line':
                return [0, width + 1];
            case 'block':
                if (selection.right === Infinity) return [selection.left, Math.max(width, selection.left + 1)];
                return [selection.left, selection.right + 1];
            default: {
                let from = line === selection.start.line ? displayCol(text, selection.start.col) : 0;
                let end = selection.end.col;
                let to = line !== selection.end.line || end >= text.length ? width + 1 : displayCol(text, end + 1);
                return [from, to];
            }
        }
    }

    /** The command line, a message, or the mode and where the cursor is. */
    #lastRow(width: number): Row {
        let editor = this.#editor;
        let plain = (text: string, fg: ColorIndex = ColorIndex.WHITE) =>
            row([{ text: text.padEnd(width).slice(0, width), fg, bg: ColorIndex.BLACK }]);
        if (editor.mode === 'command') {
            let text = editor.prompt + editor.command;
            return plain(text.slice(Math.max(0, text.length - width + 1)));
        }
        let pending = editor.pendingKeys === '' ? '' : editor.pendingKeys.slice(-10) + '  ';
        let position = `${editor.cursor.line + 1},${editor.cursor.col + 1}`;
        let ruler = `${pending}${editor.buffer.modified ? '[+] ' : ''}${position}`;
        let mode = editor.mode === 'visual' ? editor.visual!.kind : editor.mode;
        let recording = editor.recording === undefined ? '' : `recording @${editor.recording}`;
        let left = editor.message !== '' ? editor.message : [MODES[mode] ?? '', recording].filter((s) => s !== '').join(' ');
        let fg = editor.error ? ColorIndex.RED : ColorIndex.WHITE;
        if (editor.message !== '' && editor.message.length > width - ruler.length - 1) return plain(left, fg);
        let room = width - ruler.length - 1;
        return plain(left.slice(0, room).padEnd(room) + ' ' + ruler, fg);
    }
}
