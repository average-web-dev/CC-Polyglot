// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// ls — list directories. On a terminal in columns (directories in lime), otherwise one name per line.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { Term, ColorIndex } from '/rom/lang/js/lib/term';

export const command = defineCommand({
    name: 'ls',
    description: 'List the files of directories (default: the working directory); directories end with a /.',
    options: {
        all: { short: 'a', description: 'Show names starting with a dot' },
        long: { short: 'l', description: 'One per line with type and size' },
        'one-per-line': { short: '1', description: 'One name per line' },
    },
    positionals: [{ name: 'path', variadic: true, complete: 'file' }],
    examples: ['ls /rom', 'ls -la', 'ls | grep bin'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let paths: string[] = args.positionals.path;
    if (paths.length === 0) paths = ['.'];
    paths.forEach((name, index) => {
        let path = resolve(cwd, name);
        let stat = fs.statSync(path, { throwIfNoEntry: false });
        if (stat === undefined) {
            console.error(`ls: cannot access '${name}': No such file or directory`);
            process.exitCode = 1;
            return;
        }
        if (paths.length > 1 && stat.isDirectory()) console.log(`${index > 0 ? '\n' : ''}${name}:`);
        let entries = stat.isDirectory()
            ? fs.readdirSync(path, { withFileTypes: true })
                .filter((entry) => args.get('all') || !entry.name.startsWith('.'))
                .sort((a, b) => (a.name < b.name ? -1 : a.name > b.name ? 1 : 0))
                .map((entry) => ({ name: entry.name, dir: entry.isDirectory(), path: path.replace(/\/$/, '') + '/' + entry.name }))
            : [{ name, dir: false, path }];
        if (args.get('long')) {
            for (let entry of entries) {
                let size = entry.dir ? 0 : fs.statSync(entry.path).size;
                console.log(`${entry.dir ? 'd' : '-'} ${String(size).padStart(8)} ${entry.name}${entry.dir ? '/' : ''}`);
            }
        } else if (process.stdout.isTTY && !args.get('one-per-line')) {
            // On a terminal: in columns, the directories first, in lime (ignored on monochrome terminals).
            new Term().tabulate(ColorIndex.LIME, entries.filter((e) => e.dir).map((e) => e.name + '/'),
                ColorIndex.WHITE, entries.filter((e) => !e.dir).map((e) => e.name));
        } else {
            for (let entry of entries) console.log(entry.name + (entry.dir ? '/' : ''));
        }
    });
}
