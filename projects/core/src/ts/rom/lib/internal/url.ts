// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/url.ts — the WHATWG URL Standard: `URL` and `URLSearchParams`. The parser is the standard's basic
// URL parser as a state machine (host, IPv4, IPv6 and percent-encoding included), the setters use its state
// overrides. Installed lazily by /rom/lib/internal/globals.
//
// Differences: host names are mapped to ASCII with NFKC + lower-casing + Punycode instead of the full UTS #46 tables
// (so exotic mappings and the bidi / joiner checks are missing), and blob URLs are not special.

import codec from 'internal/codec';
import { ERR_INVALID_ARG_TYPE, ERR_MISSING_ARGS } from '/rom/lib/internal/errors';

// ── Records ──────────────────────────────────────────────────────────────────

interface UrlRecord {
    scheme: string;
    username: string;
    password: string;
    /** The serialized host (`example.com`, `127.0.0.1`, `[::1]`, `` for the empty host), or null. */
    host: string | null;
    port: number | null;
    /** The segments of a hierarchical path, or the whole path of an opaque one. */
    path: string[] | string;
    query: string | null;
    fragment: string | null;
}

const SPECIAL_PORTS: Record<string, number | null> = Object.assign(Object.create(null), {
    ftp: 21, file: null, http: 80, https: 443, ws: 80, wss: 443,
});

function isSpecialScheme(scheme: string): boolean { return scheme in SPECIAL_PORTS; }
function isSpecial(url: UrlRecord): boolean { return isSpecialScheme(url.scheme); }
function hasOpaquePath(url: UrlRecord): boolean { return typeof url.path === 'string'; }
function includesCredentials(url: UrlRecord): boolean { return url.username !== '' || url.password !== ''; }
function cannotHaveCredentialsOrPort(url: UrlRecord): boolean {
    return url.host === null || url.host === '' || url.scheme === 'file';
}

function newRecord(): UrlRecord {
    return { scheme: '', username: '', password: '', host: null, port: null, path: [], query: null, fragment: null };
}

function cloneRecord(url: UrlRecord): UrlRecord {
    return { ...url, path: typeof url.path === 'string' ? url.path : url.path.slice() };
}

// ── Code points and percent-encoding ─────────────────────────────────────────

const EOF = -1;

type EncodeSet = (cp: number) => boolean;

const c0Control: EncodeSet = (c) => c <= 0x1f || c > 0x7e;
const fragmentSet: EncodeSet = (c) => c0Control(c) || c === 0x20 || c === 0x22 || c === 0x3c || c === 0x3e || c === 0x60;
const querySet: EncodeSet = (c) => c0Control(c) || c === 0x20 || c === 0x22 || c === 0x23 || c === 0x3c || c === 0x3e;
const specialQuerySet: EncodeSet = (c) => querySet(c) || c === 0x27;
const pathSet: EncodeSet = (c) => querySet(c) || c === 0x3f || c === 0x60 || c === 0x7b || c === 0x7d;
const userinfoSet: EncodeSet = (c) => pathSet(c) || c === 0x2f || c === 0x3a || c === 0x3b || c === 0x3d || c === 0x40
    || (c >= 0x5b && c <= 0x5e) || c === 0x7c;

const HEX = '0123456789ABCDEF';

function percentEncodeCodePoint(cp: number, set: EncodeSet): string {
    if (cp < 0x80) {
        return set(cp) ? '%' + HEX[cp >> 4] + HEX[cp & 15] : String.fromCharCode(cp);
    }
    if (!set(cp)) return String.fromCodePoint(cp);
    let out = '';
    for (let b of codec.utf8Encode(String.fromCodePoint(cp))) out += '%' + HEX[b >> 4] + HEX[b & 15];
    return out;
}

function percentEncodeString(input: string, set: EncodeSet): string {
    let out = '';
    for (let ch of input) out += percentEncodeCodePoint(ch.codePointAt(0)!, set);
    return out;
}

function hexValue(byte: number): number {
    if (byte >= 0x30 && byte <= 0x39) return byte - 0x30;
    if (byte >= 0x41 && byte <= 0x46) return byte - 0x41 + 10;
    if (byte >= 0x61 && byte <= 0x66) return byte - 0x61 + 10;
    return -1;
}

/** The bytes of `input` (UTF-8) with `%XX` sequences decoded. */
function percentDecodeBytes(input: string): Uint8Array {
    let bytes = codec.utf8Encode(input);
    let out = new Uint8Array(bytes.length);
    let n = 0;
    for (let i = 0; i < bytes.length; i++) {
        let b = bytes[i];
        if (b === 0x25 && i + 2 < bytes.length && hexValue(bytes[i + 1]) >= 0 && hexValue(bytes[i + 2]) >= 0) {
            out[n++] = hexValue(bytes[i + 1]) * 16 + hexValue(bytes[i + 2]);
            i += 2;
        } else {
            out[n++] = b;
        }
    }
    return out.subarray(0, n);
}

function percentDecode(input: string): string {
    if (!input.includes('%')) return input;
    return codec.utf8Decode(percentDecodeBytes(input), { ignoreBOM: true });
}

// ── Hosts ────────────────────────────────────────────────────────────────────

const FORBIDDEN_HOST = '\u0000\t\n\r #/:<>?@[\\]^|';
function isForbiddenHostCodePoint(cp: number): boolean { return cp >= 0 && FORBIDDEN_HOST.includes(String.fromCharCode(cp)); }
function isForbiddenDomainCodePoint(cp: number): boolean {
    return isForbiddenHostCodePoint(cp) || cp <= 0x1f || cp === 0x25 || cp === 0x7f;
}

// Punycode (RFC 3492) encoding, for non-ASCII labels.
const BASE = 36, T_MIN = 1, T_MAX = 26, SKEW = 38, DAMP = 700, INITIAL_BIAS = 72, INITIAL_N = 128;

function adapt(delta: number, numPoints: number, first: boolean): number {
    delta = first ? Math.floor(delta / DAMP) : delta >> 1;
    delta += Math.floor(delta / numPoints);
    let k = 0;
    while (delta > ((BASE - T_MIN) * T_MAX) >> 1) {
        delta = Math.floor(delta / (BASE - T_MIN));
        k += BASE;
    }
    return k + Math.floor(((BASE - T_MIN + 1) * delta) / (delta + SKEW));
}

function digit(d: number): string { return String.fromCharCode(d < 26 ? d + 97 : d + 22); }

function punycodeEncode(label: string): string {
    let cps = Array.from(label, (ch) => ch.codePointAt(0)!);
    let out = cps.filter((c) => c < 0x80).map((c) => String.fromCharCode(c)).join('');
    let handled = out.length;
    let basic = handled;
    if (basic > 0) out += '-';
    let n = INITIAL_N, delta = 0, bias = INITIAL_BIAS;
    while (handled < cps.length) {
        let m = Infinity;
        for (let c of cps) if (c >= n && c < m) m = c;
        delta += (m - n) * (handled + 1);
        n = m;
        for (let c of cps) {
            if (c < n) delta++;
            if (c === n) {
                let q = delta;
                for (let k = BASE; ; k += BASE) {
                    let t = k <= bias ? T_MIN : k >= bias + T_MAX ? T_MAX : k - bias;
                    if (q < t) break;
                    out += digit(t + ((q - t) % (BASE - t)));
                    q = Math.floor((q - t) / (BASE - t));
                }
                out += digit(q);
                bias = adapt(delta, handled + 1, handled === basic);
                delta = 0;
                handled++;
            }
        }
        delta++;
        n++;
    }
    return out;
}

/** An approximation of UTS #46 "domain to ASCII" (see the file header); `null` is failure. */
function domainToASCII(domain: string): string | null {
    let mapped = domain;
    if (/[^\u0000-\u007f]/.test(mapped)) {
        mapped = mapped.normalize('NFKC').replace(/[­​⁠﻿]/g, '').replace(/[。．｡]/g, '.');
    }
    mapped = mapped.toLowerCase();
    if (mapped === '') return null;
    return mapped.split('.').map((label) => {
            return /[^\u0000-\u007f]/.test(label) ? 'xn--' + punycodeEncode(label) : label;
    }).join('.');
}

function parseIPv4Number(input: string): number | null {
    if (input === '') return null;
    let radix = 10;
    if (input.length >= 2 && (input.startsWith('0x') || input.startsWith('0X'))) {
        input = input.slice(2);
        radix = 16;
    } else if (input.length >= 2 && input[0] === '0') {
        input = input.slice(1);
        radix = 8;
    }
    if (input === '') return 0;
    let pattern = radix === 10 ? /^[0-9]+$/ : radix === 16 ? /^[0-9a-fA-F]+$/ : /^[0-7]+$/;
    if (!pattern.test(input)) return null;
    return parseInt(input, radix);
}

function endsInANumber(input: string): boolean {
    let parts = input.split('.');
    if (parts[parts.length - 1] === '') {
        if (parts.length === 1) return false;
        parts.pop();
    }
    let last = parts[parts.length - 1];
    if (last !== '' && /^[0-9]+$/.test(last)) return true;
    return parseIPv4Number(last) !== null;
}

function parseIPv4(input: string): string | null {
    let parts = input.split('.');
    if (parts[parts.length - 1] === '' && parts.length > 1) parts.pop();
    if (parts.length > 4) return null;
    let numbers: number[] = [];
    for (let part of parts) {
        let n = parseIPv4Number(part);
        if (n === null) return null;
        numbers.push(n);
    }
    for (let i = 0; i < numbers.length - 1; i++) if (numbers[i] > 255) return null;
    if (numbers[numbers.length - 1] >= 256 ** (5 - numbers.length)) return null;
    let ipv4 = numbers[numbers.length - 1];
    for (let i = 0; i < numbers.length - 1; i++) ipv4 += numbers[i] * 256 ** (3 - i);
    let out: number[] = [];
    for (let i = 0; i < 4; i++) {
        out.unshift(ipv4 % 256);
        ipv4 = Math.floor(ipv4 / 256);
    }
    return out.join('.');
}

function parseIPv6(input: string): number[] | null {
    let address = [0, 0, 0, 0, 0, 0, 0, 0];
    let pieceIndex = 0;
    let compress: number | null = null;
    let p = 0;
    const at = (i: number): string => (i < input.length ? input[i] : '');
    const isHex = (ch: string): boolean => ch !== '' && /[0-9a-fA-F]/.test(ch);
    const isDigit = (ch: string): boolean => ch !== '' && ch >= '0' && ch <= '9';

    if (at(p) === ':') {
        if (at(p + 1) !== ':') return null;
        p += 2;
        pieceIndex++;
        compress = pieceIndex;
    }
    while (at(p) !== '') {
        if (pieceIndex === 8) return null;
        if (at(p) === ':') {
            if (compress !== null) return null;
            p++;
            pieceIndex++;
            compress = pieceIndex;
            continue;
        }
        let value = 0, length = 0;
        while (length < 4 && isHex(at(p))) {
            value = value * 16 + parseInt(at(p), 16);
            p++;
            length++;
        }
        if (at(p) === '.') {
            if (length === 0) return null;
            p -= length;
            if (pieceIndex > 6) return null;
            let numbersSeen = 0;
            while (at(p) !== '') {
                let ipv4Piece: number | null = null;
                if (numbersSeen > 0) {
                    if (at(p) === '.' && numbersSeen < 4) p++; else return null;
                }
                if (!isDigit(at(p))) return null;
                while (isDigit(at(p))) {
                    let number = parseInt(at(p), 10);
                    if (ipv4Piece === null) ipv4Piece = number;
                    else if (ipv4Piece === 0) return null;
                    else ipv4Piece = ipv4Piece * 10 + number;
                    if (ipv4Piece > 255) return null;
                    p++;
                }
                address[pieceIndex] = address[pieceIndex] * 0x100 + ipv4Piece!;
                numbersSeen++;
                if (numbersSeen === 2 || numbersSeen === 4) pieceIndex++;
            }
            if (numbersSeen !== 4) return null;
            break;
        } else if (at(p) === ':') {
            p++;
            if (at(p) === '') return null;
        } else if (at(p) !== '') {
            return null;
        }
        address[pieceIndex] = value;
        pieceIndex++;
    }
    if (compress !== null) {
        let swaps = pieceIndex - compress;
        pieceIndex = 7;
        while (pieceIndex !== 0 && swaps > 0) {
            let target = compress + swaps - 1;
            let tmp = address[pieceIndex];
            address[pieceIndex] = address[target];
            address[target] = tmp;
            pieceIndex--;
            swaps--;
        }
    } else if (pieceIndex !== 8) {
        return null;
    }
    return address;
}

function serializeIPv6(address: number[]): string {
    // The first longest run of at least two zero pieces is compressed.
    let best = -1, bestLength = 1;
    for (let i = 0; i < 8; ) {
        if (address[i] !== 0) { i++; continue; }
        let j = i;
        while (j < 8 && address[j] === 0) j++;
        if (j - i > bestLength) { best = i; bestLength = j - i; }
        i = j;
    }
    let out = '';
    let ignore0 = false;
    for (let i = 0; i < 8; i++) {
        if (ignore0 && address[i] === 0) continue;
        ignore0 = false;
        if (best === i) {
            out += i === 0 ? '::' : ':';
            ignore0 = true;
            continue;
        }
        out += address[i].toString(16);
        if (i !== 7) out += ':';
    }
    return out;
}

/** The host parser; `null` is failure. */
function parseHost(input: string, isOpaque: boolean): string | null {
    if (input.startsWith('[')) {
        if (!input.endsWith(']')) return null;
        let address = parseIPv6(input.slice(1, -1));
        return address === null ? null : '[' + serializeIPv6(address) + ']';
    }
    if (isOpaque) {
        for (let ch of input) if (isForbiddenHostCodePoint(ch.codePointAt(0)!)) return null;
        return percentEncodeString(input, c0Control);
    }
    let ascii = domainToASCII(percentDecode(input));
    if (ascii === null) return null;
    for (let ch of ascii) if (isForbiddenDomainCodePoint(ch.codePointAt(0)!)) return null;
    if (endsInANumber(ascii)) return parseIPv4(ascii);
    return ascii;
}

// ── The basic URL parser ─────────────────────────────────────────────────────

type State =
    | 'scheme start' | 'scheme' | 'no scheme' | 'special relative or authority' | 'path or authority' | 'relative'
    | 'relative slash' | 'special authority slashes' | 'special authority ignore slashes' | 'authority' | 'host'
    | 'hostname' | 'port' | 'file' | 'file slash' | 'file host' | 'path start' | 'path' | 'opaque path' | 'query'
    | 'fragment';

const isAlpha = (c: number): boolean => (c >= 0x41 && c <= 0x5a) || (c >= 0x61 && c <= 0x7a);
const isDigitCp = (c: number): boolean => c >= 0x30 && c <= 0x39;
const isWindowsDriveLetter = (s: string): boolean => /^[A-Za-z][:|]$/.test(s);
const isNormalizedWindowsDriveLetter = (s: string): boolean => /^[A-Za-z]:$/.test(s);

function startsWithWindowsDriveLetter(cps: number[], from: number): boolean {
    if (cps.length - from < 2) return false;
    if (!isAlpha(cps[from]) || (cps[from + 1] !== 0x3a && cps[from + 1] !== 0x7c)) return false;
    if (cps.length - from === 2) return true;
    let third = cps[from + 2];
    return third === 0x2f || third === 0x5c || third === 0x3f || third === 0x23;
}

function isSingleDot(s: string): boolean { return s === '.' || s.toLowerCase() === '%2e'; }
function isDoubleDot(s: string): boolean {
    s = s.toLowerCase();
    return s === '..' || s === '.%2e' || s === '%2e.' || s === '%2e%2e';
}

function shortenPath(url: UrlRecord): void {
    let path = url.path as string[];
    if (url.scheme === 'file' && path.length === 1 && isNormalizedWindowsDriveLetter(path[0])) return;
    path.pop();
}

const FAILURE = null;

/**
 * Run the basic URL parser. Without `url` a new record is returned (`null` on failure). With `url` and a state
 * override the record is changed in place and the result says whether that did not fail.
 */
function basicParse(input: string, base: UrlRecord | null, url?: UrlRecord, override?: State): UrlRecord | null {
    let record = url ?? newRecord();
    if (url === undefined) {
        input = input.replace(/^[\u0000- ]+|[\u0000- ]+$/g, '');
    }
    input = input.replace(/[\t\n\r]/g, '');

    let cps = Array.from(input, (ch) => ch.codePointAt(0)!);
    let state: State = override ?? 'scheme start';
    let buffer = '';
    let atSignSeen = false, insideBrackets = false, passwordTokenSeen = false;
    let pointer = 0;

    const remainingStartsWith = (cp: number): boolean => cps[pointer + 1] === cp;

    for (; ; pointer++) {
        let c = pointer < cps.length ? cps[pointer] : EOF;
        let ch = c === EOF ? '' : String.fromCodePoint(c);

        switch (state) {
            case 'scheme start':
                if (isAlpha(c)) {
                    buffer += ch.toLowerCase();
                    state = 'scheme';
                } else if (override === undefined) {
                    state = 'no scheme';
                    pointer--;
                } else {
                    return FAILURE;
                }
                break;

            case 'scheme':
                if (isAlpha(c) || isDigitCp(c) || c === 0x2b || c === 0x2d || c === 0x2e) {
                    buffer += ch.toLowerCase();
                } else if (c === 0x3a) {
                    if (override !== undefined) {
                        if (isSpecialScheme(record.scheme) !== isSpecialScheme(buffer)) return record;
                        if ((includesCredentials(record) || record.port !== null) && buffer === 'file') return record;
                        if (record.scheme === 'file' && record.host === '') return record;
                    }
                    record.scheme = buffer;
                    if (override !== undefined) {
                        if (record.port === SPECIAL_PORTS[record.scheme]) record.port = null;
                        return record;
                    }
                    buffer = '';
                    if (record.scheme === 'file') {
                        state = 'file';
                    } else if (isSpecial(record) && base !== null && base.scheme === record.scheme) {
                        state = 'special relative or authority';
                    } else if (isSpecial(record)) {
                        state = 'special authority slashes';
                    } else if (remainingStartsWith(0x2f)) {
                        state = 'path or authority';
                        pointer++;
                    } else {
                        record.path = '';
                        state = 'opaque path';
                    }
                } else if (override === undefined) {
                    buffer = '';
                    state = 'no scheme';
                    pointer = -1;
                } else {
                    return FAILURE;
                }
                break;

            case 'no scheme':
                if (base === null || (hasOpaquePath(base) && c !== 0x23)) return FAILURE;
                if (hasOpaquePath(base) && c === 0x23) {
                    record.scheme = base.scheme;
                    record.path = base.path;
                    record.query = base.query;
                    record.fragment = '';
                    state = 'fragment';
                } else if (base.scheme !== 'file') {
                    state = 'relative';
                    pointer--;
                } else {
                    state = 'file';
                    pointer--;
                }
                break;

            case 'special relative or authority':
                if (c === 0x2f && remainingStartsWith(0x2f)) {
                    state = 'special authority ignore slashes';
                    pointer++;
                } else {
                    state = 'relative';
                    pointer--;
                }
                break;

            case 'path or authority':
                if (c === 0x2f) {
                    state = 'authority';
                } else {
                    state = 'path';
                    pointer--;
                }
                break;

            case 'relative':
                record.scheme = base!.scheme;
                if (c === 0x2f) {
                    state = 'relative slash';
                } else if (isSpecial(record) && c === 0x5c) {
                    state = 'relative slash';
                } else {
                    record.username = base!.username;
                    record.password = base!.password;
                    record.host = base!.host;
                    record.port = base!.port;
                    record.path = (base!.path as string[]).slice();
                    record.query = base!.query;
                    if (c === 0x3f) {
                        record.query = '';
                        state = 'query';
                    } else if (c === 0x23) {
                        record.fragment = '';
                        state = 'fragment';
                    } else if (c !== EOF) {
                        record.query = null;
                        shortenPath(record);
                        state = 'path';
                        pointer--;
                    }
                }
                break;

            case 'relative slash':
                if (isSpecial(record) && (c === 0x2f || c === 0x5c)) {
                    state = 'special authority ignore slashes';
                } else if (c === 0x2f) {
                    state = 'authority';
                } else {
                    record.username = base!.username;
                    record.password = base!.password;
                    record.host = base!.host;
                    record.port = base!.port;
                    state = 'path';
                    pointer--;
                }
                break;

            case 'special authority slashes':
                if (c === 0x2f && remainingStartsWith(0x2f)) {
                    state = 'special authority ignore slashes';
                    pointer++;
                } else {
                    state = 'special authority ignore slashes';
                    pointer--;
                }
                break;

            case 'special authority ignore slashes':
                if (c !== 0x2f && c !== 0x5c) {
                    state = 'authority';
                    pointer--;
                }
                break;

            case 'authority':
                if (c === 0x40) {
                    if (atSignSeen) buffer = '%40' + buffer;
                    atSignSeen = true;
                    for (let b of buffer) {
                        let cp = b.codePointAt(0)!;
                        if (cp === 0x3a && !passwordTokenSeen) {
                            passwordTokenSeen = true;
                            continue;
                        }
                        let encoded = percentEncodeCodePoint(cp, userinfoSet);
                        if (passwordTokenSeen) record.password += encoded; else record.username += encoded;
                    }
                    buffer = '';
                } else if (c === EOF || c === 0x2f || c === 0x3f || c === 0x23 || (isSpecial(record) && c === 0x5c)) {
                    if (atSignSeen && buffer === '') return FAILURE;
                    pointer -= Array.from(buffer).length + 1;
                    buffer = '';
                    state = 'host';
                } else {
                    buffer += ch;
                }
                break;

            case 'host':
            case 'hostname':
                if (override !== undefined && record.scheme === 'file') {
                    pointer--;
                    state = 'file host';
                } else if (c === 0x3a && !insideBrackets) {
                    if (buffer === '') return FAILURE;
                    if (override === 'hostname') return FAILURE;
                    let host = parseHost(buffer, !isSpecial(record));
                    if (host === null) return FAILURE;
                    record.host = host;
                    buffer = '';
                    state = 'port';
                } else if (c === EOF || c === 0x2f || c === 0x3f || c === 0x23 || (isSpecial(record) && c === 0x5c)) {
                    pointer--;
                    if (isSpecial(record) && buffer === '') return FAILURE;
                    if (override !== undefined && buffer === '' && (includesCredentials(record) || record.port !== null)) {
                        return FAILURE;
                    }
                    let host = parseHost(buffer, !isSpecial(record));
                    if (host === null) return FAILURE;
                    record.host = host;
                    buffer = '';
                    state = 'path start';
                    if (override !== undefined) return record;
                } else {
                    if (c === 0x5b) insideBrackets = true;
                    if (c === 0x5d) insideBrackets = false;
                    buffer += ch;
                }
                break;

            case 'port':
                if (isDigitCp(c)) {
                    buffer += ch;
                } else if (c === EOF || c === 0x2f || c === 0x3f || c === 0x23 || (isSpecial(record) && c === 0x5c)
                    || override !== undefined) {
                    if (buffer !== '') {
                        let port = parseInt(buffer, 10);
                        if (port > 65535) return FAILURE;
                        record.port = port === SPECIAL_PORTS[record.scheme] ? null : port;
                        buffer = '';
                        if (override !== undefined) return record;
                    }
                    if (override !== undefined) return FAILURE;
                    state = 'path start';
                    pointer--;
                } else {
                    return FAILURE;
                }
                break;

            case 'file':
                record.scheme = 'file';
                record.host = '';
                if (c === 0x2f || c === 0x5c) {
                    state = 'file slash';
                } else if (base !== null && base.scheme === 'file') {
                    record.host = base.host;
                    record.path = (base.path as string[]).slice();
                    record.query = base.query;
                    if (c === 0x3f) {
                        record.query = '';
                        state = 'query';
                    } else if (c === 0x23) {
                        record.fragment = '';
                        state = 'fragment';
                    } else if (c !== EOF) {
                        record.query = null;
                        if (!startsWithWindowsDriveLetter(cps, pointer)) shortenPath(record);
                        else record.path = [];
                        state = 'path';
                        pointer--;
                    }
                } else {
                    state = 'path';
                    pointer--;
                }
                break;

            case 'file slash':
                if (c === 0x2f || c === 0x5c) {
                    state = 'file host';
                } else {
                    if (base !== null && base.scheme === 'file') {
                        record.host = base.host;
                        let basePath = base.path as string[];
                        if (!startsWithWindowsDriveLetter(cps, pointer) && basePath.length > 0
                            && isNormalizedWindowsDriveLetter(basePath[0])) {
                            (record.path as string[]).push(basePath[0]);
                        }
                    }
                    state = 'path';
                    pointer--;
                }
                break;

            case 'file host':
                if (c === EOF || c === 0x2f || c === 0x5c || c === 0x3f || c === 0x23) {
                    pointer--;
                    if (override === undefined && isWindowsDriveLetter(buffer)) {
                        state = 'path';
                    } else if (buffer === '') {
                        record.host = '';
                        if (override !== undefined) return record;
                        state = 'path start';
                    } else {
                        let host = parseHost(buffer, !isSpecial(record));
                        if (host === null) return FAILURE;
                        if (host === 'localhost') host = '';
                        record.host = host;
                        if (override !== undefined) return record;
                        buffer = '';
                        state = 'path start';
                    }
                } else {
                    buffer += ch;
                }
                break;

            case 'path start':
                if (isSpecial(record)) {
                    state = 'path';
                    if (c !== 0x2f && c !== 0x5c) pointer--;
                } else if (override === undefined && c === 0x3f) {
                    record.query = '';
                    state = 'query';
                } else if (override === undefined && c === 0x23) {
                    record.fragment = '';
                    state = 'fragment';
                } else if (c !== EOF) {
                    state = 'path';
                    if (c !== 0x2f) pointer--;
                } else if (override !== undefined && record.host === null) {
                    (record.path as string[]).push('');
                }
                break;

            case 'path': {
                let special = isSpecial(record);
                if (c === EOF || c === 0x2f || (special && c === 0x5c) || (override === undefined && (c === 0x3f || c === 0x23))) {
                    let path = record.path as string[];
                    let slash = c === 0x2f || (special && c === 0x5c);
                    if (isDoubleDot(buffer)) {
                        shortenPath(record);
                        if (!slash) path.push('');
                    } else if (isSingleDot(buffer) && !slash) {
                        path.push('');
                    } else if (!isSingleDot(buffer)) {
                        if (record.scheme === 'file' && path.length === 0 && isWindowsDriveLetter(buffer)) {
                            buffer = buffer[0] + ':';
                        }
                        path.push(buffer);
                    }
                    buffer = '';
                    if (c === 0x3f) {
                        record.query = '';
                        state = 'query';
                    }
                    if (c === 0x23) {
                        record.fragment = '';
                        state = 'fragment';
                    }
                } else {
                    buffer += percentEncodeCodePoint(c, pathSet);
                }
                break;
            }

            case 'opaque path':
                if (c === 0x3f) {
                    record.query = '';
                    state = 'query';
                } else if (c === 0x23) {
                    record.fragment = '';
                    state = 'fragment';
                } else if (c !== EOF) {
                    record.path += percentEncodeCodePoint(c, c0Control);
                }
                break;

            case 'query':
                if ((override === undefined && c === 0x23) || c === EOF) {
                    record.query = (record.query ?? '') + percentEncodeString(buffer, isSpecial(record) ? specialQuerySet : querySet);
                    buffer = '';
                    if (c === 0x23) {
                        record.fragment = '';
                        state = 'fragment';
                    }
                } else {
                    buffer += ch;
                }
                break;

            case 'fragment':
                if (c !== EOF) record.fragment = (record.fragment ?? '') + percentEncodeCodePoint(c, fragmentSet);
                break;
        }

        if (pointer >= cps.length) break;
    }
    return record;
}

function serializePath(url: UrlRecord): string {
    if (typeof url.path === 'string') return url.path;
    let out = '';
    for (let segment of url.path) out += '/' + segment;
    return out;
}

function serializeHost(url: UrlRecord): string {
    return (url.host ?? '') + (url.port === null ? '' : ':' + url.port);
}

function serialize(url: UrlRecord, excludeFragment = false): string {
    let out = url.scheme + ':';
    if (url.host !== null) {
        out += '//';
        if (includesCredentials(url)) {
            out += url.username;
            if (url.password !== '') out += ':' + url.password;
            out += '@';
        }
        out += serializeHost(url);
    } else if (typeof url.path !== 'string' && url.path.length > 1 && url.path[0] === '') {
        out += '/.';
    }
    out += serializePath(url);
    if (url.query !== null) out += '?' + url.query;
    if (!excludeFragment && url.fragment !== null) out += '#' + url.fragment;
    return out;
}

// ── application/x-www-form-urlencoded ────────────────────────────────────────

type Pair = [string, string];

function formEncode(input: string): string {
    let out = '';
    for (let b of codec.utf8Encode(input)) {
        if (b === 0x20) out += '+';
        else if (b === 0x2a || b === 0x2d || b === 0x2e || b === 0x5f || (b >= 0x30 && b <= 0x39)
            || (b >= 0x41 && b <= 0x5a) || (b >= 0x61 && b <= 0x7a)) out += String.fromCharCode(b);
        else out += '%' + HEX[b >> 4] + HEX[b & 15];
    }
    return out;
}

function formDecode(input: string): string {
    return percentDecode(input.replace(/\+/g, ' '));
}

function parseForm(input: string): Pair[] {
    let list: Pair[] = [];
    for (let sequence of input.split('&')) {
        if (sequence === '') continue;
        let eq = sequence.indexOf('=');
        let name = eq < 0 ? sequence : sequence.slice(0, eq);
        let value = eq < 0 ? '' : sequence.slice(eq + 1);
        list.push([formDecode(name), formDecode(value)]);
    }
    return list;
}

function serializeForm(list: Pair[]): string {
    return list.map(([name, value]) => formEncode(name) + '=' + formEncode(value)).join('&');
}

/** `USVString` conversion: lone surrogates become U+FFFD. */
function usv(value: unknown): string {
    let text = String(value);
    return text.isWellFormed() ? text : text.toWellFormed();
}

// ── URLSearchParams ──────────────────────────────────────────────────────────

/** The `URL` a `URLSearchParams` object belongs to, if any, and the other direction. */
const linkedUrl = new WeakMap<URLSearchParams, URL>();
const paramLists = new WeakMap<URLSearchParams, Pair[]>();

function listOf(params: URLSearchParams): Pair[] {
    let list = paramLists.get(params);
    if (list === undefined) throw new TypeError('Value of "this" must be of type URLSearchParams');
    return list;
}

function update(params: URLSearchParams): void {
    let url = linkedUrl.get(params);
    if (url === undefined) return;
    let serialized = serializeForm(listOf(params));
    updateQuery(url, serialized === '' ? null : serialized);
}

class ParamsIterator implements IterableIterator<unknown> {
    #params: URLSearchParams;
    #kind: 'keys' | 'values' | 'entries';
    #index = 0;

    constructor(params: URLSearchParams, kind: 'keys' | 'values' | 'entries') {
        this.#params = params;
        this.#kind = kind;
    }

    next(): IteratorResult<unknown> {
        let list = listOf(this.#params);
        if (this.#index >= list.length) return { value: undefined, done: true };
        let pair = list[this.#index++];
        let value = this.#kind === 'keys' ? pair[0] : this.#kind === 'values' ? pair[1] : [pair[0], pair[1]];
        return { value, done: false };
    }

    [Symbol.iterator](): this { return this; }
    get [Symbol.toStringTag](): string { return 'URLSearchParams Iterator'; }
}

type ParamsInit = string | Record<string, string> | Iterable<[string, string]> | URLSearchParams | undefined;

export class URLSearchParams {
    constructor(init?: ParamsInit) {
        let list: Pair[] = [];
        paramLists.set(this, list);
        if (init === undefined) return;
        if (typeof init === 'object' && init !== null) {
            if (init instanceof URLSearchParams) {
                for (let pair of listOf(init)) list.push([pair[0], pair[1]]);
            } else if (typeof (init as any)[Symbol.iterator] === 'function') {
                for (let item of init as Iterable<unknown>) {
                    if (item === null || typeof item !== 'object' || typeof (item as any)[Symbol.iterator] !== 'function') {
                        throw new TypeError('Each query pair must be an iterable [name, value] tuple');
                    }
                    let pair = [...(item as Iterable<unknown>)];
                    if (pair.length !== 2) throw new TypeError('Each query pair must be an iterable [name, value] tuple');
                    list.push([usv(pair[0]), usv(pair[1])]);
                }
            } else {
                for (let key of Reflect.ownKeys(init)) {
                    if (typeof key !== 'string') continue;
                    let descriptor = Object.getOwnPropertyDescriptor(init, key);
                    if (descriptor === undefined || !descriptor.enumerable) continue;
                    list.push([usv(key), usv((init as Record<string, unknown>)[key])]);
                }
            }
        } else if (typeof init === 'function') {
            // A function is an object without own enumerable keys: an empty record.
        } else {
            let text = usv(init);
            for (let pair of parseForm(text.startsWith('?') ? text.slice(1) : text)) list.push(pair);
        }
    }

    get size(): number { return listOf(this).length; }

    append(name: unknown, value: unknown): void {
        if (arguments.length < 2) throw new ERR_MISSING_ARGS('name', 'value');
        listOf(this).push([usv(name), usv(value)]);
        update(this);
    }

    delete(name: unknown, value?: unknown): void {
        if (arguments.length < 1) throw new ERR_MISSING_ARGS('name');
        let n = usv(name);
        let v = value === undefined ? undefined : usv(value);
        let list = listOf(this);
        for (let i = list.length - 1; i >= 0; i--) {
            if (list[i][0] === n && (v === undefined || list[i][1] === v)) list.splice(i, 1);
        }
        update(this);
    }

    get(name: unknown): string | null {
        if (arguments.length < 1) throw new ERR_MISSING_ARGS('name');
        let n = usv(name);
        for (let pair of listOf(this)) if (pair[0] === n) return pair[1];
        return null;
    }

    getAll(name: unknown): string[] {
        if (arguments.length < 1) throw new ERR_MISSING_ARGS('name');
        let n = usv(name);
        return listOf(this).filter((pair) => pair[0] === n).map((pair) => pair[1]);
    }

    has(name: unknown, value?: unknown): boolean {
        if (arguments.length < 1) throw new ERR_MISSING_ARGS('name');
        let n = usv(name);
        let v = value === undefined ? undefined : usv(value);
        return listOf(this).some((pair) => pair[0] === n && (v === undefined || pair[1] === v));
    }

    set(name: unknown, value: unknown): void {
        if (arguments.length < 2) throw new ERR_MISSING_ARGS('name', 'value');
        let n = usv(name), v = usv(value);
        let list = listOf(this);
        let found = false;
        for (let i = 0; i < list.length; i++) {
            if (list[i][0] !== n) continue;
            if (found) {
                list.splice(i, 1);
                i--;
            } else {
                list[i][1] = v;
                found = true;
            }
        }
        if (!found) list.push([n, v]);
        update(this);
    }

    sort(): void {
        let list = listOf(this);
        let indexed = list.map((pair, index) => ({ pair, index }));
        indexed.sort((a, b) => {
            // By UTF-16 code units, stable.
            if (a.pair[0] < b.pair[0]) return -1;
            if (a.pair[0] > b.pair[0]) return 1;
            return a.index - b.index;
        });
        for (let i = 0; i < indexed.length; i++) list[i] = indexed[i].pair;
        update(this);
    }

    forEach(callback: (value: string, key: string, parent: URLSearchParams) => void, thisArg?: unknown): void {
        if (typeof callback !== 'function') throw new ERR_INVALID_ARG_TYPE('callback', 'function', callback);
        let list = listOf(this);
        for (let i = 0; i < list.length; i++) callback.call(thisArg, list[i][1], list[i][0], this);
    }

    keys(): IterableIterator<string> { return new ParamsIterator(this, 'keys') as IterableIterator<string>; }
    values(): IterableIterator<string> { return new ParamsIterator(this, 'values') as IterableIterator<string>; }
    entries(): IterableIterator<[string, string]> { return new ParamsIterator(this, 'entries') as IterableIterator<[string, string]>; }
    [Symbol.iterator](): IterableIterator<[string, string]> { return this.entries(); }

    toString(): string { return serializeForm(listOf(this)); }

    get [Symbol.toStringTag](): string { return 'URLSearchParams'; }
}

// ── URL ──────────────────────────────────────────────────────────────────────

class ERR_INVALID_URL extends TypeError {
    readonly code = 'ERR_INVALID_URL';
    readonly input: string;

    constructor(input: string, base?: string) {
        super('Invalid URL');
        this.input = input;
        if (base !== undefined) (this as { base?: string }).base = base;
    }
}

const records = new WeakMap<URL, UrlRecord>();
const searchParamsOf = new WeakMap<URL, URLSearchParams>();

function recordOf(url: URL): UrlRecord {
    let record = records.get(url);
    if (record === undefined) throw new TypeError('Value of "this" must be of type URL');
    return record;
}

/** Set the query from the `URLSearchParams` object's list (the "update steps"). */
function updateQuery(url: URL, query: string | null): void {
    recordOf(url).query = query;
}

function parseOrNull(input: string, base?: string): UrlRecord | null {
    let baseRecord: UrlRecord | null = null;
    if (base !== undefined) {
        baseRecord = basicParse(base, null);
        if (baseRecord === null) return null;
    }
    return basicParse(input, baseRecord);
}

function syncSearchParams(url: URL): void {
    let params = searchParamsOf.get(url);
    if (params === undefined) return;
    let list = listOf(params);
    list.length = 0;
    for (let pair of parseForm(recordOf(url).query ?? '')) list.push(pair);
}

export class URL {
    constructor(url: unknown, base?: unknown) {
        if (arguments.length === 0) throw new ERR_MISSING_ARGS('url');
        let input = usv(url);
        let baseText = base === undefined ? undefined : usv(base);
        let record = parseOrNull(input, baseText);
        if (record === null) throw new ERR_INVALID_URL(input, baseText);
        records.set(this, record);
        let params = new URLSearchParams(record.query ?? '');
        linkedUrl.set(params, this);
        searchParamsOf.set(this, params);
    }

    static canParse(url: unknown, base?: unknown): boolean {
        if (arguments.length === 0) throw new ERR_MISSING_ARGS('url');
        return parseOrNull(usv(url), base === undefined ? undefined : usv(base)) !== null;
    }

    static parse(url: unknown, base?: unknown): URL | null {
        if (arguments.length === 0) throw new ERR_MISSING_ARGS('url');
        return URL.canParse(url, base) ? new URL(url, base) : null;
    }

    get href(): string { return serialize(recordOf(this)); }
    set href(value: string) {
        let record = basicParse(usv(value), null);
        if (record === null) throw new ERR_INVALID_URL(usv(value));
        records.set(this, record);
        syncSearchParams(this);
    }

    get origin(): string {
        let url = recordOf(this);
        if (url.scheme === 'ftp' || url.scheme === 'http' || url.scheme === 'https' || url.scheme === 'ws' || url.scheme === 'wss') {
            return url.scheme + '://' + serializeHost(url);
        }
        return 'null';
    }

    get protocol(): string { return recordOf(this).scheme + ':'; }
    set protocol(value: string) { basicParse(usv(value) + ':', null, recordOf(this), 'scheme start'); }

    get username(): string { return recordOf(this).username; }
    set username(value: string) {
        let url = recordOf(this);
        if (cannotHaveCredentialsOrPort(url)) return;
        url.username = percentEncodeString(usv(value), userinfoSet);
    }

    get password(): string { return recordOf(this).password; }
    set password(value: string) {
        let url = recordOf(this);
        if (cannotHaveCredentialsOrPort(url)) return;
        url.password = percentEncodeString(usv(value), userinfoSet);
    }

    get host(): string {
        let url = recordOf(this);
        return url.host === null ? '' : serializeHost(url);
    }
    set host(value: string) {
        let url = recordOf(this);
        if (hasOpaquePath(url)) return;
        basicParse(usv(value), null, url, 'host');
    }

    get hostname(): string { return recordOf(this).host ?? ''; }
    set hostname(value: string) {
        let url = recordOf(this);
        if (hasOpaquePath(url)) return;
        basicParse(usv(value), null, url, 'hostname');
    }

    get port(): string {
        let port = recordOf(this).port;
        return port === null ? '' : String(port);
    }
    set port(value: string) {
        let url = recordOf(this);
        if (cannotHaveCredentialsOrPort(url)) return;
        let text = usv(value);
        if (text === '') url.port = null; else basicParse(text, null, url, 'port');
    }

    get pathname(): string { return serializePath(recordOf(this)); }
    set pathname(value: string) {
        let url = recordOf(this);
        if (hasOpaquePath(url)) return;
        url.path = [];
        basicParse(usv(value), null, url, 'path start');
    }

    get search(): string {
        let query = recordOf(this).query;
        return query === null || query === '' ? '' : '?' + query;
    }
    set search(value: string) {
        let url = recordOf(this);
        let text = usv(value);
        if (text === '') {
            url.query = null;
        } else {
            url.query = '';
            basicParse(text.startsWith('?') ? text.slice(1) : text, null, url, 'query');
        }
        syncSearchParams(this);
    }

    get searchParams(): URLSearchParams { return searchParamsOf.get(this)!; }

    get hash(): string {
        let fragment = recordOf(this).fragment;
        return fragment === null || fragment === '' ? '' : '#' + fragment;
    }
    set hash(value: string) {
        let url = recordOf(this);
        let text = usv(value);
        if (text === '') {
            url.fragment = null;
            return;
        }
        url.fragment = '';
        basicParse(text.startsWith('#') ? text.slice(1) : text, null, url, 'fragment');
    }

    toString(): string { return this.href; }
    toJSON(): string { return this.href; }

    get [Symbol.toStringTag](): string { return 'URL'; }
}
