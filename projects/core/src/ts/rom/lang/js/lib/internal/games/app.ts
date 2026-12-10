// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/games/app.ts — what the full-screen games share: taking the terminal and reading keys.

import { Term } from '/rom/lang/js/lib/term';
import { CSI, Key } from '/rom/lang/js/lib/tty';
import type { Direction } from '/rom/lang/js/lib/internal/games/worm';

/** Switch to the alternate screen in raw mode; the end of the job puts everything back. */
export function takeScreen(options: { mouse?: boolean } = {}): Term {
    let term = new Term();
    process.stdout.write(CSI.alternateScreen(true) + (options.mouse ? CSI.mouse(true) : ''));
    process.stdin.setRawMode(true);
    term.setCursorBlink(false);
    term.clear();
    return term;
}

/** q, Escape (when `escape`) and Ctrl+C. */
export function isQuit(key: TtyKeyInput, escape = true): boolean {
    if (key.ctrlKey) return key.code === Key.KEY_C || key.code === Key.KEY_D;
    return key.key === 'q' || key.key === 'Q' || (escape && key.code === Key.ESCAPE);
}

/** An arrow key, WASD or hjkl as a direction. */
export function directionOf(key: TtyKeyInput): Direction | undefined {
    if (key.ctrlKey || key.altKey) return undefined;
    switch (key.code) {
        case Key.ARROW_UP: return 'up';
        case Key.ARROW_DOWN: return 'down';
        case Key.ARROW_LEFT: return 'left';
        case Key.ARROW_RIGHT: return 'right';
    }
    switch (key.key.toLowerCase()) {
        case 'w': case 'k': return 'up';
        case 's': case 'j': return 'down';
        case 'a': case 'h': return 'left';
        case 'd': case 'l': return 'right';
    }
    return undefined;
}
