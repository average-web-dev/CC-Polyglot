// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// mkdir — create directories.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';

export const command = defineCommand({
    name: 'mkdir',
    description: 'Create directories.',
    options: {
        parents: { short: 'p', description: 'Create missing parent directories too; no error if it exists' },
    },
    positionals: [{ name: 'directory', required: true, variadic: true, complete: 'directory' }],
    examples: ['mkdir projects', 'mkdir -p /disk/a/b/c'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    for (let dir of args.positionals.directory) {
        try {
            fs.mkdirSync(resolve(cwd, dir), { recursive: args.get('parents') });
        } catch (e: any) {
            console.error(`mkdir: ${dir}: ${e?.message ?? e}`);
            process.exitCode = 1;
        }
    }
}
