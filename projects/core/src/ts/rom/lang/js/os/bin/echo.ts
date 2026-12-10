// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/os/bin/echo.ts — print the arguments separated by spaces. The shell has expanded $VARS, globs and quotes.
//
// As in bash, only leading -n / -e / -E (and combinations like -ne) are options; anything else is printed, so echo
// parses its arguments itself (`command` is its metadata for the help and completion).

import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'echo',
    description: 'Print the arguments, separated by spaces, and a newline.',
    options: {
        n: { short: 'n', description: 'No newline at the end' },
        e: { short: 'e', description: 'Interpret backslash escapes: \\n \\t \\\\ \\e \\xHH, \\c (stop)' },
        E: { short: 'E', description: 'Do not interpret backslash escapes (the default)' },
    },
    positionals: [{ name: 'text', variadic: true }],
    examples: ['echo Hello, world', 'echo -n "no newline"', 'echo -e "a\\tb"'],
});

const ESCAPES: Record<string, string> = { n: '\n', t: '\t', r: '\r', a: '\x07', b: '\b', f: '\f', v: '\v', e: '\x1b', '\\': '\\' };

/** Backslash escapes; `stop` is set when \c ends the output. */
function unescape(text: string, state: { stop: boolean }): string {
    let out = '';
    for (let i = 0; i < text.length; i++) {
        let c = text[i]!;
        if (c !== '\\' || i + 1 >= text.length) { out += c; continue; }
        let next = text[++i]!;
        if (next === 'c') { state.stop = true; return out; }
        if (next === 'x' && /^[0-9a-fA-F]{1,2}/.test(text.slice(i + 1))) {
            let hex = /^[0-9a-fA-F]{1,2}/.exec(text.slice(i + 1))![0];
            out += String.fromCharCode(parseInt(hex, 16));
            i += hex.length;
        } else if (next === '0') {
            let octal = /^[0-7]{0,3}/.exec(text.slice(i + 1))![0];
            out += String.fromCharCode(parseInt(octal || '0', 8));
            i += octal.length;
        } else {
            out += ESCAPES[next] ?? '\\' + next;
        }
    }
    return out;
}

export function main(argv: string[]): void {
    let newline = true, escapes = false;
    let i = 0;
    for (; i < argv.length && /^-[neE]+$/.test(argv[i]!); i++) {
        for (let flag of argv[i]!.slice(1)) {
            if (flag === 'n') newline = false;
            else escapes = flag === 'e';
        }
    }
    let text = argv.slice(i).join(' ');
    let state = { stop: false };
    if (escapes) text = unescape(text, state);
    process.stdout.write(text + (newline && !state.stop ? '\n' : ''));
}
