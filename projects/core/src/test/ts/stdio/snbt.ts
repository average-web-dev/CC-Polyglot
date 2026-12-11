// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The snbt module: Minecraft 1.21.1's stringified NBT, read and written. Run by StdioLibraryTest.

import * as prelude from './prelude';
import * as snbt from 'snbt';

const eq = prelude.eq, throws = prelude.throws;
const json = (value: unknown): string => JSON.stringify(value);
const parsed = (text: string): string => json(snbt.parse(text));

eq((require('node:snbt') as SnbtModule).parse, snbt.parse, 'a ROM core module');

// ── numbers: the suffix is the type; every one comes back as a number ──
eq(snbt.parse('1b'), 1);
eq(snbt.parse('-3S'), -3, 'suffixes in either case');
eq(snbt.parse('42'), 42);
eq(snbt.parse('+7'), 7);
eq(snbt.parse('9000000000L'), 9000000000);
eq(snbt.parse('1.5f'), 1.5);
eq(snbt.parse('0.1f'), Math.fround(0.1), 'a float is rounded to 32 bits');
eq(snbt.parse('0.1'), 0.1, 'a decimal point makes a double');
eq(snbt.parse('2d'), 2);
eq(snbt.parse('1.e2'), 100);
eq(snbt.parse('.5e-1D'), 0.05);
eq(snbt.parse('true'), 1, 'true and false are bytes');
eq(snbt.parse('FALSE'), 0);
// Out of a type's range, or not quite a number: a string, as in Minecraft.
eq(snbt.parse('128b'), '128b');
eq(snbt.parse('2147483648'), '2147483648');
eq(snbt.parse('9223372036854775808L'), '9223372036854775808L');
eq(snbt.parse('007'), '007', 'no leading zeros');
eq(snbt.parse('1e5'), '1e5', 'an exponent needs a decimal point or a suffix');
eq(snbt.parse('minecraft.stone'), 'minecraft.stone');

// ── strings ──
eq(snbt.parse('"a b"'), 'a b');
eq(snbt.parse("'say \"hi\"'"), 'say "hi"');
eq(snbt.parse('"back\\\\slash \\"q\\""'), 'back\\slash "q"');
eq(throws(() => snbt.parse('"\\n"'), 'ERR_SNBT_SYNTAX').message, 'Invalid escape sequence at position 2');
throws(() => snbt.parse('"open'), 'ERR_SNBT_SYNTAX');

// ── compounds, lists, arrays ──
eq(parsed('{id:"minecraft:stone", Count: 3b, tag:{Damage:0}}'), '{"id":"minecraft:stone","Count":3,"tag":{"Damage":0}}');
eq(parsed(' { "a key" : 1 , } '), '{"a key":1}', 'quoted keys, whitespace and a trailing comma');
eq(parsed('{}'), '{}');
eq(parsed('[1, 2, 3]'), '[1,2,3]');
eq(parsed('[]'), '[]');
eq(parsed('[{a:1},{}]'), '[{"a":1},{}]');
eq(parsed('[[1],["x"]]'), '[[1],["x"]]', 'a list of lists may mix inner types');
eq(parsed('[B; 1b, -2b]'), '[1,-2]');
eq(parsed('[I;]'), '[]');
eq(parsed('[L; 1L, 2L]'), '[1,2]');
let proto = snbt.parse('{__proto__: 1}') as Record<string, unknown>;
eq(Object.getPrototypeOf(proto), Object.prototype, 'a __proto__ key is an own property');
eq(Object.keys(proto).join(), '__proto__');

// ── what Minecraft rejects ──
eq(throws(() => snbt.parse('[1, 2b]'), 'ERR_SNBT_SYNTAX').message, "Can't insert byte into a list of int at position 4");
eq(throws(() => snbt.parse('[B; 1, 2]'), 'ERR_SNBT_SYNTAX').message, "Can't insert int into byte_array at position 4");
eq(throws(() => snbt.parse('[X; 1]'), 'ERR_SNBT_SYNTAX').message, "Invalid array type 'X' at position 1");
eq(throws(() => snbt.parse('{a:1} x'), 'ERR_SNBT_SYNTAX').message, 'Unexpected trailing data at position 6');
eq(throws(() => snbt.parse('{"":1}'), 'ERR_SNBT_SYNTAX').message, 'Expected key at position 1');
eq(throws(() => snbt.parse('{a 1}'), 'ERR_SNBT_SYNTAX').message, "Expected ':' at position 3");
eq(throws(() => snbt.parse(''), 'ERR_SNBT_SYNTAX').message, 'Expected value at position 0');
let error = throws(() => snbt.parse('[1,'), 'ERR_SNBT_SYNTAX');
eq(error instanceof SyntaxError, true);
eq(error instanceof snbt.SnbtSyntaxError, true);
eq((error as unknown as SnbtSyntaxError).position, 3);
throws(() => snbt.parse(42 as unknown as string), 'ERR_INVALID_ARG_TYPE');

// ── stringify: what Minecraft reads back ──
eq(snbt.stringify({ id: 'minecraft:stone', Count: 3, tag: { 'display name': 'x' } }),
    '{id:"minecraft:stone",Count:3,tag:{"display name":"x"}}');
eq(snbt.stringify('say "hi"'), "'say \"hi\"'", 'the other quote when the text starts with a double quote');
eq(snbt.stringify("it's"), '"it\'s"');
eq(snbt.stringify('a\\b'), '"a\\\\b"');
eq(snbt.stringify(true), '1b');
eq(snbt.stringify(1.5), '1.5d');
eq(snbt.stringify(2 ** 40), '1099511627776L');
eq(snbt.stringify(2n ** 62n), '4611686018427387904L');
eq(snbt.stringify([1, 2.5]), '[1d,2.5d]', 'a list holds one number type');
eq(snbt.stringify([1, 2 ** 40]), '[1L,1099511627776L]');
eq(snbt.stringify(new Uint8Array([1, 255])), '[B;1b,-1b]');
eq(snbt.stringify(new Int32Array([7])), '[I;7]');
eq(snbt.stringify(new BigInt64Array([3n])), '[L;3L]');
eq(snbt.stringify({ a: undefined, b: 1 }), '{b:1}', 'undefined properties are left out');
throws(() => snbt.stringify(null));
throws(() => snbt.stringify(['a', 1]));
throws(() => snbt.stringify(Number.NaN));
let cycle: Record<string, unknown> = {};
cycle.self = cycle;
throws(() => snbt.stringify(cycle));

// Round trips.
for (let text of ['{a:1,b:[1d,2.5d],c:"x y",d:{e:[B;1b]}}', '[[1,2],[3]]', '{"a b":\'q"\'}']) {
    eq(snbt.stringify(snbt.parse(text)), text.replace('[B;1b]', '[1]'), 'round trip: ' + text);
}

export {};
