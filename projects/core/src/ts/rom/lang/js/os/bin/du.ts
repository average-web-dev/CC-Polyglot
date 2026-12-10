// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// du — the space files and directories take on their drive.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fail, fileError, humanSize } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'du',
    description: 'Print the space each directory takes, with everything in it (default: `.`), in KiB.',
    options: {
        all: { short: 'a', description: 'Print files too, not only directories' },
        summarize: { short: 's', description: 'Only a total for each argument' },
        'max-depth': { type: 'integer', short: 'd', min: 0, placeholder: 'n', description: 'Print directories up to n levels down' },
        total: { short: 'c', description: 'Add a grand total' },
        'human-readable': { short: 'h', description: 'Sizes as 512, 1.5K, 23M' },
        bytes: { short: 'b', description: 'Count the bytes in the files, not the space taken' },
        'one-file-system': { short: 'x', description: 'Skip other drives' },
    },
    positionals: [{ name: 'path', variadic: true, complete: 'file' }],
    examples: ['du -sh /home', 'du -a .'],
});

/** The smallest space a file or directory takes on a drive. */
const MINIMUM_SIZE = 500;

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    if (args.get('summarize') && (args.get('all') || args.get('max-depth') !== undefined)) {
        command.fail('cannot both summarize and show entries');
    }
    let depthLimit = args.get('summarize') ? 0 : args.get('max-depth') ?? Infinity;
    let apparent = args.get('bytes');
    let format = (bytes: number) => args.get('human-readable') ? humanSize(bytes)
        : String(apparent ? bytes : Math.ceil(bytes / 1024));
    let print = (bytes: number, name: string) => console.log(`${format(bytes)}\t${name}`);

    let measure = (path: string, name: string, depth: number, drive: string | null): number => {
        let stat = fs.statSync(path, { throwIfNoEntry: false });
        if (stat === undefined) {
            fail('du', `cannot access '${name}': No such file or directory`);
            return 0;
        }
        if (!stat.isDirectory()) {
            let size = apparent ? stat.size : Math.max(MINIMUM_SIZE, stat.size);
            if (depth === 0 || args.get('all') && depth <= depthLimit) print(size, name);
            return size;
        }
        let total = apparent ? 0 : MINIMUM_SIZE;
        let entries: string[] = [];
        try {
            entries = (fs.readdirSync(path) as string[]).sort();
        } catch (error: unknown) {
            fileError('du', name, error);
        }
        for (let entry of entries) {
            let child = resolve(path, entry);
            let on = fs.existsSync(child) ? fs.getDrive(child) : drive;
            // The devices in /dev take no space.
            if (on === 'dev' || args.get('one-file-system') && on !== drive) continue;
            total += measure(child, name.replace(/\/$/, '') + '/' + entry, depth + 1, drive);
        }
        if (depth <= depthLimit) print(total, name);
        return total;
    };

    let paths: string[] = args.positionals.path;
    let total = 0;
    for (let name of paths.length === 0 ? ['.'] : paths) {
        let path = resolve(cwd, name);
        total += measure(path, name, 0, fs.existsSync(path) ? fs.getDrive(path) : null);
    }
    if (args.get('total')) print(total, 'total');
}
