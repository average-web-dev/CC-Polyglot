// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// mv — move or rename files and directories.

import fs from 'fs';
import path from 'path';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';

export const command = defineCommand({
    name: 'mv',
    description: 'Move or rename a file or directory; with several sources, move them into the directory given last.',
    positionals: [
        { name: 'source', required: true, variadic: true, description: 'What to move' },
    ],
    examples: ['mv old.js new.js', 'mv a.txt b.txt /disk'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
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
            fs.renameSync(from, to);
        } catch (e: any) {
            console.error(`mv: ${source}: ${e?.message ?? e}`);
            process.exitCode = 1;
        }
    }
}
