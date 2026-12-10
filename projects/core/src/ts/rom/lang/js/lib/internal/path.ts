// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/path.ts — finding programs on PATH (bash, child_process, programs) and manual pages on
// MANPATH (man).
//
// PATH lists the directories with programs, separated by ':'; it is not require.paths (the module search path), so a
// program found here is never a native or ROM core module of the same name. MANPATH lists the directories with
// manual pages the same way: language-free pages (/rom/man), then the main language's (/rom/lang/js/man).

import fs from 'fs';
import { resolve } from 'path';

/** The ROM's program directories, in PATH order. */
const ROM_PROGRAM_DIRS = ['/rom/lang/js/os/bin', '/rom/lang/js/bin', '/rom/lang/js/games'];

/** PATH when it is not set (the OS sets it; this is for programs run without it, e.g. from the bios). */
export const DEFAULT_PATH = ROM_PROGRAM_DIRS.join(':');

/** The device kinds with their own program directory (`/rom/lang/js/bin/<device>`), on PATH only on that device. */
const DEVICE_DIRS: Record<string, string | undefined> = { turtle: '/rom/lang/js/bin/turtle', command: '/rom/lang/js/bin/command' };

/** The PATH of a computer of kind `device` ('turtle', 'pocket', 'command', 'standard'). */
export function pathFor(device: string): string {
    return [DEVICE_DIRS[device], ...ROM_PROGRAM_DIRS].filter((dir) => dir !== undefined).join(':');
}

/** The language whose OS runs: its modules' pages are the ones man shows. */
export const MAIN_LANGUAGE = 'js';

/** The ROM's manual directories, in MANPATH order. */
const ROM_MAN_DIRS = ['/rom/man', `/rom/lang/${MAIN_LANGUAGE}/man`];

/** MANPATH when it is not set (the OS sets it). */
export const DEFAULT_MANPATH = ROM_MAN_DIRS.join(':');

/** The directories on `manpath` (default: the calling program's MANPATH). */
export function manDirs(manpath: string | undefined = process.env.MANPATH): string[] {
    return (manpath ?? DEFAULT_MANPATH).split(':').filter((dir) => dir.length > 0);
}

/** The language of a ROM file or directory (`/rom/lang/<id>/…` → `<id>`), or undefined outside a language's part. */
export function languageOf(path: string): string | undefined {
    let match = /^\/rom\/lang\/([^/]+)(\/|$)/.exec(resolve('/', path));
    return match === null ? undefined : match[1];
}

/** The manual directory of language `id`. */
export function manDirOf(id: string): string {
    return `/rom/lang/${id}/man`;
}

/** The directories on `path` (default: the calling program's PATH). */
export function programDirs(path: string | undefined = process.env.PATH): string[] {
    return (path ?? DEFAULT_PATH).split(':').filter((dir) => dir.length > 0);
}

/**
 * The absolute path of program `name` (`<dir>/<name>.js` or `<dir>/<name>`) in the first directory of PATH that has
 * it. A relative directory on PATH counts from `cwd`.
 */
export function findProgram(name: string, path?: string, cwd: string = process.cwd()): string | undefined {
    for (let dir of programDirs(path ?? process.env.PATH)) {
        // Always absolute: ROM code requires the result, and a bare id like `internal/loop` would be a native module.
        let base = resolve(cwd, dir, name);
        for (let file of [base + '.js', base]) {
            if (fs.existsSync(file) && !fs.statSync(file).isDirectory()) return base;
        }
    }
    return undefined;
}

/** The names of the programs on PATH (without `.js`), sorted. */
export function programNames(): string[] {
    let names = new Set<string>();
    for (let dir of programDirs()) {
        let entries: string[];
        try { entries = fs.readdirSync(dir); } catch { continue; }
        for (let entry of entries) {
            // A directory is no program (the device directories under /rom/lang/js/bin).
            if (entry.startsWith('.') || fs.statSync(dir.replace(/\/+$/, '') + '/' + entry).isDirectory()) continue;
            names.add(entry.replace(/\.js$/, ''));
        }
    }
    return [...names].sort();
}

function notFound(program: string): Error {
    let err = new Error(`spawn ${program} ENOENT`);
    (err as any).code = 'ENOENT';
    (err as any).syscall = 'spawn ' + program;
    (err as any).path = program;
    return err;
}

/**
 * Resolve a program like the shell does: a path against the working directory `cwd`, a bare name on PATH (never a
 * module of the same name: PATH is not require.paths). Throws ENOENT (`spawn <program> ENOENT`) if there is none.
 */
export function resolveProgram(program: string, cwd: string, path?: string): string {
    // As in bash: a name with a slash is a path (relative to cwd), only a bare name is looked up on PATH.
    let isPath = program.includes('/');
    let target = program;
    if (!isPath) {
        let found = findProgram(program, path, cwd);
        if (found === undefined) throw notFound(program);
        target = found;
    } else {
        let raw = (program.startsWith('/') ? '' : cwd.replace(/\/$/, '') + '/') + program;
        let out: string[] = [];
        for (let seg of raw.split('/')) {
            if (seg === '' || seg === '.') continue;
            if (seg === '..') out.pop(); else out.push(seg);
        }
        target = '/' + out.join('/');
    }
    try {
        return require.resolve(target);
    } catch {
        throw notFound(program);
    }
}
