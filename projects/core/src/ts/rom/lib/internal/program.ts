// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/program.ts — what programs share: reporting errors (`prog: message`, exit code 1), refusing to
// run on the wrong kind of device, reading stdin and file operands, staying alive for an event, stopping on Ctrl+Z in
// raw mode. Command lines are parsed by util.defineCommand (`--help`, exit code 2 for a wrong command line).

import fs from 'fs';
import loop from 'internal/loop';
import { current, killGroup } from '/rom/lib/internal/tty';
import { Key } from '/rom/lib/internal/keys';
import { resolve } from '/rom/lib/resolve';
import { ExitCode } from '/rom/lib/internal/constants';

/**
 * Keep the program alive until the returned function is called: an event listener (`system.on`) alone does not, so a
 * program waiting only for an event holds this meanwhile.
 */
export function keepAlive(): () => void {
    let handle = loop.handle();
    return () => loop.handleClose(handle);
}

/**
 * Ctrl+Z. In cooked mode the terminal turns it into SIGTSTP; in raw mode it is a key like Ctrl+C, so a full-screen
 * program that should stop on it calls suspend() itself (and redraws on SIGCONT: after `fg` the screen is blank).
 */
export function isSuspendKey(key: TtyKeyInput): boolean {
    return key.type === 'keydown' && key.ctrlKey && !key.altKey && !key.metaKey && key.code === Key.KEY_Z;
}

/**
 * Stop the program's process group, as Ctrl+Z does in cooked mode. Returns once it is continued (`fg`, `bg`); its
 * SIGCONT listeners run after that.
 */
export function suspend(): void {
    killGroup(current().pgid, 'SIGTSTP');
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
export function fail(
    program: string, message: string, code: typeof ExitCode.FAILURE | typeof ExitCode.USAGE = ExitCode.FAILURE,
): void {
    console.error(`${program}: ${message}`);
    process.exitCode = code;
}

/**
 * Report an action that failed in the world (an error with a `code`, such as a turtle that cannot move) as
 * `prog: message` (exit code 1). Anything else is thrown on, so that it ends the program.
 */
export function actionFailed(
    program: string, error: unknown, describe: (message: string) => string = (message) => message,
): void {
    if (typeof (error as { code?: unknown } | null)?.code !== 'string') throw error;
    fail(program, describe((error as Error).message));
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

/** What arrived on the program's stdin next (waiting for it), or undefined at its end. */
export function readChunk(): string | undefined {
    return current().stdin.readSync();
}

/** Everything left on the program's stdin (a pipe or file until its end; a terminal until Ctrl+D). */
export function readStdin(): string {
    let text = '';
    while (true) {
        let chunk = readChunk();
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

const ERRORS: Record<string, string> = {
    ENOENT: 'No such file or directory', EISDIR: 'Is a directory', ENOTDIR: 'Not a directory',
    EEXIST: 'File exists', EACCES: 'Permission denied', EROFS: 'Read-only file system',
    ENOSPC: 'No space left on device', ENOTEMPTY: 'Directory not empty',
};

/**
 * Report a failed file operation on `name` as `prog: name: reason` (exit code 1). Anything that is not a file system
 * error (a signal such as SIGPIPE) is thrown on, so that it ends the program.
 */
export function fileError(program: string, name: string, error: unknown): void {
    fail(program, `${name}: ${errorReason(error)}`);
}

/** Why a file operation failed, in words; throws what is not a file system error. */
export function errorReason(error: unknown): string {
    let code = (error as { code?: string } | undefined)?.code;
    if (code === undefined) throw error;
    return ERRORS[code] ?? (error as Error).message;
}

/** The bytes of the operand `file` (not `-`), or undefined after reporting why it cannot be read. */
export function readBytes(program: string, file: string, cwd: string): Uint8Array | undefined {
    try {
        return fs.readFileSync(resolve(cwd, file)) as Uint8Array;
    } catch (error: unknown) {
        fileError(program, file, error);
        return undefined;
    }
}

/** The text of the operand `file` (`-`: stdin), or undefined after reporting why it cannot be read. */
export function readText(program: string, file: string, cwd: string): string | undefined {
    if (file === '-') return readStdin();
    try {
        return fs.readFileSync(resolve(cwd, file), 'utf8') as string;
    } catch (error: unknown) {
        fileError(program, file, error);
        return undefined;
    }
}

/**
 * Call `visit` with each line of `file` (`-`: stdin) without its newline; `newline` is false for a last line that has
 * none. Stdin is passed on as it arrives, so a filter in a pipe prints while its input is still being written. `visit`
 * returns false to stop reading. Returns false if the file cannot be read (reported, or passed to `failed`).
 */
export function eachLine(program: string, file: string, cwd: string,
    visit: (line: string, newline: boolean) => boolean | void, failed?: (error: unknown) => void): boolean {
    let rest = '';
    let feed = (chunk: string): boolean => {
        let parts = (rest + chunk).split('\n');
        rest = parts.pop()!;
        for (let part of parts) if (visit(part, true) === false) return false;
        return true;
    };
    if (file === '-') {
        while (true) {
            let chunk = readChunk();
            if (chunk === undefined) break;
            if (!feed(chunk)) return true;
        }
    } else {
        let text: string;
        try {
            text = fs.readFileSync(resolve(cwd, file), 'utf8') as string;
        } catch (error: unknown) {
            if (failed !== undefined) failed(error); else fileError(program, file, error);
            return false;
        }
        if (!feed(text)) return true;
    }
    if (rest !== '') visit(rest, false);
    return true;
}

/** A size in bytes as `ls -h` / `df -h` write it: `512`, `1.5K`, `23M` (rounded up). */
export function humanSize(bytes: number): string {
    if (bytes < 1024) return String(bytes);
    let units = ['K', 'M', 'G', 'T'];
    let value = bytes / 1024;
    let unit = 0;
    while (true) {
        let shown = value < 10 ? Math.ceil(value * 10) / 10 : Math.ceil(value);
        // Rounding up may reach the next unit: 1024K is 1.0M.
        if (shown >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
            continue;
        }
        return (shown < 10 ? shown.toFixed(1) : String(shown)) + units[unit];
    }
}

/**
 * For options whose value may be negative (`head -n -2`) and the old form `head -5`: join the value to its option, so
 * the parser does not take it for an option. `short` is the option `-N` stands for.
 */
export function numericArgs(argv: string[], options: string[], short?: string): string[] {
    let out: string[] = [];
    for (let i = 0; i < argv.length; i++) {
        let word = argv[i]!;
        if (word === '--') return out.concat(argv.slice(i));
        let next = argv[i + 1];
        if (options.indexOf(word) >= 0 && next !== undefined && /^-\d+$/.test(next)) {
            out.push(word.startsWith('--') ? `${word}=${next}` : word + next);
            i++;
        } else if (short !== undefined && /^-\d+$/.test(word) && options.indexOf(out[out.length - 1] ?? '') < 0) {
            out.push(short + word.slice(1));
        } else {
            out.push(word);
        }
    }
    return out;
}
