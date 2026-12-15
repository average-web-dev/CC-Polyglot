// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/audio` — audio data read into speaker-ready chunks (core/apis/AudioAPI, 20.L L6i), shared by JavaScript's
// `Audio` and Lua's `audio.newSource`.

/** A track: signed 8-bit, 48 kHz, mono samples chunk by chunk. */
interface AudioNativeTrack {
    getFormat(): "dfpwm" | "wav";
    /** Seconds. */
    getDuration(): number;
    /** Where the next chunk starts, in seconds. */
    getPosition(): number;
    /** Continue from `seconds` (clamped to the track). */
    seek(seconds: number): void;
    /** The next chunk of at most 65536 samples as two's complement bytes; empty at the end. */
    next(): Uint8Array;
}

interface AudioNativeAPI {
    /**
     * Read PCM WAV (mono, 48 kHz, 8 or 16 bits) or DFPWM. Throws an error with the code `ERR_AUDIO_FORMAT` for empty
     * data, another format or an unsupported WAV.
     */
    openTrack(data: Uint8Array): AudioNativeTrack;
}

declare module "internal/audio" { const audio: AudioNativeAPI; export = audio; }
