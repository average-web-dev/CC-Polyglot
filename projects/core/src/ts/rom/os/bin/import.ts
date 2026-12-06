// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/os/bin/import.ts — wait for files dropped onto the computer's screen and save them in the working directory.

import fs from 'fs';
import path from 'path';
import system from 'system';
import loop from 'internal/loop';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'import',
    description: 'Wait until files are dropped onto the computer\'s screen (from your own computer) and save them in '
        + 'the working directory. Ctrl+C stops waiting.',
    options: {
        force: { short: 'f', description: 'Overwrite files that exist' },
    },
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let force = args.get('force');
    console.log('Waiting for files to be dropped onto the screen…');
    // An event listener alone does not keep a program alive.
    let keepAlive = loop.handle();
    system.once('file_transfer', (transfer) => {
        loop.handleClose(keepAlive);
        let status = 0;
        for (let file of transfer.getFiles()) {
            let name = path.basename(file.getName());
            let target = path.join(process.cwd(), name);
            try {
                if (fs.existsSync(target) && !force) {
                    console.error(`import: ${name}: file exists (use -f to overwrite)`);
                    status = 1;
                    continue;
                }
                let contents = file.readAll();
                fs.writeFileSync(target, contents ?? new Uint8Array(0));
                console.log(`Imported ${name}`);
            } catch (error: any) {
                console.error(`import: ${name}: ${error?.message ?? error}`);
                status = 1;
            } finally {
                file.close();
            }
        }
        process.exitCode = status;
    });
}
