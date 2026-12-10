// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// df — the space on the file systems: the computer's drive, the ROM and the mounted disks.

import fs from 'fs';
import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fail, humanSize } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'df',
    description: 'Print the size and free space of the file systems (or of those the files are on), in KiB.',
    options: { 'human-readable': { short: 'h', description: 'Sizes as 512, 1.5K, 23M' } },
    positionals: [{ name: 'file', variadic: true, complete: 'file' }],
    examples: ['df -h', 'df /mnt/disk'],
});

interface Mounted {
    drive: string;
    path: string;
}

function parentOf(path: string): string {
    return path.slice(0, path.lastIndexOf('/')) || '/';
}

/** The mount points: where the drive changes in the root and /mnt, and where the disk drives mounted their disks. */
function mounts(): Mounted[] {
    let candidates = new Set<string>(['/']);
    for (let dir of ['/', '/mnt']) {
        if (!fs.existsSync(dir)) continue;
        for (let entry of fs.readdirSync(dir, { withFileTypes: true })) {
            if (entry.isDirectory()) candidates.add(resolve(dir, entry.name));
        }
    }
    let disks = new Set<string>();
    for (let drive of peripheral.find('drive')) {
        let path = drive.getMountPath();
        if (path != null) disks.add(resolve('/', path));
    }
    for (let path of disks) candidates.add(path);

    let found: Mounted[] = [];
    for (let path of candidates) {
        let drive = fs.getDrive(path);
        if (drive == null) continue;
        if (path !== '/' && !disks.has(path) && drive === fs.getDrive(parentOf(path))) continue;
        // /dev holds the devices, not files.
        if (drive !== 'dev') found.push({ drive, path });
    }
    return found.sort((a, b) => (a.path < b.path ? -1 : 1));
}

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let all = mounts();
    let selected = all;
    let files: string[] = args.positionals.file;
    if (files.length > 0) {
        selected = [];
        for (let file of files) {
            let path = resolve(cwd, file);
            if (!fs.existsSync(path)) {
                fail('df', `${file}: No such file or directory`);
                continue;
            }
            // The mount point that is the longest prefix of the path.
            let best = all.filter((m) => m.path === '/' || path === m.path || path.startsWith(m.path + '/'))
                .sort((a, b) => b.path.length - a.path.length)[0];
            if (best !== undefined) selected.push(best);
        }
        if (selected.length === 0) return;
    }

    let human = args.get('human-readable');
    let size = (bytes: number) => (human ? humanSize(bytes) : String(Math.ceil(bytes / 1024)));
    let rows = [['Filesystem', human ? 'Size' : '1K-blocks', 'Used', 'Avail', 'Use%', 'Mounted on']];
    for (let { drive, path } of selected) {
        // Read-only drives have no capacity.
        let capacity = fs.getCapacity(path);
        let free = fs.getFreeSpace(path);
        if (capacity == null || free === 'unlimited') {
            rows.push([drive, '-', '-', '-', '-', path]);
        } else {
            let used = Math.max(0, capacity - free);
            rows.push([drive, size(capacity), size(used), size(free), `${capacity === 0 ? 100 : Math.ceil(used * 100 / capacity)}%`, path]);
        }
    }
    let widths = rows[0]!.map((_, column) => Math.max(...rows.map((row) => row[column]!.length)));
    for (let row of rows) {
        console.log(row.map((cell, column) => column === 0 ? cell.padEnd(widths[column]!)
            : column === row.length - 1 ? cell : cell.padStart(widths[column]!)).join(' '));
    }
}
