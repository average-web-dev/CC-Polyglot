// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// more — print files (or stdin) a screenful at a time.

import { defineCommand } from 'util';
import { more } from '/rom/lang/js/lib/internal/pager';
import { fail, readText } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'more',
    description: 'Print files (`-` or none: stdin) a screenful at a time. Space: next screen, Enter: next line, q quits.',
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['more /rom/motd.txt', 'ls /rom/lang/js/os/bin | more'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let files: string[] = args.positionals.file;
    if (files.length === 0) {
        if (process.stdin.isTTY) return fail('more', 'missing filename');
        files = ['-'];
    }
    let text = '';
    for (let file of files) {
        let part = readText('more', file, cwd);
        if (part !== undefined) text += (text === '' || text.endsWith('\n') ? '' : '\n') + part;
    }
    if (text !== '') more(text);
}
