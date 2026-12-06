// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/audio/promises.ts — `audio/promises`: `playNote`, `playSound` and `stop` of `audio` returning promises. The
// speakers are called together, so all of them play in the same tick.

import peripheralPromises from 'peripheral/promises';
import { resolveSpeakers } from '/rom/lib/internal/audio';
import { validateNumber, validateObject, validateString } from '/rom/lib/internal/validators';

/** Ids of the speakers `spec` names (default: every speaker of the computer); throws if there is none. */
export function speakers(spec?: string | readonly string[]): string[] {
    return resolveSpeakers(spec);
}

const DEFAULT_PITCH = 12;
const DEFAULT_VOLUME = 1;

/** The first failure of the speakers, or success. */
async function playOn(ids: string[], method: string, ...args: unknown[]): Promise<Result> {
    let results = await Promise.all(ids.map((id) => peripheralPromises.call(id, method, ...args) as Promise<Result>));
    return results.find((result) => !result.success) ?? { success: true };
}

function optionsOf<T extends object>(options: T | undefined): T {
    if (options === undefined) return {} as T;
    validateObject(options, 'options');
    return options;
}

export async function playNote(instrument: string, options?: PlayNoteOptions): Promise<Result> {
    validateString(instrument, 'instrument');
    let { pitch = DEFAULT_PITCH, volume = DEFAULT_VOLUME, speakers } = optionsOf(options);
    validateNumber(pitch, 'options.pitch');
    validateNumber(volume, 'options.volume');
    return playOn(resolveSpeakers(speakers), 'playNote', instrument, volume, pitch);
}

export async function playSound(name: string, options?: PlaySoundOptions): Promise<Result> {
    validateString(name, 'name');
    let { pitch = 1, volume = DEFAULT_VOLUME, speakers } = optionsOf(options);
    validateNumber(pitch, 'options.pitch');
    validateNumber(volume, 'options.volume');
    return playOn(resolveSpeakers(speakers), 'playSound', name, volume, pitch);
}

export async function stop(options?: AudioTargetOptions): Promise<void> {
    let { speakers } = optionsOf(options);
    await Promise.all(resolveSpeakers(speakers).map((id) => peripheralPromises.call(id, 'stop')));
}

// The exports implement the module's public type (types/audio.d.ts).
type Exports<T extends AudioModulePromises> = T;
type _Exports = Exports<typeof import('/rom/lib/audio/promises')>;
