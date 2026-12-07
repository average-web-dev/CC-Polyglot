// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// sort — sort the lines of files or stdin (by code points, as in the C locale).

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lib/resolve';
import { eachLine, fileError } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'sort',
    description: 'Print the lines of the files (`-` or none: stdin), all together, in order.',
    options: {
        reverse: { short: 'r', description: 'Largest first' },
        'numeric-sort': { short: 'n', description: 'Compare the numbers the lines start with' },
        unique: { short: 'u', description: 'Of lines that compare equal, print the first only' },
        'ignore-case': { short: 'f', description: 'Compare letters of both cases as equal' },
        'ignore-leading-blanks': { short: 'b', description: 'Skip blanks at the start of the key' },
        key: { type: 'string', short: 'k', multiple: true, placeholder: 'f[,f]', description: 'Sort by field f (to the last field given), e.g. -k2 -k1,1nr' },
        'field-separator': { type: 'string', short: 't', placeholder: 'char', description: 'Fields are separated by char (default: blanks)' },
        stable: { short: 's', description: 'Keep the order of lines with equal keys' },
        check: { short: 'c', description: 'Only check whether the input is sorted' },
        output: { type: 'string', short: 'o', placeholder: 'file', description: 'Write to a file (it may be an input)', complete: 'file' },
    },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['sort names.txt', 'cat f | sort | uniq -c | sort -rn', 'sort -t : -k2 -n scores'],
});

interface Key {
    from: number;
    to: number;
    numeric: boolean;
    reverse: boolean;
    fold: boolean;
    blanks: boolean;
}

function numberOf(text: string): number {
    let match = /^\s*(-?(\d+(\.\d*)?|\.\d+))/.exec(text);
    return match === null ? 0 : Number(match[1]);
}

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let separator = args.get('field-separator');
    if (separator !== undefined && separator.length !== 1) command.fail('the field separator must be one character');
    let flags = {
        numeric: args.get('numeric-sort'), reverse: args.get('reverse'), fold: args.get('ignore-case'),
        blanks: args.get('ignore-leading-blanks'),
    };
    let keys: Key[] = (args.get('key') ?? []).map((spec: string) => {
        let match = /^(\d+)([bfnr]*)(?:,(\d+)([bfnr]*))?$/.exec(spec);
        if (match === null || Number(match[1]) < 1) return command.fail(`invalid key: '${spec}'`);
        // Flags on a key replace the global ones.
        let own = match[2]! + (match[4] ?? '');
        let rule = own === '' ? flags : {
            numeric: own.includes('n'), reverse: own.includes('r'), fold: own.includes('f'), blanks: own.includes('b'),
        };
        return { from: Number(match[1]), to: match[3] === undefined ? Infinity : Number(match[3]), ...rule };
    });
    if (keys.length === 0) keys = [{ from: 1, to: Infinity, ...flags }];

    let keyOf = (line: string, key: Key): string => {
        let text = line;
        if (key.from !== 1 || key.to !== Infinity) {
            let fields = separator !== undefined ? line.split(separator) : line.trim().split(/\s+/);
            text = fields.slice(key.from - 1, key.to === Infinity ? undefined : key.to).join(separator ?? ' ');
        }
        if (key.blanks) text = text.replace(/^\s+/, '');
        return key.fold ? text.toUpperCase() : text;
    };
    let byKeys = (a: string, b: string): number => {
        for (let key of keys) {
            let x = keyOf(a, key), y = keyOf(b, key);
            let order = key.numeric ? numberOf(x) - numberOf(y) : x < y ? -1 : x > y ? 1 : 0;
            if (order !== 0) return key.reverse ? -order : order;
        }
        return 0;
    };
    // As GNU sort: lines with equal keys are ordered by the whole line, unless -s or -u.
    let compare = args.get('stable') || args.get('unique') ? byKeys : (a: string, b: string): number => {
        let order = byKeys(a, b);
        if (order !== 0 || a === b) return order;
        return (a < b ? -1 : 1) * (flags.reverse ? -1 : 1);
    };

    let files: string[] = args.positionals.file;
    let all: string[] = [];
    let failed = false;
    for (let file of files.length === 0 ? ['-'] : files) {
        if (!eachLine('sort', file, cwd, (line) => { all.push(line); })) failed = true;
    }
    if (failed) return;

    if (args.get('check')) {
        for (let i = 1; i < all.length; i++) {
            if (compare(all[i - 1]!, all[i]!) > 0 || args.get('unique') && byKeys(all[i - 1]!, all[i]!) === 0) {
                console.error(`sort: ${files[0] ?? '-'}:${i + 1}: disorder: ${all[i]}`);
                process.exitCode = 1;
                return;
            }
        }
        return;
    }
    all.sort(compare);
    if (args.get('unique')) all = all.filter((line, i) => i === 0 || byKeys(all[i - 1]!, line) !== 0);
    let text = all.length === 0 ? '' : all.join('\n') + '\n';
    let output = args.get('output');
    if (output === undefined) {
        process.stdout.write(text);
        return;
    }
    try {
        fs.writeFileSync(resolve(cwd, output), text);
    } catch (error: unknown) {
        fileError('sort', output, error);
    }
}
