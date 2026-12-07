// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// dj — play the music disc in a disk drive (the sound comes from the drive, as with a jukebox):
//
//   dj play [drive]     start the disc (a drive by id, /dev path or side; default: the only drive with a music disc)
//   dj stop [drive]     stop it (default: every drive)

import peripheral from 'peripheral';
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: dj play [drive]\n       dj stop [drive]';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let [command, name, ...rest] = args;
    if ((command !== 'play' && command !== 'stop') || rest.length > 0) return usageError(USAGE);

    let drives = peripheral.find('drive');
    if (name !== undefined) {
        let info = peripheral.get(name);
        if (info === undefined || !info.types.includes('drive')) return fail('dj', `${name}: No disk drive`);
        drives = drives.filter((drive) => drive.id === info.id);
    }
    if (drives.length === 0) return fail('dj', 'No disk drive');

    if (command === 'stop') {
        // Plain loops: device calls block and cannot run inside Array.prototype callbacks.
        for (let drive of drives) drive.stopAudio();
        return;
    }

    let withAudio = [];
    for (let drive of drives) if (drive.hasAudio()) withAudio.push(drive);
    if (withAudio.length === 0) return fail('dj', name === undefined ? 'No music disc in any drive' : `${name}: No music disc`);
    if (withAudio.length > 1) return fail('dj', `Several drives with a music disc (${withAudio.map((drive) => drive.id).join(', ')}): name one`);
    let drive = withAudio[0];
    drive.playAudio();
    let title = drive.getAudioTitle();
    console.log(typeof title === 'string' ? `Playing ${title}` : 'Playing');
}
