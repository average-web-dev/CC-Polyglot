// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// rm — remove files and directories.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lib/resolve';

export const command = defineCommand({
    name: 'rm',
    description: 'Remove files (and with -r directories with everything in them).',
    options: {
        recursive: { short: 'r', description: 'Remove directories and their contents' },
        force: { short: 'f', description: 'Ignore files that do not exist' },
    },
    positionals: [{ name: 'file', required: true, variadic: true }],
    examples: ['rm old.js', 'rm -r /disk/backup'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    for (let file of args.positionals.file) {
        try {
            fs.rmSync(resolve(cwd, file), { recursive: args.get('recursive'), force: args.get('force') });
        } catch (e: any) {
            console.error(`rm: ${file}: ${e?.message ?? e}`);
            process.exitCode = 1;
        }
    }
}
