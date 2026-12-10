// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// uniq — report or drop repeated lines that follow each other (sort first to find all).

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { eachLine, fileError } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'uniq',
    description: 'Print the input (`-` or none: stdin) with repeated adjacent lines once.',
    options: {
        count: { short: 'c', description: 'Prefix each line with how often it appeared' },
        repeated: { short: 'd', description: 'Only the lines that are repeated' },
        unique: { short: 'u', description: 'Only the lines that are not repeated' },
        'ignore-case': { short: 'i', description: 'Compare letters of both cases as equal' },
        'skip-fields': { type: 'integer', short: 'f', min: 0, placeholder: 'n', description: 'Do not compare the first n fields' },
        'skip-chars': { type: 'integer', short: 's', min: 0, placeholder: 'n', description: 'Do not compare the first n characters' },
    },
    positionals: [
        { name: 'input', complete: 'file' },
        { name: 'output', complete: 'file' },
    ],
    examples: ['sort names.txt | uniq -c', 'uniq -d log'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let fields = args.get('skip-fields') ?? 0;
    let chars = args.get('skip-chars') ?? 0;
    let keyOf = (line: string) => {
        let key = line;
        for (let i = 0; i < fields; i++) key = key.replace(/^\s*\S+/, '');
        key = key.slice(chars);
        return args.get('ignore-case') ? key.toUpperCase() : key;
    };

    let output: string | undefined = args.positionals.output;
    let collected = '';
    let emit = (line: string, times: number) => {
        if (args.get('repeated') && times < 2 || args.get('unique') && times > 1) return;
        let text = (args.get('count') ? `${String(times).padStart(7)} ` : '') + line + '\n';
        if (output === undefined) process.stdout.write(text); else collected += text;
    };

    let previous: string | undefined;
    let previousKey = '';
    let times = 0;
    let ok = eachLine('uniq', args.positionals.input ?? '-', cwd, (line) => {
        let key = keyOf(line);
        if (previous !== undefined && key === previousKey) {
            times++;
            return;
        }
        if (previous !== undefined) emit(previous, times);
        previous = line;
        previousKey = key;
        times = 1;
    });
    if (!ok) return;
    if (previous !== undefined) emit(previous, times);
    if (output === undefined) return;
    try {
        fs.writeFileSync(resolve(cwd, output), collected);
    } catch (error: unknown) {
        fileError('uniq', output, error);
    }
}
