// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/games/app.ts — what the full-screen games share: argument parsing, taking the terminal and
// reading keys.

import { Term } from '/rom/lib/term';
import { CSI, Key } from '/rom/lib/tty';
import type { Direction } from '/rom/lib/internal/games/worm';

/**
 * Check the arguments of a game that takes none (only --help). Returns whether to go on; prints the usage (exit code 0)
 * or the error (`prog: message`, exit code 2) otherwise.
 */
export function parseArgs(prog: string, args: string[], usage: string, description: string): boolean {
    if (args.length === 1 && (args[0] === '--help' || args[0] === '-h')) {
        console.log(`Usage: ${usage}\n${description}`);
        return false;
    }
    if (args.length > 0) {
        console.error(args[0].startsWith('-') ? `${prog}: unknown option '${args[0]}'` : `${prog}: unexpected argument '${args[0]}'`);
        console.error(`Usage: ${usage}`);
        process.exitCode = 2;
        return false;
    }
    return true;
}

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
