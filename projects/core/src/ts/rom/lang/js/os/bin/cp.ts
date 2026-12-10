// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// cp — copy files and directories.

import fs from 'fs';
import path from 'path';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { shortAliases } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'cp',
    description: 'Copy a file (or with -r a directory); with several sources, copy them into the directory given last.',
    options: {
        recursive: { short: 'r', description: 'Copy directories and everything in them (also -R)' },
    },
    positionals: [
        { name: 'source', required: true, variadic: true, description: 'What to copy' },
    ],
    examples: ['cp startup.js startup.bak', 'cp -r /rom/lang/js/games /disk'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(shortAliases(argv, { R: 'r' }));
    let operands: string[] = args.positionals.source;
    if (operands.length < 2) command.fail(`missing destination after '${operands[0]}'`);
    let target = operands[operands.length - 1]!;
    let sources = operands.slice(0, -1);
    let into = fs.existsSync(resolve(cwd, target)) && fs.statSync(resolve(cwd, target)).isDirectory();
    if (sources.length > 1 && !into) command.fail(`target '${target}' is not a directory`);
    for (let source of sources) {
        let from = resolve(cwd, source);
        let to = into ? resolve(cwd, path.join(target, path.basename(from))) : resolve(cwd, target);
        try {
            if (!args.get('recursive') && fs.existsSync(from) && fs.statSync(from).isDirectory()) {
                throw new Error('is a directory (use -r)');
            }
            fs.cpSync(from, to, { recursive: args.get('recursive') });
        } catch (e: any) {
            console.error(`cp: ${source}: ${e?.message ?? e}`);
            process.exitCode = 1;
        }
    }
}
