// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// sort — sort the lines of files or stdin (by their character codes, as in the C locale).

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { eachLine, fileError } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'sort',
    description: 'Print the lines of the files (`-` or none: stdin), all together, in order.',
    options: {
        reverse: { short: 'r', description: 'Largest first' },
        'numeric-sort': { short: 'n', description: 'Compare the numbers the lines start with' },
        unique: { short: 'u', description: 'Of lines that compare equal, print the first only' },
        'ignore-case': { short: 'f', description: 'Compare letters of both cases as equal' },
        'ignore-leading-blanks': { short: 'b', description: 'Skip blanks at the start of the key' },
        key: { type: 'string', short: 'k', multiple: true, placeholder: 'f[.c][,f[.c]]', description: 'Sort from field f (character c) to the end given, e.g. -k2 -k1,1nr' },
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
    fromChar: number;
    /** Infinity: to the end of the line; a `toChar` of 0: to the end of the field. */
    to: number;
    toChar: number;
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
        let match = /^(\d+)(?:\.(\d+))?([bfnr]*)(?:,(\d+)(?:\.(\d+))?([bfnr]*))?$/.exec(spec);
        if (match === null || Number(match[1]) < 1 || match[2] === '0') return command.fail(`invalid key: '${spec}'`);
        // Flags on a key replace the global ones.
        let own = match[3]! + (match[6] ?? '');
        let rule = own === '' ? flags : {
            numeric: own.includes('n'), reverse: own.includes('r'), fold: own.includes('f'), blanks: own.includes('b'),
        };
        return {
            from: Number(match[1]), fromChar: Number(match[2] ?? 1),
            to: match[4] === undefined ? Infinity : Number(match[4]), toChar: Number(match[5] ?? 0), ...rule,
        };
    });
    if (keys.length === 0) keys = [{ from: 1, fromChar: 1, to: Infinity, toChar: 0, ...flags }];

    /** Where each field starts and ends. Without -t a field includes the blanks before it. */
    let fieldsOf = (line: string): { start: number; end: number }[] => {
        let fields: { start: number; end: number }[] = [];
        if (separator !== undefined) {
            let start = 0;
            for (let part of line.split(separator)) {
                fields.push({ start, end: start + part.length });
                start += part.length + 1;
            }
        } else {
            let pattern = /[ \t]*[^ \t]+|[ \t]+$/g;
            let match: RegExpExecArray | null;
            while ((match = pattern.exec(line)) !== null) fields.push({ start: match.index, end: pattern.lastIndex });
        }
        return fields;
    };
    let keyOf = (line: string, key: Key): string => {
        let start = 0;
        let end = line.length;
        let skip = (at: number) => key.blanks ? at + /^[ \t]*/.exec(line.slice(at))![0].length : at;
        if (key.from !== 1 || key.fromChar !== 1 || key.to !== Infinity) {
            let fields = fieldsOf(line);
            let first = fields[key.from - 1];
            start = first === undefined ? line.length : skip(first.start) + key.fromChar - 1;
            let last = fields[key.to - 1];
            if (last !== undefined) end = key.toChar === 0 ? last.end : skip(last.start) + key.toChar;
        } else {
            start = skip(0);
        }
        let text = line.slice(start, Math.max(start, end));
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
