// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `internal/codec` — the native codecs behind the standard APIs (TextEncoder / TextDecoder, atob / btoa,
// Uint8Array base64 / hex, Audio). Engine-internal: ROM wrappers expose the public API. Hand-written (the Java class
// `CodecAPI` carries no `@cc.module` tag), every function is plain computation and works inside async code.
//
// Bytes are `Uint8Array`s. PCM samples (DFPWM) are signed 8-bit: the encoder takes the bytes of an `Int8Array` and the
// decoder returns bytes to be viewed as one (`new Int8Array(b.buffer, b.byteOffset, b.length)`).
//
// Errors are `Error`s with a `code`: `ERR_ENCODING_INVALID_ENCODED_DATA` (fatal UTF-8), `ERR_INVALID_BASE64`,
// `ERR_INVALID_HEX`.

interface CodecUtf8DecodeOptions {
    /** Throw on invalid data instead of inserting U+FFFD. */
    fatal?: boolean;
    /** Keep a leading byte order mark instead of dropping it. */
    ignoreBOM?: boolean;
}

interface CodecBase64EncodeOptions {
    alphabet?: "base64" | "base64url";
    /** Leave out the trailing `=`. */
    omitPadding?: boolean;
}

interface CodecBase64DecodeOptions {
    alphabet?: "base64" | "base64url";
    /**
     * How a final chunk of two or three characters is handled: `"loose"` (default; padding optional, excess bits
     * ignored), `"strict"` (padding required, excess bits zero) or `"stop-before-partial"` (decoding stops before it).
     */
    lastChunkHandling?: "loose" | "strict" | "stop-before-partial";
    /** The most bytes to decode. */
    maxLength?: number;
}

interface CodecBase64Decoded {
    bytes: Uint8Array;
    /** How many characters of the text were consumed. */
    read: number;
}

/** A UTF-8 decoder that keeps its state between calls (`TextDecoder`'s `stream: true`). */
interface CodecUtf8StreamDecoder {
    /**
     * Decode the next chunk. With `stream` an incomplete sequence at the end is kept for the next call; without it
     * (the default) it is an error and the decoder starts a new stream.
     */
    decode(bytes: Uint8Array, stream?: boolean): string;
}

/** A DFPWM encoder with the state of one stream. */
interface CodecDfpwmEncoder {
    /** 48 kHz mono signed 8-bit PCM (an `Int8Array`'s bytes) → DFPWM: 1 byte per 8 samples (a final partial group is padded with zeros). */
    encode(samples: Uint8Array): Uint8Array;
}

/** A DFPWM decoder with the state of one stream. */
interface CodecDfpwmDecoder {
    /** DFPWM → signed 8-bit PCM (view the result as an `Int8Array`): 8 samples per byte. */
    decode(data: Uint8Array): Uint8Array;
}

interface CodecAPI {
    /** UTF-8 as `TextEncoder` does it: a lone surrogate becomes U+FFFD. */
    utf8Encode(text: string): Uint8Array;
    /** `new TextDecoder("utf-8", options).decode(bytes)`. */
    utf8Decode(bytes: Uint8Array, options?: CodecUtf8DecodeOptions): string;
    createUtf8Decoder(options?: CodecUtf8DecodeOptions): CodecUtf8StreamDecoder;

    /** ISO-8859-1: byte n is the code unit n ("binary strings", Node's `latin1`). */
    latin1Decode(bytes: Uint8Array): string;
    /** The low byte of every code unit (Node's `latin1`). */
    latin1Encode(text: string): Uint8Array;
    /** windows-1252 as the WHATWG Encoding Standard decodes the labels `latin1`, `iso-8859-1`, `ascii`, …. */
    windows1252Decode(bytes: Uint8Array): string;
    /** windows-1252; code points it cannot represent become `?`. */
    windows1252Encode(text: string): Uint8Array;

    /** `Uint8Array.prototype.toBase64`. */
    base64Encode(bytes: Uint8Array, options?: CodecBase64EncodeOptions): string;
    /** `Uint8Array.fromBase64`. */
    base64Decode(text: string, options?: CodecBase64DecodeOptions): Uint8Array;
    /** `Uint8Array.prototype.setFromBase64`: also reports how much of the text was consumed. */
    base64DecodePartial(text: string, options?: CodecBase64DecodeOptions): CodecBase64Decoded;
    /** `atob`: the WHATWG forgiving-base64 decode (whitespace ignored, padding optional, standard alphabet only). */
    base64DecodeForgiving(text: string): Uint8Array;

    /** Lower-case hex (`Uint8Array.prototype.toHex`). */
    hexEncode(bytes: Uint8Array): string;
    /** Hex of either case (`Uint8Array.fromHex`). */
    hexDecode(text: string): Uint8Array;

    createDfpwmEncoder(): CodecDfpwmEncoder;
    createDfpwmDecoder(): CodecDfpwmDecoder;
}

/** ROM library code only (`/rom/lib`): programs cannot require it (#78); they use `TextEncoder` & co. */
declare module "internal/codec" { const codec: CodecAPI; export = codec; }
