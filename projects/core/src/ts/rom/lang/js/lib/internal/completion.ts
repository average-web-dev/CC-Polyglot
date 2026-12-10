// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/completion.ts — the built-in completion kinds of util.defineCommand (`complete: 'file'`, …):
//
//   file       files and directories (directories with a trailing '/'), relative to the working directory
//   directory  directories only
//   program    programs on PATH, or files when the word is a path
//   device     device ids and their /dev names
//
// Candidates are whole words (`dir/file`), names starting with a dot only when the word does or `showHidden` is set.

import fs from 'fs';
import { programNames } from '/rom/lang/js/lib/internal/path';
import { Dir } from '/rom/lang/js/lib/internal/constants';

export interface CompletionContext {
    cwd: string;
    words: string[];
    showHidden?: boolean;
}

function absolute(cwd: string, path: string): string {
    if (path.startsWith('/')) return path;
    return cwd.replace(/\/$/, '') + '/' + path;
}

/** Paths starting with `partial`; `filter` picks the entries. */
export function completePath(partial: string, ctx: CompletionContext, directoriesOnly = false): string[] {
    let slash = partial.lastIndexOf('/');
    let dirPart = slash >= 0 ? partial.slice(0, slash + 1) : '';
    let base = slash >= 0 ? partial.slice(slash + 1) : partial;
    let entries: FsDirent[];
    try {
        entries = fs.readdirSync(absolute(ctx.cwd, dirPart === '' ? '.' : dirPart), { withFileTypes: true });
    } catch {
        return [];
    }
    let out: string[] = [];
    for (let entry of entries) {
        if (!entry.name.startsWith(base)) continue;
        if (entry.name.startsWith('.') && !base.startsWith('.') && !ctx.showHidden) continue;
        let isDir = entry.isDirectory();
        if (directoriesOnly && !isDir) continue;
        out.push(dirPart + entry.name + (isDir ? '/' : ''));
    }
    return out.sort();
}

function completeDevice(partial: string): string[] {
    let out: string[] = [];
    let peripheral = require('peripheral') as PeripheralModule;
    for (let id of peripheral.getNames()) out.push(id);
    try {
        for (let entry of fs.readdirSync(Dir.DEV, { withFileTypes: true })) {
            if (entry.isCharacterDevice()) out.push(`${Dir.DEV}/${entry.name}`);
        }
    } catch {
        // No /dev without the OS.
    }
    return out.filter((name) => name.startsWith(partial)).sort();
}

/** The candidates of a built-in kind. */
export function completeKind(kind: string, partial: string, ctx: CompletionContext): string[] {
    switch (kind) {
        case 'file': return completePath(partial, ctx);
        case 'directory': return completePath(partial, ctx, true);
        case 'program':
            if (partial.includes('/')) return completePath(partial, ctx);
            return programNames().filter((name) => name.startsWith(partial));
        case 'device': return completeDevice(partial);
        default: return [];
    }
}
