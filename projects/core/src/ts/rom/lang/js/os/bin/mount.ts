// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// mount — where the disks in the disk drives are mounted (a drive by id, /dev path or side):
//
//   mount                      list the drives with a disk and where it is mounted
//   mount <drive> <path>       mount the drive's disks at <path> (now, and the disks inserted later)
//   mount <drive> --default    back to the default place (/mnt/disk, /mnt/disk2, …)

import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { resolve } from '/rom/lang/js/lib/resolve';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'mount',
    description: 'Without arguments: list the drives with a disk and where it is mounted. With a drive: mount its disks '
        + 'at a path (now and the disks inserted later), or with --default at the default place (/mnt/disk, …).',
    options: {
        default: { description: 'Back to the default place' },
    },
    positionals: [
        { name: 'drive', description: 'A disk drive: id, /dev path or side', complete: 'device' },
        { name: 'path', complete: 'directory' },
    ],
    examples: ['mount', 'mount left /floppy', 'mount left --default'],
});

export function main(argv: string[], cwd: string): void {
    let args = command.parse(argv);
    let { drive, path } = args.positionals;
    if (drive === undefined) {
        if (args.get('default')) command.fail('--default needs a drive');
        return list();
    }
    if ((path === undefined) === !args.get('default')) command.fail('give a path or --default');
    if (!peripheral.hasType(drive, 'drive')) return fail('mount', `${drive}: No disk drive`);
    let mounted: string | null;
    try {
        mounted = peripheral.call(drive, 'setMountPath', path === undefined ? undefined : resolve(cwd, path)) as
            string | null;
    } catch (error: any) {
        return fail('mount', `${error?.message ?? error}`);
    }
    if (mounted == null) console.log(`No disk in ${drive}; its disks will be mounted there`);
}

function list(): void {
    // Every drive, on a side or behind a wired modem.
    let any = false;
    for (let drive of peripheral.find('drive')) {
        let path = drive.getMountPath();
        if (path == null) continue;
        any = true;
        let label = drive.getDiskLabel();
        console.log(`${drive.id} on /${path}` + (label != null ? ` (${label})` : ''));
    }
    if (!any) console.log('No disks mounted');
}
