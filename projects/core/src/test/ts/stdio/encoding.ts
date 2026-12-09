// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The Encoding API (TextEncoder, TextDecoder), atob / btoa and the ES2026 Uint8Array base64 / hex methods (#67,
// 17.5). Run by StdioLibraryTest.

import * as prelude from './prelude';

const eq = prelude.eq, throws = prelude.throws;

function bytes(...values: number[]): Uint8Array { return new Uint8Array(values); }

function same(actual: Uint8Array, expected: number[], message?: string): void {
    eq(Array.prototype.join.call(actual, ','), expected.join(','), message);
}

// The globals are lazy accessors that turn into plain values on first use, and not enumerable.
const lazyDescriptor = Object.getOwnPropertyDescriptor(globalThis, 'TextEncoder')!;
eq(typeof lazyDescriptor.get, 'function', 'TextEncoder is lazy');
eq(lazyDescriptor.enumerable, false);
const encoder = new TextEncoder();
eq(typeof Object.getOwnPropertyDescriptor(globalThis, 'TextEncoder')!.value, 'function', 'then a plain value');
eq(typeof Object.getOwnPropertyDescriptor(globalThis, 'TextDecoder')!.get, 'function', 'the others stay lazy');
eq(typeof (globalThis as any).Buffer, 'undefined', 'there is no Node Buffer');

// The lazy ES2026 methods: overwriting one on an instance before its first use must not change the prototype's.
// GraalJS has them natively (no lazy accessor to check).
const lazyProto = Uint8Array.prototype as any;
if ((requireInternal('internal/kernel') as { engine(): string }).engine() === 'rhino') {
    eq(typeof Object.getOwnPropertyDescriptor(lazyProto, 'toBase64')!.get, 'function', 'toBase64 starts lazy');
    let patched: any = new Uint8Array([1]);
    patched.toBase64 = function () { return 'mine'; };
    eq(patched.toBase64(), 'mine');
    eq(Object.prototype.hasOwnProperty.call(patched, 'toBase64'), true, 'an own property');
    eq(typeof Object.getOwnPropertyDescriptor(lazyProto, 'toBase64')!.get, 'function', 'the prototype is still lazy');
}

// ── TextEncoder ──
eq(encoder.encoding, 'utf-8');
same(encoder.encode(), []);
same(encoder.encode(''), []);
same(encoder.encode('a€😀'), [0x61, 0xe2, 0x82, 0xac, 0xf0, 0x9f, 0x98, 0x80]);
same(encoder.encode('\ud800'), [0xef, 0xbf, 0xbd], 'a lone surrogate becomes U+FFFD');
same(encoder.encode(String(12)), [0x31, 0x32]);
eq(encoder.encode('x') instanceof Uint8Array, true);

let target = new Uint8Array(3);
let result = encoder.encodeInto('a€b', target);
eq(result.read + ',' + result.written, '1,1', 'a character that does not fit is not split');
target = new Uint8Array(6);
result = encoder.encodeInto('a€b', target);
eq(result.read + ',' + result.written, '3,5');
same(target, [0x61, 0xe2, 0x82, 0xac, 0x62, 0]);
result = encoder.encodeInto('😀', new Uint8Array(3));
eq(result.read + ',' + result.written, '0,0', 'a surrogate pair is not split');
result = encoder.encodeInto('😀x', new Uint8Array(5));
eq(result.read + ',' + result.written, '3,5');
throws(function () { encoder.encodeInto(5 as any, new Uint8Array(1)); }, 'ERR_INVALID_ARG_TYPE');
throws(function () { encoder.encodeInto('a', [] as any); }, 'ERR_INVALID_ARG_TYPE');

// ── TextDecoder ──
let decoder = new TextDecoder();
eq(decoder.encoding, 'utf-8');
eq(decoder.fatal, false);
eq(decoder.ignoreBOM, false);
eq(decoder.decode(), '');
eq(decoder.decode(bytes(0x61, 0xe2, 0x82, 0xac, 0xf0, 0x9f, 0x98, 0x80)), 'a€😀');
eq(decoder.decode(bytes(0xef, 0xbb, 0xbf, 0x61)), 'a', 'the BOM is dropped');
eq(decoder.decode(bytes(0xff, 0x61)), '�a');
eq(decoder.decode(bytes(0xe2, 0x82)), '�', 'an incomplete sequence at the end');
eq(new TextDecoder('utf8', { ignoreBOM: true }).decode(bytes(0xef, 0xbb, 0xbf, 0x61)), '﻿a');
eq(new TextDecoder(' UTF-8 ').encoding, 'utf-8', 'labels are trimmed and case-insensitive');
eq(new TextDecoder('unicode-1-1-utf-8').encoding, 'utf-8');

// Any view or buffer works, over exactly the bytes it covers.
let backing = new Uint8Array([0, 0x68, 0x69, 0]);
eq(decoder.decode(backing.subarray(1, 3)), 'hi');
eq(decoder.decode(backing.buffer.slice(1, 3)), 'hi');
eq(decoder.decode(new DataView(backing.buffer, 1, 2)), 'hi');
eq(decoder.decode(new Uint16Array([0x6968])), 'hi');
throws(function () { decoder.decode('hi' as any); }, 'ERR_INVALID_ARG_TYPE');

// fatal
let fatal = new TextDecoder('utf-8', { fatal: true });
eq(fatal.fatal, true);
let error = throws(function () { fatal.decode(bytes(0xff)); }, 'ERR_ENCODING_INVALID_ENCODED_DATA');
eq(error instanceof TypeError, true, 'fatal errors are TypeErrors');
eq(fatal.decode(bytes(0x61)), 'a', 'the decoder works after an error');

// streaming: a character may be split between chunks
let streaming = new TextDecoder();
eq(streaming.decode(bytes(0xe2, 0x82), { stream: true }), '');
eq(streaming.decode(bytes(0xac, 0x61), { stream: true }), '€a');
eq(streaming.decode(bytes(0xf0, 0x9f), { stream: true }), '');
eq(streaming.decode(bytes(0x98, 0x80)), '😀');
eq(streaming.decode(bytes(0xe2), { stream: true }), '');
eq(streaming.decode(), '�', 'the end of the stream flushes an incomplete sequence');
eq(streaming.decode(bytes(0x61)), 'a', 'and starts a new stream');
let bom = new TextDecoder();
eq(bom.decode(bytes(0xef), { stream: true }), '');
eq(bom.decode(bytes(0xbb, 0xbf, 0x62), { stream: true }), 'b', 'a BOM split between chunks is dropped');
eq(bom.decode(bytes(0xef, 0xbb, 0xbf, 0x63), { stream: true }), '\ufeffc', 'but only at the start');
let fatalStream = new TextDecoder('utf-8', { fatal: true });
fatalStream.decode(bytes(0xe2), { stream: true });
throws(function () { fatalStream.decode(); }, 'ERR_ENCODING_INVALID_ENCODED_DATA');

// windows-1252 (latin1, iso-8859-1 and ascii are labels of it in the Encoding Standard)
for (let label of ['latin1', 'ISO-8859-1', 'ascii', 'us-ascii', 'windows-1252', 'cp1252', 'l1']) {
    eq(new TextDecoder(label).encoding, 'windows-1252', label);
}
let latin = new TextDecoder('latin1');
eq(latin.decode(bytes(0x68, 0xe9, 0x80, 0xff)), 'hé€ÿ');
throws(function () { new TextDecoder('utf-16le'); }, 'ERR_ENCODING_NOT_SUPPORTED');
throws(function () { new TextDecoder('nonsense'); }, 'ERR_ENCODING_NOT_SUPPORTED');
eq(Object.prototype.toString.call(decoder), '[object TextDecoder]');

// round trip of everything the BMP and beyond has to say
let text = '';
for (let cp = 0x20; cp < 0x3000; cp += 7) text += String.fromCodePoint(cp);
text += '😀 \u{10ffff}';
eq(decoder.decode(encoder.encode(text)), text, 'round trip');

// ── btoa / atob ──
eq(btoa(''), '');
eq(btoa('hello'), 'aGVsbG8=');
eq(btoa('\xff\xfe'), '//4=');
eq(btoa(String(12)), 'MTI=');
eq(btoa(null as any), 'bnVsbA==');
let invalid: any = throws(function () { btoa('€'); });
eq(invalid instanceof DOMException, true);
eq(invalid.name, 'InvalidCharacterError');
eq(invalid.code, 5);
throws(function () { (btoa as any)(); });

eq(atob(''), '');
eq(atob('aGVsbG8='), 'hello');
eq(atob('aGVsbG8'), 'hello', 'padding is optional');
eq(atob(' aGV\nsbG 8= '), 'hello', 'ASCII whitespace is ignored');
eq(atob('//4='), '\xff\xfe');
for (let bad of ['a', 'aGVsb', 'aGV=bG8=', '-_8=', 'aGVs*G8=', 'aGVsbG8=x']) {
    let e: any = throws(function () { atob(bad); }, undefined, 'atob ' + JSON.stringify(bad));
    eq(e instanceof DOMException && e.name, 'InvalidCharacterError');
}
let binary = '';
for (let i = 0; i < 256; i++) binary += String.fromCharCode(i);
eq(atob(btoa(binary)), binary, 'all 256 byte values');

// ── Uint8Array base64 / hex (ES2026) ──
const hello = bytes(72, 101, 108, 108, 111);
eq(hello.toBase64(), 'SGVsbG8=');
eq(hello.toBase64({ omitPadding: true }), 'SGVsbG8');
eq(bytes(0xfb, 0xff).toBase64(), '+/8=');
eq(bytes(0xfb, 0xff).toBase64({ alphabet: 'base64url' }), '-_8=');
eq(bytes(0xfb, 0xff).toBase64({ alphabet: 'base64url', omitPadding: true }), '-_8');
eq(bytes().toBase64(), '');
eq(hello.toHex(), '48656c6c6f');
eq(bytes(0, 255, 16).toHex(), '00ff10');
throws(function () { hello.toBase64({ alphabet: 'base32' as any }); });
throws(function () { hello.toBase64(5 as any); });
throws(function () { Uint8Array.prototype.toHex.call([1, 2]); });
throws(function () { Uint8Array.prototype.toHex.call(new Uint16Array(1)); });

same(Uint8Array.fromBase64('SGVsbG8='), [72, 101, 108, 108, 111]);
same(Uint8Array.fromBase64('SGVsbG8'), [72, 101, 108, 108, 111], 'loose: no padding');
same(Uint8Array.fromBase64(' SGVs\tbG8= '), [72, 101, 108, 108, 111], 'whitespace is ignored');
same(Uint8Array.fromBase64('-_8=', { alphabet: 'base64url' }), [0xfb, 0xff]);
throws(function () { Uint8Array.fromBase64('-_8='); }, undefined, 'the url alphabet is not the default');
same(Uint8Array.fromBase64('SGVsbG8', { lastChunkHandling: 'stop-before-partial' }), [72, 101, 108], 'stop before the partial chunk');
for (let [text, options] of [['SGVsbG8', { lastChunkHandling: 'strict' }], ['SGVsbG9=', { lastChunkHandling: 'strict' }], ['SGV$', {}], ['S', {}]] as const) {
    let e = throws(function () { Uint8Array.fromBase64(text, options as any); }, undefined, 'fromBase64 ' + text);
    eq(e instanceof SyntaxError, true, 'invalid text is a SyntaxError');
}
throws(function () { Uint8Array.fromBase64(5 as any); });
throws(function () { Uint8Array.fromBase64('AA==', { alphabet: 'hex' as any }); });
throws(function () { Uint8Array.fromBase64('AA==', { lastChunkHandling: 'whatever' as any }); });

same(Uint8Array.fromHex('48656C6c6f'), [72, 101, 108, 108, 111], 'either case');
same(Uint8Array.fromHex(''), []);
for (let bad of ['abc', 'zz', '4 8']) {
    eq(throws(function () { Uint8Array.fromHex(bad); }, undefined, 'fromHex ' + bad) instanceof SyntaxError, true);
}
throws(function () { Uint8Array.fromHex(12 as any); });

let into = new Uint8Array(3);
let progress = into.setFromBase64('SGVsbG8=');
eq(progress.read + ',' + progress.written, '4,3', 'setFromBase64 stops when the array is full');
same(into, [72, 101, 108]);
into = new Uint8Array(8);
progress = into.setFromBase64('SGVsbG8=');
eq(progress.read + ',' + progress.written, '8,5');
same(into, [72, 101, 108, 108, 111, 0, 0, 0]);
into = new Uint8Array(4);
progress = into.setFromHex('48656c6c6f');
eq(progress.read + ',' + progress.written, '8,4');
same(into, [72, 101, 108, 108]);
throws(function () { new Uint8Array(4).setFromHex('4'); });

// round trips of every byte, in every way
let all = new Uint8Array(256);
for (let i = 0; i < 256; i++) all[i] = i;
same(Uint8Array.fromBase64(all.toBase64()), Array.from(all));
same(Uint8Array.fromBase64(all.toBase64({ alphabet: 'base64url', omitPadding: true }), { alphabet: 'base64url' }), Array.from(all));
same(Uint8Array.fromHex(all.toHex()), Array.from(all));
eq(atob(all.toBase64()), binary, 'atob agrees with toBase64');

// ── review fixes ──
// setFromHex decodes up to the first bad digit, writing what came before it
let hexTarget = new Uint8Array(2);
let hexProgress = hexTarget.setFromHex('4142zz');
eq(hexProgress.read + ',' + hexProgress.written, '4,2', 'the bad digits are beyond what fits: no error');
same(hexTarget, [0x41, 0x42]);
hexTarget = new Uint8Array(4);
throws(function () { hexTarget.setFromHex('4142zz'); });
same(hexTarget, [0x41, 0x42, 0, 0], 'the valid bytes before the error were written');
throws(function () { new Uint8Array(2).setFromHex('414'); });

// errors live in internal/errors
eq((require('/rom/lib/internal/errors') as any).ERR_ENCODING_NOT_SUPPORTED.name, 'ERR_ENCODING_NOT_SUPPORTED');

eq(new Uint8Array([72]).toBase64(), 'SA==', 'other arrays have the real method');
eq(typeof Uint8Array.fromBase64, 'function');
