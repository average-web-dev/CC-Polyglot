// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/audio_track.ts — audio data as a stream of speaker-ready chunks for `Audio` (internal/audio): a
// `Track` knows its length, can seek and hands out the next chunk of signed 8-bit, 48 kHz, mono samples. The reading is
// Java's (`internal/audio`, shared with Lua's `audio.newSource`): DFPWM (headerless) and PCM WAV (8-bit unsigned or
// 16-bit signed, mono, 48 kHz); everything else is rejected with a message that says what to convert to.

import native from 'internal/audio';

export interface Track {
    readonly format: 'dfpwm' | 'wav';
    /** Length in seconds. */
    readonly duration: number;
    /** Where the next chunk starts, in seconds. */
    readonly position: number;
    /** Continue from `seconds` (clamped to the track). */
    seek(seconds: number): void;
    /** The next chunk, or null at the end. */
    next(): Int8Array | null;
}

/** Thrown for data that is no supported format. */
export class UnsupportedFormatError extends Error {
    override name = 'UnsupportedFormatError';
}

/** The track for `bytes`: PCM WAV by its header, DFPWM unless the bytes look like another known format. */
export function createTrack(bytes: Uint8Array): Track {
    let track: AudioNativeTrack;
    try {
        track = native.openTrack(bytes);
    } catch (e) {
        if ((e as { code?: string }).code === 'ERR_AUDIO_FORMAT') throw new UnsupportedFormatError((e as Error).message);
        throw e;
    }
    let format = track.getFormat();
    let duration = track.getDuration();
    return {
        format,
        duration,
        get position() { return track.getPosition(); },
        seek: (seconds) => track.seek(seconds),
        next: () => {
            let chunk = track.next();
            return chunk.length === 0 ? null : new Int8Array(chunk.buffer, chunk.byteOffset, chunk.length);
        },
    };
}
