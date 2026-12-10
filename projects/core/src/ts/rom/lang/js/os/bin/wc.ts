// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// wc — count lines, words, characters and bytes.

import { defineCommand } from 'util';
import { readBytes, readStdin } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'wc',
    description: 'Count the lines, words and bytes of files (`-` or none: stdin).',
    options: {
        lines: { short: 'l', description: 'Count the lines (newlines)' },
        words: { short: 'w', description: 'Count the words' },
        chars: { short: 'm', description: 'Count the characters' },
        bytes: { short: 'c', description: 'Count the bytes' },
        'max-line-length': { short: 'L', description: 'The length of the longest line' },
    },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['wc /rom/motd.txt', 'ls | wc -l'],
});

const COLUMNS = ['lines', 'words', 'chars', 'bytes', 'max-line-length'] as const;
type Counts = Record<typeof COLUMNS[number], number>;

/** The columns a line takes: one per character, a tab up to the next multiple of 8. */
function widthOf(line: string): number {
    let width = 0;
    for (let c of line) width += c === '\t' ? 8 - (width % 8) : c === '\r' ? 0 : 1;
    return width;
}

function count(text: string, bytes: number): Counts {
    let parts = text.split('\n');
    let characters = text.length;
    let surrogates = text.match(/[\ud800-\udbff][\udc00-\udfff]/g);
    if (surrogates !== null) characters -= surrogates.length;
    return {
        lines: parts.length - 1,
        words: (text.match(/\S+/g) ?? []).length,
        chars: characters,
        bytes,
        'max-line-length': parts.reduce((max, line) => Math.max(max, widthOf(line)), 0),
    };
}

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let chosen = COLUMNS.filter((column) => args.get(column));
    if (chosen.length === 0) chosen = ['lines', 'words', 'bytes'];
    let files: string[] = args.positionals.file;
    let results: { name: string | undefined; counts: Counts }[] = [];
    for (let file of files.length === 0 ? [undefined] : files) {
        if (file === undefined || file === '-') {
            let text = readStdin();
            results.push({ name: file, counts: count(text, new TextEncoder().encode(text).length) });
        } else {
            let data = readBytes('wc', file, cwd);
            if (data !== undefined) results.push({ name: file, counts: count(new TextDecoder().decode(data), data.length) });
        }
    }
    if (files.length > 1) {
        let total = count('', 0);
        for (let { counts } of results) {
            for (let column of COLUMNS) {
                total[column] = column === 'max-line-length' ? Math.max(total[column], counts[column]) : total[column] + counts[column];
            }
        }
        results.push({ name: 'total', counts: total });
    }
    // As GNU wc: one number alone is not padded; columns are as wide as the largest number (at least 7 for stdin).
    let width = 1;
    if (chosen.length > 1 || results.length > 1) {
        for (let { counts } of results) for (let column of chosen) width = Math.max(width, String(counts[column]).length);
        if (files.length === 0 || files.indexOf('-') >= 0) width = Math.max(width, 7);
    }
    for (let { name, counts } of results) {
        let numbers = chosen.map((column) => String(counts[column]).padStart(width)).join(' ');
        console.log(name === undefined ? numbers : `${numbers} ${name}`);
    }
}
