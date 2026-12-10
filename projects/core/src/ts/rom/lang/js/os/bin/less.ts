// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// less — read files (or stdin) a screen at a time, scrolling both ways.

import { defineCommand } from 'util';
import { page, textRows } from '/rom/lang/js/lib/internal/pager';
import { fail, readText } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'less',
    description: 'Page through files (`-` or none: stdin). Keys: arrows, j k, Space, b, g, G; /pattern, n, N; q quits.',
    options: {
        'line-numbers': { short: 'N', description: 'Number the lines' },
        'quit-if-one-screen': { short: 'F', description: 'Just print what fits on one screen' },
    },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['less /rom/motd.txt', 'ls /rom/lang/js/os/bin | less'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let files: string[] = args.positionals.file;
    if (files.length === 0) {
        if (process.stdin.isTTY) return fail('less', 'missing filename');
        files = ['-'];
    }
    let texts: string[] = [];
    for (let file of files) {
        let text = readText('less', file, cwd);
        if (text === undefined) continue;
        texts.push(texts.length > 0 && !texts[texts.length - 1]!.endsWith('\n') ? '\n' + text : text);
    }
    if (texts.length === 0) return;
    let text = texts.join('');
    // Off a terminal, as cat: the text stays as it is.
    if (!process.stdout.isTTY) {
        process.stdout.write(text);
        return;
    }
    let title = files.length === 1 && files[0] !== '-' ? files[0]! : '';
    page(title, (width) => textRows(text, width, args.get('line-numbers')), { quitIfFits: args.get('quit-if-one-screen') });
}
