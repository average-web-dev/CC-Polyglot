// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/encoding.ts — the WHATWG Encoding API (`TextEncoder`, `TextDecoder`), the HTML base64 functions
// (`atob`, `btoa`) and the ES2026 `Uint8Array` base64 / hex methods. The byte work is native (`internal/codec`); this
// file only validates arguments and keeps the streaming state. Installed lazily by /rom/lang/js/lib/internal/globals.

import codec from 'internal/codec';
import { DOMException } from '/rom/lang/js/lib/internal/dom';
import { ERR_ENCODING_NOT_SUPPORTED, ERR_INVALID_ARG_TYPE, ERR_MISSING_ARGS } from '/rom/lang/js/lib/internal/errors';

type Encoding = 'utf-8' | 'windows-1252';

/** The WHATWG labels of the supported encodings: UTF-8, and windows-1252 (which `latin1` and `ascii` mean). */
const LABELS: Record<string, Encoding> = Object.assign(Object.create(null) as Record<string, Encoding>, {
    'unicode-1-1-utf-8': 'utf-8', 'unicode11utf8': 'utf-8', 'unicode20utf8': 'utf-8', 'utf-8': 'utf-8',
    'utf8': 'utf-8', 'x-unicode20utf8': 'utf-8',
    'ansi_x3.4-1968': 'windows-1252', 'ascii': 'windows-1252', 'cp1252': 'windows-1252', 'cp819': 'windows-1252',
    'csisolatin1': 'windows-1252', 'ibm819': 'windows-1252', 'iso-8859-1': 'windows-1252',
    'iso-ir-100': 'windows-1252', 'iso8859-1': 'windows-1252', 'iso88591': 'windows-1252',
    'iso_8859-1': 'windows-1252', 'iso_8859-1:1987': 'windows-1252', 'l1': 'windows-1252', 'latin1': 'windows-1252',
    'us-ascii': 'windows-1252', 'windows-1252': 'windows-1252', 'x-cp1252': 'windows-1252',
});

/** `TextDecoder`'s error for invalid data in `fatal` mode: a `TypeError` with Node's code. */
function decodeError(e: unknown): unknown {
    if ((e as { code?: unknown } | null)?.code !== 'ERR_ENCODING_INVALID_ENCODED_DATA') return e;
    let error = new TypeError('The encoded data was not valid for encoding utf-8') as TypeError & { code: string };
    error.code = 'ERR_ENCODING_INVALID_ENCODED_DATA';
    return error;
}

/** The bytes an `ArrayBuffer` / `SharedArrayBuffer` / view covers, as a `Uint8Array` over the same memory. */
function bytesOf(input: unknown, name: string): Uint8Array {
    if (input instanceof Uint8Array) return input;
    if (ArrayBuffer.isView(input)) return new Uint8Array(input.buffer, input.byteOffset, input.byteLength);
    if (input instanceof ArrayBuffer) return new Uint8Array(input);
    throw new ERR_INVALID_ARG_TYPE(name, ['ArrayBuffer', 'ArrayBufferView'], input);
}

/** How many UTF-16 units of `text` encode to at most `limit` UTF-8 bytes (never splitting a surrogate pair). */
function fitUnits(text: string, limit: number): number {
    let bytes = 0;
    let i = 0;
    while (i < text.length) {
        let code = text.charCodeAt(i);
        let units = 1;
        let size: number;
        if (code < 0x80) size = 1;
        else if (code < 0x800) size = 2;
        else if (code >= 0xd800 && code <= 0xdbff && i + 1 < text.length && (text.charCodeAt(i + 1) & 0xfc00) === 0xdc00) {
            size = 4;
            units = 2;
        } else size = 3;
        if (bytes + size > limit) break;
        bytes += size;
        i += units;
    }
    return i;
}

export class TextEncoder {
    get encoding(): string { return 'utf-8'; }

    encode(input: unknown = ''): Uint8Array {
        return codec.utf8Encode(String(input));
    }

    encodeInto(source: string, destination: Uint8Array): { read: number; written: number } {
        if (arguments.length < 2) throw new ERR_MISSING_ARGS('src', 'dest');
        if (typeof source !== 'string') throw new ERR_INVALID_ARG_TYPE('src', 'string', source);
        if (!(destination instanceof Uint8Array)) throw new ERR_INVALID_ARG_TYPE('dest', 'Uint8Array', destination);
        let read = fitUnits(source, destination.length);
        let bytes = codec.utf8Encode(read === source.length ? source : source.slice(0, read));
        destination.set(bytes);
        return { read, written: bytes.length };
    }

    get [Symbol.toStringTag](): string { return 'TextEncoder'; }
}

export interface TextDecoderOptions {
    fatal?: boolean;
    ignoreBOM?: boolean;
}

export interface TextDecodeOptions {
    stream?: boolean;
}

export class TextDecoder {
    #encoding: Encoding;
    #fatal: boolean;
    #ignoreBOM: boolean;
    #stream: CodecUtf8StreamDecoder | undefined;

    constructor(label: unknown = 'utf-8', options: TextDecoderOptions = {}) {
        let name = String(label).trim().toLowerCase();
        let encoding = LABELS[name];
        if (encoding === undefined) throw new ERR_ENCODING_NOT_SUPPORTED(String(label));
        if (options === null || (typeof options !== 'object' && typeof options !== 'function')) {
            if (options !== undefined) throw new ERR_INVALID_ARG_TYPE('options', 'Object', options);
            options = {};
        }
        this.#encoding = encoding;
        this.#fatal = Boolean(options.fatal);
        this.#ignoreBOM = Boolean(options.ignoreBOM);
    }

    get encoding(): string { return this.#encoding; }
    get fatal(): boolean { return this.#fatal; }
    get ignoreBOM(): boolean { return this.#ignoreBOM; }

    decode(input?: ArrayBuffer | ArrayBufferView, options: TextDecodeOptions = {}): string {
        let bytes = input === undefined ? new Uint8Array(0) : bytesOf(input, 'input');
        let stream = options !== null && options !== undefined && Boolean(options.stream);
        if (this.#encoding === 'windows-1252') return codec.windows1252Decode(bytes);
        if (this.#stream === undefined) {
            this.#stream = codec.createUtf8Decoder({ fatal: this.#fatal, ignoreBOM: this.#ignoreBOM });
        }
        try {
            return this.#stream.decode(bytes, stream);
        } catch (e) {
            throw decodeError(e);
        }
    }

    get [Symbol.toStringTag](): string { return 'TextDecoder'; }
}

// ── atob / btoa ──────────────────────────────────────────────────────────────

export function btoa(data: unknown): string {
    if (arguments.length === 0) throw new ERR_MISSING_ARGS('data');
    let text = String(data);
    for (let i = 0; i < text.length; i++) {
        if (text.charCodeAt(i) > 0xff) {
            throw new DOMException('Invalid character', 'InvalidCharacterError');
        }
    }
    return codec.base64Encode(codec.latin1Encode(text));
}

export function atob(data: unknown): string {
    if (arguments.length === 0) throw new ERR_MISSING_ARGS('data');
    let bytes: Uint8Array;
    try {
        bytes = codec.base64DecodeForgiving(String(data));
    } catch (e) {
        if ((e as { code?: unknown }).code === 'ERR_INVALID_BASE64') {
            throw new DOMException('The string to be decoded is not correctly encoded.', 'InvalidCharacterError');
        }
        throw e;
    }
    return codec.latin1Decode(bytes);
}

// ── Uint8Array base64 / hex (ES2026) ─────────────────────────────────────────

interface FromBase64Options {
    alphabet?: 'base64' | 'base64url';
    lastChunkHandling?: 'loose' | 'strict' | 'stop-before-partial';
}

interface ToBase64Options {
    alphabet?: 'base64' | 'base64url';
    omitPadding?: boolean;
}

function checkUint8Array(value: unknown, method: string): Uint8Array {
    if (Object.prototype.toString.call(value) !== '[object Uint8Array]') {
        throw new TypeError(`Uint8Array.prototype.${method} called on an incompatible receiver`);
    }
    return value as Uint8Array;
}

function optionsOf<T extends object>(options: unknown): T {
    if (options === undefined) return {} as T;
    if (options === null || (typeof options !== 'object' && typeof options !== 'function')) {
        throw new TypeError('options must be an object');
    }
    return options as T;
}

function oneOf<T extends string>(value: unknown, name: string, allowed: readonly T[]): T | undefined {
    if (value === undefined) return undefined;
    if (!allowed.includes(value as T)) throw new TypeError(`${name} must be one of ${allowed.map((v) => `"${v}"`).join(', ')}`);
    return value as T;
}

function base64Options(options: unknown): FromBase64Options {
    let o = optionsOf<FromBase64Options>(options);
    return {
        alphabet: oneOf(o.alphabet, 'alphabet', ['base64', 'base64url']),
        lastChunkHandling: oneOf(o.lastChunkHandling, 'lastChunkHandling', ['loose', 'strict', 'stop-before-partial']),
    };
}

/** Codec errors of malformed text are `SyntaxError`s in ES2026. */
function syntaxError(e: unknown): unknown {
    let code = (e as { code?: unknown } | null)?.code;
    if (code === 'ERR_INVALID_BASE64' || code === 'ERR_INVALID_HEX') {
        return new SyntaxError((e as Error).message);
    }
    return e;
}

function requireString(value: unknown, what: string): string {
    if (typeof value !== 'string') throw new TypeError(`${what} must be a string`);
    return value;
}

export const uint8ArrayStatics = {
    fromBase64(text: unknown, options?: unknown): Uint8Array {
        let s = requireString(text, 'the argument');
        let o = base64Options(options);
        try {
            return codec.base64Decode(s, o);
        } catch (e) {
            throw syntaxError(e);
        }
    },

    fromHex(text: unknown): Uint8Array {
        let s = requireString(text, 'the argument');
        try {
            return codec.hexDecode(s);
        } catch (e) {
            throw syntaxError(e);
        }
    },
};

export const uint8ArrayMethods = {
    toBase64(this: Uint8Array, options?: unknown): string {
        let bytes = checkUint8Array(this, 'toBase64');
        let o = optionsOf<ToBase64Options>(options);
        return codec.base64Encode(bytes, {
            alphabet: oneOf(o.alphabet, 'alphabet', ['base64', 'base64url']),
            omitPadding: Boolean(o.omitPadding),
        });
    },

    toHex(this: Uint8Array): string {
        return codec.hexEncode(checkUint8Array(this, 'toHex'));
    },

    setFromBase64(this: Uint8Array, text: unknown, options?: unknown): { read: number; written: number } {
        let target = checkUint8Array(this, 'setFromBase64');
        let s = requireString(text, 'the argument');
        let o = base64Options(options);
        let decoded: CodecBase64Decoded;
        try {
            decoded = codec.base64DecodePartial(s, Object.assign({ maxLength: target.length }, o));
        } catch (e) {
            throw syntaxError(e);
        }
        target.set(decoded.bytes);
        return { read: decoded.read, written: decoded.bytes.length };
    },

    setFromHex(this: Uint8Array, text: unknown): { read: number; written: number } {
        let target = checkUint8Array(this, 'setFromHex');
        let s = requireString(text, 'the argument');
        if (s.length % 2 !== 0) throw new SyntaxError('The hex string must have an even length');
        // Only as many bytes as fit are looked at; the valid ones before a bad digit are still written.
        let count = Math.min(target.length, s.length >> 1);
        let head = s.slice(0, count * 2);
        let bad = head.search(/[^0-9a-fA-F]/);
        let valid = bad < 0 ? count : bad >> 1;
        target.set(codec.hexDecode(head.slice(0, valid * 2)));
        if (bad >= 0) throw new SyntaxError('The hex string contains an invalid digit');
        return { read: count * 2, written: count };
    },
};
