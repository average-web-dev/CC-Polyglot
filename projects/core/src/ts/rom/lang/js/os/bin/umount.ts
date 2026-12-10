// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// umount — remove the mount of a disk: `umount <drive>` (id, /dev path or side) or `umount <path>` (where the disk
// is mounted). The disk stays in the drive and is mounted again when the disk changes (see `mount`).

import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';
import { resolve } from '/rom/lang/js/lib/resolve';

export const command = defineCommand({
    name: 'umount',
    description: 'Remove the mount of a disk (it stays in the drive; `mount` mounts it again).',
    positionals: [{ name: 'target', required: true, description: 'A drive (id, /dev path, side) or the mount\'s path',
        complete: 'device' }],
    examples: ['umount /disk', 'umount /dev/drive0'],
});

export function main(argv: string[], cwd: string): void {
    let target = command.parse(argv).positionals.target;
    let drive: string | undefined;
    if (peripheral.hasType(target, 'drive')) {
        drive = target;
    } else {
        let path = resolve(cwd, target).replace(/^\/+|\/+$/g, '');
        // A plain loop: device calls block and cannot run inside Array.prototype.find.
        for (let candidate of peripheral.find('drive')) {
            if (candidate.getMountPath() === path) {
                drive = candidate.id;
                break;
            }
        }
    }
    if (drive === undefined) return fail('umount', `${target}: Not a drive or a mount point`);
    if (!peripheral.call(drive, 'unmount')) return fail('umount', `${target}: Not mounted`);
}
