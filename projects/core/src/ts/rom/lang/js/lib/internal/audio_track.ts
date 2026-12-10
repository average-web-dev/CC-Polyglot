// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/audio_track.ts — audio data as a stream of speaker-ready chunks for `Audio` (internal/audio): a
// `Track` knows its length, can seek and hands out the next chunk of signed 8-bit, 48 kHz, mono samples. Two formats are
// supported, the ones the speaker plays without conversion: DFPWM (headerless) and PCM WAV (8-bit unsigned or 16-bit
// signed, mono, 48 kHz). Everything else is rejected by its magic bytes with a message that says what to convert to.

import { Decoder, SAMPLE_RATE } from '/rom/lang/js/lib/audio/dfpwm';

/** Samples per chunk handed to the speaker (it takes at most 128 × 1024 in one call). */
export const CHUNK_SAMPLES = 64 * 1024;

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

/** Thrown for data that is no supported format; `code` is the `MediaError` code `Audio` reports. */
export class UnsupportedFormatError extends Error {
    override name = 'UnsupportedFormatError';
}

function ascii(bytes: Uint8Array, at: number, length: number): string {
    let text = '';
    for (let i = at; i < at + length && i < bytes.length; i++) text += String.fromCharCode(bytes[i]);
    return text;
}

function u16(bytes: Uint8Array, at: number): number {
    return bytes[at] | (bytes[at + 1] << 8);
}

function u32(bytes: Uint8Array, at: number): number {
    return (bytes[at] | (bytes[at + 1] << 8) | (bytes[at + 2] << 16)) + bytes[at + 3] * 0x1000000;
}

/** The name of a well-known format that is not supported, from its magic bytes; undefined for anything else. */
export function foreignFormat(bytes: Uint8Array): string | undefined {
    let head = ascii(bytes, 0, 4);
    if (head === 'OggS') return 'Ogg';
    if (head === 'fLaC') return 'FLAC';
    if (head === 'RIFF' && ascii(bytes, 8, 4) !== 'WAVE') return 'RIFF';
    if (ascii(bytes, 4, 4) === 'ftyp') return 'MP4';
    if (head.startsWith('ID3')) return 'MP3';
    // A valid MPEG audio frame header: 11 sync bits, a defined version, layer and bitrate.
    if (bytes.length >= 4 && bytes[0] === 0xff && (bytes[1] & 0xe0) === 0xe0 && (bytes[1] & 0x18) !== 0x08
        && (bytes[1] & 0x06) !== 0 && (bytes[2] & 0xf0) !== 0xf0 && (bytes[2] & 0x0c) !== 0x0c) return 'MP3';
    return undefined;
}

const CONVERT_HINT = 'convert it to DFPWM or to mono 48 kHz PCM WAV (ffmpeg -i in -ac 1 -ar 48000 -c:a pcm_u8 out.wav)';

/** A DFPWM stream: 8 samples per byte, decoded chunk by chunk. */
class DfpwmTrack implements Track {
    readonly format = 'dfpwm';
    readonly duration: number;
    #bytes: Uint8Array;
    #at = 0;
    #decoder = new Decoder();

    constructor(bytes: Uint8Array) {
        this.#bytes = bytes;
        this.duration = bytes.length * 8 / SAMPLE_RATE;
    }

    get position(): number { return this.#at * 8 / SAMPLE_RATE; }

    seek(seconds: number): void {
        this.#at = Math.min(this.#bytes.length, Math.max(0, Math.floor(seconds * SAMPLE_RATE / 8)));
        this.#decoder = new Decoder();
    }

    next(): Int8Array | null {
        if (this.#at >= this.#bytes.length) return null;
        let end = Math.min(this.#bytes.length, this.#at + CHUNK_SAMPLES / 8);
        let chunk = this.#decoder.decode(this.#bytes.subarray(this.#at, end));
        this.#at = end;
        return chunk;
    }
}

/** Mono 48 kHz PCM from a WAV file's data chunk. */
class WavTrack implements Track {
    readonly format = 'wav';
    readonly duration: number;
    #bytes: Uint8Array;
    #start: number;
    #bytesPerSample: number;
    #count: number;
    #at = 0;

    constructor(bytes: Uint8Array, start: number, length: number, bits: number) {
        this.#bytes = bytes;
        this.#start = start;
        this.#bytesPerSample = bits / 8;
        this.#count = Math.floor(length / this.#bytesPerSample);
        this.duration = this.#count / SAMPLE_RATE;
    }

    get position(): number { return this.#at / SAMPLE_RATE; }

    seek(seconds: number): void {
        this.#at = Math.min(this.#count, Math.max(0, Math.floor(seconds * SAMPLE_RATE)));
    }

    next(): Int8Array | null {
        if (this.#at >= this.#count) return null;
        let n = Math.min(CHUNK_SAMPLES, this.#count - this.#at);
        let out = new Int8Array(n);
        let bytes = this.#bytes;
        if (this.#bytesPerSample === 1) {
            let p = this.#start + this.#at;
            for (let i = 0; i < n; i++) out[i] = bytes[p + i] - 128;
        } else {
            // 16-bit little-endian: the high byte is the signed 8-bit sample.
            let p = this.#start + this.#at * 2 + 1;
            for (let i = 0; i < n; i++) out[i] = bytes[p + i * 2] << 24 >> 24;
        }
        this.#at += n;
        return out;
    }
}

function wavTrack(bytes: Uint8Array): Track {
    let fmt: { format: number; channels: number; rate: number; bits: number } | undefined;
    let at = 12;
    while (at + 8 <= bytes.length) {
        let id = ascii(bytes, at, 4);
        let size = u32(bytes, at + 4);
        let body = at + 8;
        if (id === 'fmt ' && size >= 16) {
            let format = u16(bytes, body);
            // WAVE_FORMAT_EXTENSIBLE: the sub-format's first two bytes say PCM.
            if (format === 0xfffe && size >= 26) format = u16(bytes, body + 24);
            fmt = { format, channels: u16(bytes, body + 2), rate: u32(bytes, body + 4), bits: u16(bytes, body + 14) };
        } else if (id === 'data') {
            if (fmt === undefined) throw new UnsupportedFormatError('The WAV file has no format chunk');
            if (fmt.format !== 1) throw new UnsupportedFormatError(`Only PCM WAV is supported; ${CONVERT_HINT}`);
            if (fmt.channels !== 1 || fmt.rate !== SAMPLE_RATE || (fmt.bits !== 8 && fmt.bits !== 16)) {
                throw new UnsupportedFormatError(`The speaker plays mono ${SAMPLE_RATE / 1000} kHz audio; `
                    + `this WAV has ${fmt.channels} channel(s), ${fmt.rate} Hz and ${fmt.bits} bits: ${CONVERT_HINT}`);
            }
            // A size that runs past the end (or a streamed file's 0xFFFFFFFF) means "to the end".
            let length = Math.min(size, bytes.length - body);
            if (length < fmt.bits / 8) throw new UnsupportedFormatError('The WAV file has no audio data');
            return new WavTrack(bytes, body, length, fmt.bits);
        }
        at = body + size + (size & 1);
    }
    throw new UnsupportedFormatError('The WAV file has no audio data');
}

/** The track for `bytes`: PCM WAV by its header, DFPWM unless the bytes look like another known format. */
export function createTrack(bytes: Uint8Array): Track {
    if (bytes.length === 0) throw new UnsupportedFormatError('The audio data is empty');
    if (ascii(bytes, 0, 4) === 'RIFF' && ascii(bytes, 8, 4) === 'WAVE') return wavTrack(bytes);
    let foreign = foreignFormat(bytes);
    if (foreign !== undefined) throw new UnsupportedFormatError(`${foreign} audio is not supported: ${CONVERT_HINT}`);
    return new DfpwmTrack(bytes);
}
