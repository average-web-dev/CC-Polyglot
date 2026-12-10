// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// touch — create empty files, or set the modification time of existing ones to now.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fileError } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'touch',
    description: 'Create the files that do not exist yet; set the modification time of the others to now.',
    options: { 'no-create': { short: 'c', description: 'Do not create missing files' } },
    positionals: [{ name: 'file', required: true, variadic: true, complete: 'file' }],
    examples: ['touch notes.txt', 'touch -c /var/log/miner.log'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    for (let file of args.positionals.file as string[]) {
        try {
            let path = resolve(cwd, file);
            let stat = fs.statSync(path, { throwIfNoEntry: false });
            if (stat === undefined) {
                if (!args.get('no-create')) fs.writeFileSync(path, '');
            } else if (!stat.isDirectory()) {
                // There is no utimes: writing the same contents again moves the time.
                fs.writeFileSync(path, fs.readFileSync(path) as Uint8Array);
            }
        } catch (error: unknown) {
            fileError('touch', file, error);
        }
    }
}
