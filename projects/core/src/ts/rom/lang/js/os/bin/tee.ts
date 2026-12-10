// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tee — copy stdin to stdout and to files.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fileError, readChunk } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'tee',
    description: 'Copy stdin to stdout and into each file, as it arrives.',
    options: {
        append: { short: 'a', description: 'Append to the files instead of replacing them' },
        'ignore-interrupts': { short: 'i', description: 'Ignore Ctrl+C (SIGINT)' },
    },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['echo x | tee f', 'ls | tee -a listing.txt | wc -l'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    if (args.get('ignore-interrupts')) process.on('SIGINT', () => { /* keep copying */ });
    let files: { name: string; path: string }[] = [];
    for (let name of args.positionals.file as string[]) {
        let path = resolve(cwd, name);
        try {
            if (args.get('append')) fs.appendFileSync(path, ''); else fs.writeFileSync(path, '');
            files.push({ name, path });
        } catch (error: unknown) {
            fileError('tee', name, error);
        }
    }
    while (true) {
        let chunk = readChunk();
        if (chunk === undefined) return;
        for (let file of files.slice()) {
            try {
                fs.appendFileSync(file.path, chunk);
            } catch (error: unknown) {
                fileError('tee', file.name, error);
                files.splice(files.indexOf(file), 1);
            }
        }
        process.stdout.write(chunk);
    }
}
