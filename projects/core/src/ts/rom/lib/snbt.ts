// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/snbt.ts — `snbt`: Minecraft's stringified NBT (what `data get` prints, what `/give` and `/summon` take), as
// Minecraft 1.21.1's TagParser reads it (the parser is Java's, shared with Lua). `parse` gives the same values as the
// `nbt` of the item / block details: every number a number, byte / int / long arrays number lists, compounds plain
// objects; `stringify` writes values back.

import { validateString } from '/rom/lib/internal/validators';
import { ERR_SNBT_SYNTAX } from '/rom/lib/internal/errors';
import native from 'internal/snbt';

/** Where a parse failed: a SyntaxError with the position (from 0) in the text. */
export const SnbtSyntaxError = ERR_SNBT_SYNTAX;

/**
 * Read SNBT text: a compound, a list, an array, a string or a number, as Minecraft 1.21.1 reads it. Throws a
 * SyntaxError (code `ERR_SNBT_SYNTAX`, with the `position`) for text Minecraft would reject. The parser is Java's
 * (`internal/snbt`), shared with Lua's `snbt.decode`.
 */
export function parse(text: string): unknown {
    validateString(text, 'text');
    let json: string;
    try {
        json = native.parse(text);
    } catch (e) {
        let error = e as { code?: string; message: string; position?: number };
        if (error.code === 'ERR_SNBT_SYNTAX') throw new ERR_SNBT_SYNTAX(error.message, error.position ?? 0);
        throw e;
    }
    return JSON.parse(json);
}

const SIMPLE_KEY = /^[0-9A-Za-z_\-.+]+$/;
const INT_MIN = -(2 ** 31);
const INT_MAX = 2 ** 31 - 1;
const LONG_MIN = -(2n ** 63n);
const LONG_MAX = 2n ** 63n - 1n;

/** A string in quotes, as Minecraft writes one: double quotes, unless the text's first quote is a double quote. */
function quote(text: string): string {
    let quoteChar: string | undefined;
    let body = '';
    for (let char of text) {
        if (char === '\\') {
            body += '\\';
        } else if (char === '"' || char === '\'') {
            quoteChar ??= char === '"' ? '\'' : '"';
            if (char === quoteChar) body += '\\';
        }
        body += char;
    }
    quoteChar ??= '"';
    return quoteChar + body + quoteChar;
}

/** How a list writes its numbers: one kind for all of them, as SNBT lists hold one type. */
function numberSuffix(numbers: readonly number[]): (n: number) => string {
    if (numbers.every((n) => Number.isInteger(n) && n >= INT_MIN && n <= INT_MAX)) return (n) => String(n);
    if (numbers.every((n) => Number.isSafeInteger(n))) return (n) => `${n}L`;
    return (n) => `${n}d`;
}

function checkFinite(n: number): void {
    if (!Number.isFinite(n)) throw new RangeError(`SNBT has no ${n}`);
}

function longText(value: bigint): string {
    if (value < LONG_MIN || value > LONG_MAX) throw new RangeError(`${value} is out of the range of a long`);
    return `${value}L`;
}

function write(value: unknown, seen: Set<object>): string {
    switch (typeof value) {
        case 'string':
            return quote(value);
        case 'boolean':
            return value ? '1b' : '0b';
        case 'number':
            checkFinite(value);
            return numberSuffix([value])(value);
        case 'bigint':
            return longText(value);
        case 'object':
            if (value === null) break;
            if (seen.has(value)) throw new TypeError('Converting a circular structure to SNBT');
            seen.add(value);
            try {
                return writeObject(value, seen);
            } finally {
                seen.delete(value);
            }
    }
    throw new TypeError(`SNBT cannot hold ${value === null ? 'null' : typeof value}`);
}

function writeObject(value: object, seen: Set<object>): string {
    if (value instanceof Int8Array || value instanceof Uint8Array) {
        return `[B;${Array.from(value, (n) => `${(n << 24) >> 24}b`).join(',')}]`;
    }
    if (value instanceof Int32Array) return `[I;${Array.from(value).join(',')}]`;
    if (value instanceof BigInt64Array) return `[L;${Array.from(value, longText).join(',')}]`;
    if (Array.isArray(value)) return writeList(value, seen);
    let entries = Object.entries(value).filter(([, v]) => v !== undefined);
    return `{${entries.map(([k, v]) => `${SIMPLE_KEY.test(k) ? k : quote(k)}:${write(v, seen)}`).join(',')}}`;
}

/** What a value becomes, for the one-type rule of lists. */
function kindOf(value: unknown): string {
    if (value === null || typeof value !== 'object') return value === null ? 'null' : typeof value;
    if (Array.isArray(value)) return 'list';
    if (value instanceof Int8Array || value instanceof Uint8Array) return 'byte array';
    if (value instanceof Int32Array) return 'int array';
    if (value instanceof BigInt64Array) return 'long array';
    return 'compound';
}

function writeList(values: readonly unknown[], seen: Set<object>): string {
    if (values.length > 0 && values.every((v) => typeof v === 'number')) {
        let numbers = values as number[];
        numbers.forEach(checkFinite);
        return `[${numbers.map(numberSuffix(numbers)).join(',')}]`;
    }
    let kinds = new Set(values.map(kindOf));
    if (kinds.size > 1) throw new TypeError(`An SNBT list holds one type, not ${[...kinds].join(' and ')}`);
    return `[${values.map((v) => write(v, seen)).join(',')}]`;
}

/**
 * Write a value as SNBT: objects as compounds, arrays as lists (of one type: numbers all as ints, longs or doubles),
 * strings quoted, booleans as bytes, bigints as longs, Int8Array / Uint8Array / Int32Array / BigInt64Array as byte /
 * int / long arrays. Properties that are undefined are left out; null, functions and cycles throw a TypeError.
 */
export function stringify(value: unknown): string {
    return write(value, new Set());
}

// The exports implement the module's public type (types/snbt.d.ts).
type Exports<T extends SnbtModule> = T;
type _Exports = Exports<typeof import('/rom/lib/snbt')>;
