// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/bin/edit.ts — full-screen text editor.
//
//   edit <path>   — open (or create) a file for editing.
//
// Event driven, like vi: main() switches to the alternate screen, puts stdin in raw mode with bracketed paste, listens
// to its 'keydown' / 'paste' events (and stdout's 'resize'), draws through a Term and returns; the flowing stdin keeps
// the program alive until the editor exits with process.exit(), and the end of the job gives the TTY back. Esc opens the menu (Save / Exit;
// arrows to select, Enter to invoke); Ctrl+S saves, Ctrl+Q exits.
//
// A simple editor on purpose (vi is the full one): load / edit / save plain text, scrolling, paste, resize, and on a
// color screen the syntax colors vi uses (/rom/lib/internal/syntax), the language found from the file name.

import fs     from 'fs';
import { ColorIndex, Term, Key } from '/rom/lib/term';
import { CSI } from '/rom/lib/tty';
import config from 'config';
import { defineCommand } from 'util';
import { isSuspendKey, suspend } from '/rom/lib/internal/program';
import { detectLanguage, Highlighter, kindsOf, SYNTAX_COLORS, type Span } from '/rom/lib/internal/syntax/index';

export const command = defineCommand({
    name: 'edit',
    description: 'A simple full-screen text editor. Esc opens the menu (Save, Exit); Ctrl+S saves, Ctrl+Q exits.',
    positionals: [{ name: 'file', required: true, description: 'The file to edit (created when saved)' }],
    examples: ['edit startup.js'],
});

const cfg = config.define('edit', {
    tabSize: { type: 'number', default: 4, integer: true, min: 1, max: 16, description: 'Spaces inserted by the Tab key.' },
});

/** Shortcuts: the key pressed with Ctrl. */
const SHORTCUT_SAVE = Key.KEY_S, SHORTCUT_QUIT = Key.KEY_Q;

/** Normalise `p` to an absolute path, resolving against `cwd` and collapsing `.`/`..`. */
function resolve(p: string, cwd: string): string {
    if (!p.startsWith('/')) p = (cwd === '/' ? '' : cwd) + '/' + p;
    const out: string[] = [];
    for (let seg of p.split('/')) {
        if (seg === '' || seg === '.') continue;
        if (seg === '..') out.pop(); else out.push(seg);
    }
    return '/' + out.join('/');
}

export function main(argv: string[], cwd: string): void {
    const path = resolve(command.parse(argv).positionals.file, cwd ?? '/');
    const term = new Term();
    const canColor = term.isColor();

    // ── Document + view state ───────────────────────────────────────────────────
    let lines: string[] = [''];
    let cx = 0, cy = 0;          // caret: column within line, line index (0-based)
    let scrollX = 0, scrollY = 0;
    let modified = false;
    let running = true;
    let menuOpen = false;
    let menuSel = 0;
    let status = '';

    function load(): void {
        try {
            if (fs.existsSync(path)) {
                let content = fs.readFileSync(path, 'utf8');
                lines = content.split('\n');
                if (lines.length === 0) lines = [''];
            }
        } catch (e: any) {
            status = 'Could not read: ' + (e?.message ?? String(e));
        }
    }

    function save(): void {
        try {
            fs.writeFileSync(path, lines.join('\n'));
            modified = false;
            status = 'Saved ' + path;
        } catch (e: any) {
            status = 'Error: ' + (e?.message ?? String(e));
        }
    }

    const MENU = [
        { label: 'Save', action: () => { save(); } },
        { label: 'Exit', action: () => { running = false; } },
    ];

    // ── Rendering ───────────────────────────────────────────────────────────────

    /** Keep the caret inside the visible window, scrolling if needed. */
    function follow(): void {
        const { width, height } = term.getSize();
        const editHeight = height - 1;
        if (cy < scrollY) scrollY = cy;
        else if (cy >= scrollY + editHeight) scrollY = cy - editHeight + 1;
        if (cx < scrollX) scrollX = cx;
        else if (cx >= scrollX + width) scrollX = cx - width + 1;
    }

    function pad(s: string, width: number): string {
        return s.length >= width ? s.slice(0, width) : s + ' '.repeat(width - s.length);
    }

    function drawBar(width: number, height: number): void {
        term.setCursorPos({ x: 0, y: height - 1 });
        term.setBackgroundColor(canColor ? ColorIndex.LIGHT_GRAY : ColorIndex.BLACK);
        term.setTextColor(canColor ? ColorIndex.BLACK : ColorIndex.WHITE);
        if (menuOpen) {
            let s = ' ';
            for (let i = 0; i < MENU.length; i++) {
                s += i === menuSel ? `[${MENU[i].label}]` : ` ${MENU[i].label} `;
                s += ' ';
            }
            term.write(pad(s, width));
        } else {
            let left = `${modified ? '*' : ' '}${path}`;
            let right = `${cy + 1}:${cx + 1}`;
            let text = status !== '' ? status : `${left}`;
            let room = Math.max(0, width - right.length - 1);
            term.write(pad(text, room) + ' ' + right);
        }
        term.setBackgroundColor(ColorIndex.BLACK);
        term.setTextColor(ColorIndex.WHITE);
    }

    /** Write the visible part of line `index` (a row of `width` cells), in its syntax colors. */
    function drawLine(index: number, width: number, spans: Span[] | undefined): void {
        let line = lines[index] ?? '';
        let shown = pad(line.slice(scrollX, scrollX + width), width);
        if (spans === undefined || spans.length === 0) {
            term.setTextColor(ColorIndex.WHITE);
            term.write(shown);
            return;
        }
        let kinds = kindsOf(spans, line.length);
        let colorAt = (x: number) => {
            let kind = kinds[scrollX + x];
            return kind === undefined ? ColorIndex.WHITE : SYNTAX_COLORS[kind];
        };
        let start = 0;
        for (let x = 1; x <= width; x++) {
            if (x < width && colorAt(x) === colorAt(start)) continue;
            term.setTextColor(colorAt(start));
            term.write(shown.slice(start, x));
            start = x;
        }
    }

    function draw(): void {
        const { width, height } = term.getSize();
        const editHeight = height - 1;
        term.setBackgroundColor(ColorIndex.BLACK);
        let last = Math.min(scrollY + editHeight, lines.length) - 1;
        let spans = highlighter !== undefined && last >= scrollY
            ? highlighter.spans(scrollY, last, (i) => lines[i]) : undefined;
        for (let row = 0; row < editHeight; row++) {
            term.setCursorPos({ x: 0, y: row });
            drawLine(scrollY + row, width, spans?.[row]);
        }
        term.setTextColor(ColorIndex.WHITE);
        drawBar(width, height);
        if (menuOpen) {
            term.setCursorBlink(false);
        } else {
            term.setCursorPos({ x: cx - scrollX, y: cy - scrollY });
            term.setCursorBlink(true);
        }
    }

    /** Re-scroll + redraw after a state change. */
    function refresh(): void { follow(); draw(); }

    // ── Editing operations ──────────────────────────────────────────────────────

    function insertText(text: string): void {
        const parts = text.split('\n');
        const line = lines[cy];
        if (parts.length === 1) {
            lines[cy] = line.slice(0, cx) + text + line.slice(cx);
            cx += text.length;
        } else {
            let tail = line.slice(cx);
            lines[cy] = line.slice(0, cx) + parts[0];
            let inserted = parts.slice(1);
            let last = inserted.length - 1;
            cx = inserted[last].length;
            inserted[last] += tail;
            lines = lines.slice(0, cy + 1).concat(inserted, lines.slice(cy + 1));
            cy += parts.length - 1;
        }
        modified = true;
        refresh();
    }

    function enter(): void {
        const line = lines[cy];
        const tail = line.slice(cx);
        lines[cy] = line.slice(0, cx);
        lines.splice(cy + 1, 0, tail);
        cy++; cx = 0;
        modified = true;
        refresh();
    }

    function backspace(): void {
        if (cx > 0) {
            let line = lines[cy];
            lines[cy] = line.slice(0, cx - 1) + line.slice(cx);
            cx--;
        } else if (cy > 0) {
            let prev = lines[cy - 1];
            cx = prev.length;
            lines[cy - 1] = prev + lines[cy];
            lines.splice(cy, 1);
            cy--;
        } else return;
        modified = true;
        refresh();
    }

    function del(): void {
        const line = lines[cy];
        if (cx < line.length) {
            lines[cy] = line.slice(0, cx) + line.slice(cx + 1);
        } else if (cy < lines.length - 1) {
            lines[cy] = line + lines[cy + 1];
            lines.splice(cy + 1, 1);
        } else return;
        modified = true;
        refresh();
    }

    // ── Caret movement ──────────────────────────────────────────────────────────

    function moveVertical(dir: number): void {
        const ny = cy + dir;
        if (ny < 0 || ny >= lines.length) return;
        cy = ny;
        cx = Math.min(cx, lines[cy].length);
        refresh();
    }

    function moveLeft(): void {
        if (cx > 0) cx--;
        else if (cy > 0) { cy--; cx = lines[cy].length; }
        refresh();
    }

    function moveRight(): void {
        if (cx < lines[cy].length) cx++;
        else if (cy < lines.length - 1) { cy++; cx = 0; }
        refresh();
    }

    function pageMove(dir: number): void {
        const editHeight = term.getSize().height - 1;
        cy = Math.max(0, Math.min(lines.length - 1, cy + dir * editHeight));
        cx = Math.min(cx, lines[cy].length);
        refresh();
    }

    // ── Input ───────────────────────────────────────────────────────────────────

    function onMenuKey(key: TtyKeyInput): void {
        switch (key.code) {
            case Key.ARROW_LEFT:  menuSel = (menuSel - 1 + MENU.length) % MENU.length; draw(); break;
            case Key.ARROW_RIGHT: menuSel = (menuSel + 1) % MENU.length; draw(); break;
            case Key.ENTER: case Key.NUMPAD_ENTER:
                menuOpen = false;
                MENU[menuSel].action();
                if (running) draw();
                break;
            case Key.ESCAPE:
                menuOpen = false; status = ''; draw();
                break;
        }
    }

    function onKey(key: TtyKeyInput): void {
        if (isSuspendKey(key)) { suspend(); return; }
        if (key.code === Key.ESCAPE) { menuOpen = !menuOpen; menuSel = 0; status = ''; draw(); return; }
        if (menuOpen) { onMenuKey(key); return; }

        status = '';
        if (key.ctrlKey && key.code === SHORTCUT_SAVE) { save(); draw(); return; }
        if (key.ctrlKey && key.code === SHORTCUT_QUIT) { running = false; return; }
        switch (key.code) {
            case Key.ARROW_UP:    moveVertical(-1); return;
            case Key.ARROW_DOWN:  moveVertical(1); return;
            case Key.ARROW_LEFT:  moveLeft(); return;
            case Key.ARROW_RIGHT: moveRight(); return;
            case Key.HOME:        cx = 0; refresh(); return;
            case Key.END:         cx = lines[cy].length; refresh(); return;
            case Key.PAGE_UP:     pageMove(-1); return;
            case Key.PAGE_DOWN:   pageMove(1); return;
            case Key.BACKSPACE:   backspace(); return;
            case Key.DELETE:      del(); return;
            case Key.ENTER: case Key.NUMPAD_ENTER: enter(); return;
            case Key.TAB:         insertText(' '.repeat(cfg.get('tabSize'))); return;
        }
        // A printable character (typed or pasted).
        let ch = key.key;
        if (!key.ctrlKey && !key.altKey && ch.length === 1 && ch >= ' ' && ch !== '\x7f') insertText(ch);
    }

    // ── Lifecycle ───────────────────────────────────────────────────────────────

    const stdin = process.stdin;
    const stdout = process.stdout;

    /** Apply an input, then end the program when the editor exited. */
    function update(change: () => void): void {
        change();
        if (!running) process.exit();
    }

    load();
    let language = canColor ? detectLanguage(path, lines[0]) : undefined;
    const highlighter = language === undefined ? undefined : new Highlighter(language);
    stdout.write(CSI.alternateScreen(true) + CSI.bracketedPaste(true));
    stdin.setRawMode(true);
    term.clear();
    draw();
    stdin.on('keydown', (key) => { update(() => { onKey(key); }); });
    stdin.on('paste', (paste) => {
        update(() => { if (!menuOpen) { status = ''; insertText(paste.text.replace(/\r\n?/g, '\n')); } });
    });
    stdout.on('resize', () => { update(refresh); });
    // Continued after Ctrl+Z (fg): the alternate screen is blank again.
    process.on('SIGCONT', () => { update(refresh); });
}
