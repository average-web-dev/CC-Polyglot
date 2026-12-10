// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/audio/promises.ts — `audio/promises`: `playNote`, `playSound` and `stop` of `audio` returning promises. The
// speakers are called together, so all of them play in the same tick.

import peripheralPromises from 'peripheral/promises';
import { firstFailure, noteCall, resolveSpeakers, soundCall, speakersOf } from '/rom/lang/js/lib/internal/audio';

/** Ids of the speakers `spec` names (default: every speaker of the computer); throws if there is none. */
export function speakers(spec?: string | readonly string[]): string[] {
    return resolveSpeakers(spec);
}

async function playOn({ ids, method, args }: ReturnType<typeof noteCall>): Promise<Result> {
    return firstFailure(await Promise.all(ids.map((id) => peripheralPromises.call(id, method, ...args) as Promise<Result>)));
}

export async function playNote(instrument: string, options?: PlayNoteOptions): Promise<Result> {
    return playOn(noteCall(instrument, options));
}

export async function playSound(name: string, options?: PlaySoundOptions): Promise<Result> {
    return playOn(soundCall(name, options));
}

export async function stop(options?: AudioTargetOptions): Promise<void> {
    await Promise.all(speakersOf(options).map((id) => peripheralPromises.call(id, 'stop')));
}

// The exports implement the module's public type (types/audio.d.ts).
type Exports<T extends AudioModulePromises> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/audio/promises')>;
