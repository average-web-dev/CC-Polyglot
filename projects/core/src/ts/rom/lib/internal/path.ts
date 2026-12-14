// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/path.ts — finding programs on PATH (bash, child_process, programs) and manual pages on
// MANPATH (man).
//
// PATH lists the directories with programs, separated by ':'; it is not require.paths (the module search path), so a
// program found here is never a native or ROM core module of the same name. MANPATH lists the directories with
// manual pages the same way (/rom/man).

import fs from 'fs';
import { resolve } from 'path';

/** The ROM's program directories, in PATH order. */
const ROM_PROGRAM_DIRS = ['/rom/os/bin', '/rom/bin', '/rom/games'];

/** PATH when it is not set (the OS sets it; this is for programs run without it, e.g. from a test init). */
export const DEFAULT_PATH = ROM_PROGRAM_DIRS.join(':');

/** The device kinds with their own program directory (`/rom/bin/<device>`), on PATH only on that device. */
const DEVICE_DIRS: Record<string, string | undefined> = { turtle: '/rom/bin/turtle', command: '/rom/bin/command' };

/** The kinds of computer: what the OS and the service units (`devices`) tell apart. */
export const DEVICE_KINDS = ['standard', 'turtle', 'pocket', 'command'] as const;
export type DeviceKind = typeof DEVICE_KINDS[number];

/**
 * This computer's kind. Native modules are only registered when the hardware is present, so a failed require means
 * "not this kind".
 */
export function deviceKind(): DeviceKind {
    try { require('turtle'); return 'turtle'; } catch {}
    try { require('pocket'); return 'pocket'; } catch {}
    try { require('commands'); return 'command'; } catch {}
    return 'standard';
}

/** The PATH of a computer of kind `device` ('turtle', 'pocket', 'command', 'standard'). */
export function pathFor(device: string): string {
    return [DEVICE_DIRS[device], ...ROM_PROGRAM_DIRS].filter((dir) => dir !== undefined).join(':');
}

/** MANPATH when it is not set (the OS sets it). */
export const DEFAULT_MANPATH = '/rom/man';

/** The directories on `manpath` (default: the calling program's MANPATH). */
export function manDirs(manpath: string | undefined = process.env.MANPATH): string[] {
    return (manpath ?? DEFAULT_MANPATH).split(':').filter((dir) => dir.length > 0);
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
            // A directory is no program (the device directories under /rom/bin).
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
