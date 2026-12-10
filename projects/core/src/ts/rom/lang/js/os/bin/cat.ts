// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// cat — print files one after another; without files (or `-`), stdin.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { readStdin } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'cat',
    description: 'Print the files one after another (`-` or none: stdin).',
    options: { number: { short: 'n', description: 'Number the lines' } },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['cat /rom/motd.txt', 'ls | cat -n'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let files: string[] = args.positionals.file;
    let line = 0;
    let print = (text: string) => {
        if (!args.get('number')) { process.stdout.write(text); return; }
        let parts = text.split('\n');
        let last = parts.pop();
        let out = parts.map((part) => `${String(++line).padStart(6)}  ${part}\n`).join('');
        if (last !== undefined && last !== '') out += `${String(++line).padStart(6)}  ${last}`;
        process.stdout.write(out);
    };
    for (let file of files.length === 0 ? ['-'] : files) {
        if (file === '-') { print(readStdin()); continue; }
        try {
            print(fs.readFileSync(resolve(cwd, file), 'utf8') as string);
        } catch (e: unknown) {
            let code = (e as { code?: string }).code;
            // Not a file error: a signal (SIGPIPE while writing) ends the program as it is.
            if (code === undefined) throw e;
            console.error(`cat: ${file}: ${code === 'ENOENT' ? 'No such file or directory' : code === 'EISDIR' ? 'Is a directory' : (e as Error)?.message}`);
            process.exitCode = 1;
        }
    }
}
