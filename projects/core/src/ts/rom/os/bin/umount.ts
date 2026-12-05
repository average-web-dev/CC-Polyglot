// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// umount — remove the mount of a disk: `umount <drive>` (id, /dev path or side) or `umount <path>` (where the disk
// is mounted). The disk stays in the drive and is mounted again when the disk changes (see `mount`).

import peripheral from 'peripheral';
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';
import { resolve } from '/rom/lib/resolve';

const USAGE = 'Usage: umount <drive | path>';

export function main(args: string[], cwd: string): void {
    if (wantsHelp(args, USAGE)) return;
    if (args.length !== 1) return usageError(USAGE);
    let target = args[0];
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
