// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/audio.ts — `audio`: the computer's speakers. Short sounds on all speakers at once (or the ones named):
//
//   audio.playNote('harp', { pitch: 12, volume: 1 })    notes of the note block instruments
//   audio.playSound('entity.creeper.primed')            any Minecraft sound
//   audio.stop()                                        silence the speakers
//   new audio.Audio('/music/song.dfpwm').play()         streamed music (the global `Audio`)
//
// Every call goes to all selected speakers in the same tick (the speaker methods return at once), so several speakers
// stay in sync. `audio/dfpwm` has the codec, `audio/promises` the same functions returning promises.

import peripheral from 'peripheral';
import {
    Audio as AudioClass, MediaError as MediaErrorClass, firstFailure, noteCall, resolveSpeakers, soundCall, speakersOf,
} from '/rom/lang/js/lib/internal/audio';
import type { SpeakerCall } from '/rom/lang/js/lib/internal/audio';

// The same classes as the globals; their `on…` handler properties are defined at run time, so they are typed by the
// declarations in types/audio.d.ts.
export const Audio = AudioClass as unknown as typeof globalThis.Audio;
export const MediaError = MediaErrorClass as unknown as typeof globalThis.MediaError;


/** Ids of the speakers `spec` names (default: every speaker of the computer); throws if there is none. */
export function speakers(spec?: string | readonly string[]): string[] {
    return resolveSpeakers(spec);
}

function playOn({ ids, method, args }: SpeakerCall): Result {
    return firstFailure(ids.map((id) => peripheral.call(id, method, ...args) as Result));
}

export function playNote(instrument: Instrument | (string & {}), options?: PlayNoteOptions): Result {
    return playOn(noteCall(instrument, options));
}

export function playSound(name: string, options?: PlaySoundOptions): Result {
    return playOn(soundCall(name, options));
}

export function stop(options?: AudioTargetOptions): void {
    for (let id of speakersOf(options)) peripheral.call(id, 'stop');
}

// The exports implement the module's public type (types/audio.d.ts).
type Exports<T extends AudioModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/audio')>;
