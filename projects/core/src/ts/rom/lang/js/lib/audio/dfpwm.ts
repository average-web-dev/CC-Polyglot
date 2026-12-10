// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/audio/dfpwm.ts — `audio/dfpwm`: DFPWM1a, the speaker's audio format (1 bit per sample, 48 kHz mono), over the
// native `internal/codec` (bit-compatible with the speaker and with CC: Tweaked's `cc.audio.dfpwm`). PCM is an
// `Int8Array` of signed 8-bit samples; DFPWM data is a `Uint8Array`, 8 samples per byte, least significant bit first.
//
// `Encoder` / `Decoder` keep the state of one stream: feed them chunks in order. The one-shot `encode` / `decode` start
// from silence. All of it is plain computation: nothing here blocks, so it works inside async code too.

import codec from 'internal/codec';
import { ERR_INVALID_ARG_TYPE } from '/rom/lang/js/lib/internal/errors';

/** Samples per second of DFPWM audio (what the speaker plays). */
export const SAMPLE_RATE = 48000;

function asBytes(value: unknown, name: string, what: string): Uint8Array {
    if (value instanceof Uint8Array) return value;
    if (value instanceof ArrayBuffer) return new Uint8Array(value);
    if (ArrayBuffer.isView(value)) return new Uint8Array(value.buffer, value.byteOffset, value.byteLength);
    throw new ERR_INVALID_ARG_TYPE(name, what, value);
}

function asSamples(value: unknown): Uint8Array {
    if (value instanceof Int8Array || value instanceof Uint8Array) return new Uint8Array(value.buffer, value.byteOffset, value.byteLength);
    throw new ERR_INVALID_ARG_TYPE('samples', 'Int8Array', value);
}

/** PCM → DFPWM for one stream. Chunks may have any length: samples that do not fill a byte wait for the next call. */
export class Encoder {
    readonly #native = codec.createDfpwmEncoder();
    #rest = new Uint8Array(0);

    /** Encode the next samples; returns the complete bytes (8 samples each), possibly none. */
    encode(samples: Int8Array): Uint8Array {
        let bytes = asSamples(samples);
        if (this.#rest.length > 0) {
            let joined = new Uint8Array(this.#rest.length + bytes.length);
            joined.set(this.#rest, 0);
            joined.set(bytes, this.#rest.length);
            bytes = joined;
        }
        let whole = bytes.length - (bytes.length % 8);
        this.#rest = bytes.slice(whole);
        return this.#native.encode(bytes.subarray(0, whole));
    }

    /** End the stream: the samples left over are padded with silence into a last byte (empty if there are none). */
    flush(): Uint8Array {
        let rest = this.#rest;
        this.#rest = new Uint8Array(0);
        return rest.length === 0 ? new Uint8Array(0) : this.#native.encode(rest);
    }
}

/** DFPWM → PCM for one stream. */
export class Decoder {
    readonly #native = codec.createDfpwmDecoder();

    /** Decode the next bytes: 8 samples per byte. */
    decode(data: Uint8Array): Int8Array {
        let out = this.#native.decode(asBytes(data, 'data', 'Uint8Array'));
        return new Int8Array(out.buffer, out.byteOffset, out.length);
    }
}

/** Encode a whole sound; a final group of fewer than 8 samples is padded with silence. */
export function encode(samples: Int8Array): Uint8Array {
    let encoder = new Encoder();
    let body = encoder.encode(samples);
    let tail = encoder.flush();
    if (tail.length === 0) return body;
    let out = new Uint8Array(body.length + tail.length);
    out.set(body, 0);
    out.set(tail, body.length);
    return out;
}

/** Decode a whole sound. */
export function decode(data: Uint8Array): Int8Array {
    return new Decoder().decode(data);
}

// The exports implement the module's public type (types/audio.d.ts).
type Exports<T extends DfpwmModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/audio/dfpwm')>;
