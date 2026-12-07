// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/program.ts — what programs share: reporting errors (`prog: message`, exit code 1), refusing to
// run on the wrong kind of device, reading stdin, staying alive for an event. Command lines are parsed by util.defineCommand (`--help`, exit
// code 2 for a wrong command line).

import loop from 'internal/loop';
import { current } from '/rom/lib/internal/tty';

/**
 * Keep the program alive until the returned function is called: an event listener (`system.on`) alone does not, so a
 * program waiting only for an event holds this meanwhile.
 */
export function keepAlive(): () => void {
    let handle = loop.handle();
    return () => loop.handleClose(handle);
}

/**
 * Rewrite short options that are another name of an option (`{ R: 'r' }`: `cp -R` is `cp -r`) in `argv`, up to `--`.
 * Option groups (`-Rf`) are rewritten letter by letter.
 */
export function shortAliases(argv: string[], aliases: Record<string, string>): string[] {
    let end = argv.indexOf('--');
    return argv.map((word, index) => end >= 0 && index > end || !/^-[^-]/.test(word) ? word
        : '-' + word.slice(1).split('').map((c) => Object.prototype.hasOwnProperty.call(aliases, c) ? aliases[c] : c).join(''));
}

/** Print `prog: message` on stderr and set the exit code (1: the work failed, 2: the command line is wrong). */
export function fail(program: string, message: string, code: 1 | 2 = 1): void {
    console.error(`${program}: ${message}`);
    process.exitCode = code;
}

/** The `turtle` module, or undefined (reported as `prog: requires a turtle`) on any other device. */
export function requireTurtle(program: string): TurtleModule | undefined {
    try {
        return require('turtle');
    } catch {
        fail(program, 'requires a turtle');
        return undefined;
    }
}

/** The `commands` module, or undefined (reported as `prog: requires a command computer`). */
export function requireCommands(program: string): CommandsModule | undefined {
    try {
        return require('commands');
    } catch {
        fail(program, 'requires a command computer');
        return undefined;
    }
}

/** Parse a positive integer argument, or undefined. */
export function parseCount(text: string | undefined): number | undefined {
    if (text === undefined || !/^\d+$/.test(text)) return undefined;
    let n = Number(text);
    return n >= 1 ? n : undefined;
}

/** Everything left on the program's stdin (a pipe or file until its end; a terminal until Ctrl+D). */
export function readStdin(): string {
    let text = '';
    while (true) {
        let chunk = current().stdin.readSync();
        if (chunk === undefined) return text;
        text += chunk;
    }
}

/** The lines of `text` (without a last empty one after a final newline). */
export function lines(text: string): string[] {
    let out = text.split('\n');
    if (out.length > 0 && out[out.length - 1] === '') out.pop();
    return out;
}
