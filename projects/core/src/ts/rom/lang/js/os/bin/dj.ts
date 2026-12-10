// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// dj — play the music disc in a disk drive (the sound comes from the drive, as with a jukebox):
//
//   dj play [drive]     start the disc (a drive by id, /dev path or side; default: the only drive with a music disc)
//   dj stop [drive]     stop it (default: every drive)

import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { fail } from '/rom/lang/js/lib/internal/program';

const drive = { name: 'drive', description: 'A disk drive: id, /dev path or side', complete: 'device' } as const;

export const command = defineCommand({
    name: 'dj',
    description: 'Play the music disc in a disk drive (the sound comes from the drive, as with a jukebox).',
    subcommands: {
        play: defineCommand({ description: 'Start the disc (default: the only drive with a music disc)', positionals: [drive] }),
        stop: defineCommand({ description: 'Stop it (default: every drive)', positionals: [drive] }),
    },
    examples: ['dj play', 'dj stop left'],
});

export function main(argv: string[]): void {
    let sub = command.parse(argv).subcommand;
    if (sub === undefined) return command.fail('missing command (play or stop)');
    let name: string | undefined = (sub.args.positionals as { drive?: string }).drive;
    let mode = sub.name;

    let drives = peripheral.find('drive');
    if (name !== undefined) {
        let info = peripheral.get(name);
        if (info === undefined || !info.types.includes('drive')) return fail('dj', `${name}: No disk drive`);
        drives = drives.filter((drive) => drive.id === info.id);
    }
    if (drives.length === 0) return fail('dj', 'No disk drive');

    if (mode === 'stop') {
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
