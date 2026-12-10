// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// eject — eject the disk from a disk drive (a drive by id, /dev path or side; no argument: the only drive, or the
// only one that holds a disk).

import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

export const command = defineCommand({
    name: 'eject',
    description: 'Eject the disk from a disk drive. Without a drive: the only drive, or the only one holding a disk.',
    positionals: [{ name: 'drive', description: 'Id, /dev path or side', complete: 'device' }],
    examples: ['eject', 'eject left'],
});

export function main(argv: string[]): void {
    let drive = command.parse(argv).positionals.drive;
    if (drive === undefined) {
        let drives = peripheral.find('drive');
        // Plain loops: device calls block and cannot run inside Array.prototype callbacks.
        let loaded = [];
        for (let candidate of drives) if (candidate.isDiskPresent()) loaded.push(candidate);
        let candidates = drives.length === 1 ? drives : loaded;
        if (drives.length === 0) return fail('eject', 'no disk drive');
        if (candidates.length !== 1) {
            let names = (loaded.length > 0 ? loaded : drives).map((candidate) => candidate.id).join(', ');
            return fail('eject', `several drives (${names}): name one`);
        }
        drive = candidates[0].id;
    }
    if (!peripheral.hasType(drive, 'drive')) return fail('eject', `${drive}: No disk drive`);
    if (!peripheral.call(drive, 'isDiskPresent')) return fail('eject', `${drive}: No disk`);
    peripheral.call(drive, 'ejectDisk');
}
