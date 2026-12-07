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
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = `Usage: speaker play <file|url> [-s id]... [-v volume]
       speaker note <instrument> [pitch] [-s id]... [-v volume]
       speaker sound <name> [-s id]... [-v volume] [-p pitch]
       speaker stop [-s id]...
       speaker list
  -s, --speaker id   a speaker (id, /dev path or side); default: all
  -v, --volume v     play: 0 to 1; note, sound: 0 to 3 (default 1)
  -p, --pitch p      sound: 0.5 to 2 (default 1)`;

interface Parsed {
    positionals: string[];
    speakers: string[];
    volume?: number;
    pitch?: number;
}

/** Split the arguments into positionals and the options; a message for anything wrong. */
function parse(args: string[]): Parsed | string {
    let parsed: Parsed = { positionals: [], speakers: [] };
    for (let i = 0; i < args.length; i++) {
        let arg = args[i];
        let name = arg;
        let value: string | undefined;
        let eq = arg.startsWith('--') ? arg.indexOf('=') : -1;
        if (eq >= 0) {
            name = arg.slice(0, eq);
            value = arg.slice(eq + 1);
        }
        let option: 'speaker' | 'volume' | 'pitch' | undefined = name === '-s' || name === '--speaker' ? 'speaker'
            : name === '-v' || name === '--volume' ? 'volume'
            : name === '-p' || name === '--pitch' ? 'pitch' : undefined;
        if (option === undefined) {
            if (arg.startsWith('-') && arg !== '-' && !/^-\d/.test(arg)) return `${arg}: Unknown option`;
            parsed.positionals.push(arg);
            continue;
        }
        if (value === undefined) value = args[++i];
        if (value === undefined) return `${name}: Missing value`;
        if (option === 'speaker') {
            parsed.speakers.push(value);
        } else {
            let number = Number(value);
            if (value.trim() === '' || !Number.isFinite(number)) return `${name}: ${value}: Not a number`;
            parsed[option] = number;
        }
    }
    return parsed;
}

function play(parsed: Parsed): void {
    if (parsed.positionals.length !== 2) return usageError(USAGE);
    let volume = parsed.volume ?? 1;
    if (volume < 0 || volume > 1) return fail('speaker', `${volume}: The volume is 0 to 1`, 2);
    if (parsed.pitch !== undefined) return usageError(USAGE, '--pitch is for sound', 'speaker');
    audio.speakers(parsed.speakers.length > 0 ? parsed.speakers : undefined);
    let sound = new Audio(parsed.positionals[1], { speakers: parsed.speakers });
    sound.volume = volume;
    // The program stays alive while the sound plays; when the sound ends or fails nothing is left to wait for. A failure
    // comes as an `error` event and as the rejection of play(): report the first one only.
    let reported = false;
    let failWith = (message: string) => {
        if (reported) return;
        reported = true;
        fail('speaker', `${parsed.positionals[1]}: ${message}`);
    };
    sound.addEventListener('error', () => failWith(sound.error?.message ?? 'Cannot be played'));
    sound.play().catch((e: Error) => failWith(e.message));
}

function report(program: string, result: Result): void {
    if (!result.success) fail(program, result.reason);
}

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let parsed = parse(args);
    if (typeof parsed === 'string') return usageError(USAGE, parsed, 'speaker');
    let targets = parsed.speakers.length > 0 ? parsed.speakers : undefined;
    let command = parsed.positionals[0];
    try {
        switch (command) {
            case 'play':
                return play(parsed);
            case 'note': {
                let [, instrument, pitchText, ...rest] = parsed.positionals;
                if (instrument === undefined || rest.length > 0) return usageError(USAGE);
                let pitch = pitchText === undefined ? undefined : Number(pitchText);
                if (pitch !== undefined && !Number.isFinite(pitch)) return fail('speaker', `${pitchText}: Not a number`, 2);
                report('speaker', audio.playNote(instrument, { pitch, volume: parsed.volume, speakers: targets }));
                return;
            }
            case 'sound': {
                if (parsed.positionals.length !== 2) return usageError(USAGE);
                report('speaker', audio.playSound(parsed.positionals[1], { pitch: parsed.pitch, volume: parsed.volume, speakers: targets }));
                return;
            }
            case 'stop':
                if (parsed.positionals.length !== 1) return usageError(USAGE);
                audio.stop({ speakers: targets });
                return;
            case 'list':
                if (parsed.positionals.length !== 1) return usageError(USAGE);
                for (let id of audio.speakers(targets)) console.log(id);
                return;
            default:
                return usageError(USAGE);
        }
    } catch (e) {
        fail('speaker', (e as Error).message);
    }
}
