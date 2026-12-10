// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/vi/complete.ts — what vi's Insert-mode completion offers (#10):
//
//   Ctrl+N / Ctrl+P       the words of the text that start like the word before the cursor, nearest first (after
//                         the cursor for Ctrl+N, before it for Ctrl+P); inside the string of require('…'),
//                         import('…'), import '…' or from '…' the module names instead
//   Ctrl+X Ctrl+F         file names
//
// The editor (./editor.ts) keeps the list and puts the chosen candidate into the text.

import { dirname, join } from 'path';
import type { Position, TextBuffer } from '/rom/lang/js/lib/internal/vi/buffer';

/** What is being completed. */
export type CompletionKind = 'keyword' | 'module' | 'file';

/** How the bottom row names each kind, as vim does. */
export const COMPLETION_NAMES: Record<CompletionKind, string> = {
    keyword: '-- Keyword completion (^N^P)',
    module: '-- Module completion (^N^P)',
    file: '-- File name completion (^F^N^P)',
};

/** Lists a directory: its entries, directories with a '/' after their name; [] if it is no directory. */
export type ListDirectory = (path: string) => string[];

/** Characters of a keyword (vim's 'iskeyword', plus '$' for JavaScript). */
const KEYWORD_CHAR = /[\w$]/;

/** Module files, with the extension a module name leaves out. */
const MODULE_FILE = /^(.*)\.(?:js|mjs|cjs|ts|mts|cts)$/;

/** The text before the cursor: the start of the partial module name inside require('…') and the like, or undefined. */
export function moduleStart(before: string): number | undefined {
    let match = /(?:\brequire\s*\(\s*|\bimport\s*\(\s*|\bfrom\s+|^\s*import\s+)['"]([^'"]*)$/.exec(before);
    return match === null ? undefined : before.length - match[1].length;
}

/** The start of the keyword before column `col` of `text`. */
export function keywordStart(text: string, col: number): number {
    let start = col;
    while (start > 0 && KEYWORD_CHAR.test(text.charAt(start - 1))) start--;
    return start;
}

/** The start of the file name before column `col` of `text`. */
export function fileStart(text: string, col: number): number {
    let start = col;
    while (start > 0 && !/[\s'"`(),;=<>|]/.test(text.charAt(start - 1))) start--;
    return start;
}

/**
 * The words of the text starting with `partial`, other than the one being typed (at `at`): nearest first, going
 * forward from the cursor (wrapping round at the end) or backward.
 */
export function keywordCandidates(buffer: TextBuffer, at: Position, partial: string, forward: boolean): string[] {
    let found: string[] = [];
    let seen = new Set<string>([partial]);
    let take = (words: string[]) => {
        for (let word of words) {
            if (!word.startsWith(partial) || seen.has(word)) continue;
            seen.add(word);
            found.push(word);
        }
    };
    let words = (text: string) => text.match(/[\w$]+/g) ?? [];
    let count = buffer.lineCount;
    let current = buffer.line(at.line);
    let wordEnd = at.col + partial.length;
    while (wordEnd < current.length && KEYWORD_CHAR.test(current.charAt(wordEnd))) wordEnd++;
    let after = words(current.slice(wordEnd));
    let beforeWords = words(current.slice(0, at.col));
    if (forward) {
        take(after);
        for (let i = 1; i < count; i++) take(words(buffer.line((at.line + i) % count)));
        take(beforeWords);
    } else {
        take(beforeWords.reverse());
        for (let i = 1; i < count; i++) take(words(buffer.line((at.line - i + count) % count)).reverse());
        take(after.reverse());
    }
    return found;
}

/**
 * Module names starting with `partial`: a relative one ('./', '../') or a path from the files next to `fileDir`,
 * others from the directories of `modulePaths` ('fs', 'fs/promises', 'term' …; the ROM's internals left out).
 */
export function moduleCandidates(
    partial: string, list: ListDirectory, modulePaths: readonly string[], fileDir: string,
): string[] {
    let slash = partial.lastIndexOf('/');
    let prefix = partial.slice(0, slash + 1);
    let names = new Set<string>();
    let add = (dir: string, top: boolean) => {
        for (let entry of list(dir)) {
            if (top && entry === 'internal/') continue;
            let file = MODULE_FILE.exec(entry);
            let name = entry.endsWith('/') ? entry : file !== null ? file[1] : entry.endsWith('.json') ? entry : undefined;
            if (name !== undefined && (prefix + name).startsWith(partial)) names.add(prefix + name);
        }
    };
    if (partial.startsWith('./') || partial.startsWith('../') || partial.startsWith('/')) {
        add(partial.startsWith('/') ? prefix : join(fileDir, prefix), false);
    } else {
        for (let dir of modulePaths) add(join(dir, prefix), prefix === '');
    }
    return Array.from(names).sort();
}

/** File names starting with `partial`, relative to the working directory (dot files only for a partial '.…'). */
export function fileCandidates(partial: string, list: ListDirectory): string[] {
    let slash = partial.lastIndexOf('/');
    let prefix = partial.slice(0, slash + 1);
    let base = partial.slice(slash + 1);
    let dir = prefix === '' ? '.' : prefix;
    return list(dir)
        .filter((entry) => entry.startsWith(base) && (base.startsWith('.') || !entry.startsWith('.')))
        .map((entry) => prefix + entry)
        .sort();
}

/** The directory of the file being edited, for relative module names ('.' without a file). */
export function directoryOf(path: string | undefined): string {
    return path === undefined ? '.' : dirname(path);
}
