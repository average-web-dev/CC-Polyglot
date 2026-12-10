// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// drive [path] — the drive a path is on: hdd (the computer's own), rom, or the mount of a disk.

import fs from 'fs';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'drive',
    description: 'Print the drive a path is on: hdd (the computer\'s own), rom, or a disk\'s mount.',
    positionals: [{ name: 'path', description: 'Default: the working directory' }],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let given = args.positionals.path;
    let path = resolve(cwd, given ?? '.');
    let drive = fs.existsSync(path) ? fs.getDrive(path) : null;
    if (drive == null) {
        fail('drive', `${given ?? cwd}: No such file or directory`);
        return;
    }
    console.log(drive);
}
