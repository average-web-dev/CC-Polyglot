// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// speaker — play sounds on the computer's speakers (all of them, in sync, unless --speaker names some):
//
//   speaker play <file|url>        stream a DFPWM or mono 48 kHz WAV file, until it ends (Ctrl+C stops it)
//   speaker note <instrument> [pitch]
//   speaker sound <name>
//   speaker stop                   silence the speakers
//   speaker list                   the speakers

import audio from 'audio';
import audioPromises from 'audio/promises';
import { defineCommand } from 'util';
import { fail } from '/rom/lib/internal/program';
import { ExitCode } from '/rom/lib/internal/constants';

const speaker = { short: 's', type: 'string', multiple: true, placeholder: 'id', complete: 'device',
    description: 'A speaker (id, /dev path or side); default: all' } as const;

export const command = defineCommand({
    name: 'speaker',
    description: 'Play sounds on the computer\'s speakers (all of them, in sync, unless --speaker names some).',
    subcommands: {
        play: defineCommand({
            description: 'Stream a DFPWM or mono 48 kHz WAV file or URL until it ends (Ctrl+C stops it)',
            options: { speaker, volume: { short: 'v', type: 'number', description: '0 to 1 (default 1)' } },
            positionals: [{ name: 'source', required: true, placeholder: 'file|url', complete: 'file' }],
        }),
        note: defineCommand({
            description: 'Play a note block note',
            options: { speaker, volume: { short: 'v', type: 'number', min: 0, max: 3, description: '0 to 3 (default 1)' } },
            positionals: [{ name: 'instrument', required: true, complete: () => [] }, { name: 'pitch', type: 'number' }],
        }),
        sound: defineCommand({
            description: 'Play a Minecraft sound',
            options: {
                speaker,
                volume: { short: 'v', type: 'number', min: 0, max: 3, description: '0 to 3 (default 1)' },
                pitch: { short: 'p', type: 'number', min: 0.5, max: 2, description: '0.5 to 2 (default 1)' },
            },
            positionals: [{ name: 'name', required: true, complete: () => [] }],
        }),
        stop: defineCommand({ description: 'Silence the speakers', options: { speaker } }),
        list: defineCommand({ description: 'The speakers', options: { speaker } }),
    },
    examples: ['speaker play /music/song.dfpwm -v 0.5', 'speaker note harp 12', 'speaker list'],
});

function play(source: string, speakers: string[], volume: number): void {
    if (volume < 0 || volume > 1) return fail('speaker', `${volume}: The volume is 0 to 1`, ExitCode.USAGE);
    audio.speakers(speakers.length > 0 ? speakers : undefined);
    let sound = new Audio(source, { speakers });
    sound.volume = volume;
    // The program stays alive while the sound plays; when the sound ends or fails nothing is left to wait for. A failure
    // comes as an `error` event and as the rejection of play(): report the first one only.
    let reported = false;
    let failWith = (message: string) => {
        if (reported) return;
        reported = true;
        fail('speaker', `${source}: ${message}`);
    };
    sound.addEventListener('error', () => failWith(sound.error?.message ?? 'Cannot be played'));
    sound.play().catch((e: Error) => failWith(e.message));
}


export async function main(argv: string[]): Promise<void> {
    let sub = command.parse(argv).subcommand;
    if (sub === undefined) return command.fail('missing command (play, note, sound, stop or list)');
    let args = sub.args as { get(name: string): any; positionals: Record<string, any> };
    let speakers: string[] = args.get('speaker');
    let targets = speakers.length > 0 ? speakers : undefined;
    try {
        switch (sub.name) {
            case 'play':
                return play(args.positionals.source, speakers, args.get('volume') ?? 1);
            case 'note':
                if (!await audioPromises.playNote(args.positionals.instrument,
                    { pitch: args.positionals.pitch, volume: args.get('volume'), speakers: targets })) {
                    fail('speaker', 'Too many notes');
                }
                return;
            case 'sound':
                if (!await audioPromises.playSound(args.positionals.name,
                    { pitch: args.get('pitch'), volume: args.get('volume'), speakers: targets })) {
                    fail('speaker', 'Another sound is already playing');
                }
                return;
            case 'stop':
                await audioPromises.stop({ speakers: targets });
                return;
            case 'list':
                for (let id of audio.speakers(targets)) console.log(id);
                return;
        }
    } catch (e) {
        fail('speaker', (e as Error).message);
    }
}
