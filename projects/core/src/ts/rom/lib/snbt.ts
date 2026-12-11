// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/snbt.ts — `snbt`: Minecraft's stringified NBT (what `data get` prints, what `/give` and `/summon` take), as
// Minecraft 1.21.1's TagParser reads it. `parse` gives the same values as the `nbt` of the item / block details: every
// number a number, byte / int / long arrays number lists, compounds plain objects; `stringify` writes values back.

import { validateString } from '/rom/lib/internal/validators';
import { ERR_SNBT_SYNTAX } from '/rom/lib/internal/errors';

/** Where a parse failed: a SyntaxError with the position (from 0) in the text. */
export const SnbtSyntaxError = ERR_SNBT_SYNTAX;

type Kind = 'byte' | 'short' | 'int' | 'long' | 'float' | 'double' | 'string' | 'list' | 'compound'
    | 'byte_array' | 'int_array' | 'long_array';

interface Tag {
    kind: Kind;
    value: unknown;
}

const NUMBER_SUFFIXED = /^[-+]?(?:[0-9]+[.]?|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?$/i;
const DOUBLE_UNSUFFIXED = /^[-+]?(?:[0-9]+[.]|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?$/i;
const WHOLE = /^[-+]?(?:0|[1-9][0-9]*)$/;
const UNQUOTED_CHAR = /^[0-9A-Za-z_\-.+]$/;
// Java's Character.isWhitespace: ASCII whitespace, the file / group / record / unit separators and the Unicode
// space separators except the no-break ones.
function isWhitespace(char: string): boolean {
    let code = char.charCodeAt(0);
    return (code >= 0x09 && code <= 0x0d) || code === 0x20 || (code >= 0x1c && code <= 0x1f) || code === 0x1680
        || (code >= 0x2000 && code <= 0x2006) || (code >= 0x2008 && code <= 0x200a) || code === 0x2028
        || code === 0x2029 || code === 0x205f || code === 0x3000;
}

const INTEGER_RANGES = {
    byte: [-(2n ** 7n), 2n ** 7n - 1n],
    short: [-(2n ** 15n), 2n ** 15n - 1n],
    int: [-(2n ** 31n), 2n ** 31n - 1n],
    long: [-(2n ** 63n), 2n ** 63n - 1n],
} as const;
const INTEGER_SUFFIXES: Record<string, 'byte' | 'short' | 'long'> = { b: 'byte', s: 'short', l: 'long' };

/** A whole number of `kind`, or undefined when `text` is out of its range (Minecraft then reads a string). */
function integer(text: string, kind: keyof typeof INTEGER_RANGES): Tag | undefined {
    let value = BigInt(text.replace(/^\+/, ''));
    let [min, max] = INTEGER_RANGES[kind];
    return value < min || value > max ? undefined : { kind, value: Number(value) };
}

/** An unquoted word as Minecraft types it: a number with or without its suffix, true / false, else a string. */
function typed(word: string): Tag {
    let last = word.slice(-1).toLowerCase();
    let body = word.slice(0, -1);
    if (last === 'f' && NUMBER_SUFFIXED.test(body)) return { kind: 'float', value: Math.fround(Number(body)) };
    let suffixed = INTEGER_SUFFIXES[last];
    if (suffixed !== undefined && WHOLE.test(body)) return integer(body, suffixed) ?? { kind: 'string', value: word };
    if (WHOLE.test(word)) return integer(word, 'int') ?? { kind: 'string', value: word };
    if (last === 'd' && NUMBER_SUFFIXED.test(body)) return { kind: 'double', value: Number(body) };
    if (DOUBLE_UNSUFFIXED.test(word)) return { kind: 'double', value: Number(word) };
    if (word.toLowerCase() === 'true') return { kind: 'byte', value: 1 };
    if (word.toLowerCase() === 'false') return { kind: 'byte', value: 0 };
    return { kind: 'string', value: word };
}

const ARRAY_KINDS: Record<string, [Kind, Kind]> = { B: ['byte_array', 'byte'], I: ['int_array', 'int'], L: ['long_array', 'long'] };

class Parser {
    #text: string;
    #at = 0;

    constructor(text: string) {
        this.#text = text;
    }

    #fail(message: string, at = this.#at): never {
        throw new ERR_SNBT_SYNTAX(message, at);
    }

    #canRead(n = 1): boolean {
        return this.#at + n <= this.#text.length;
    }

    #peek(offset = 0): string {
        return this.#text.charAt(this.#at + offset);
    }

    #skipWhitespace(): void {
        while (this.#canRead() && isWhitespace(this.#peek())) this.#at++;
    }

    #expect(char: string): void {
        this.#skipWhitespace();
        if (this.#peek() !== char) this.#fail(`Expected '${char}'`);
        this.#at++;
    }

    #unquoted(): string {
        let start = this.#at;
        while (this.#canRead() && UNQUOTED_CHAR.test(this.#peek())) this.#at++;
        return this.#text.slice(start, this.#at);
    }

    /** A quoted string: only the quote and the backslash can be escaped. */
    #quoted(): string {
        let quote = this.#text[this.#at++];
        let result = '';
        while (this.#canRead()) {
            let char = this.#text[this.#at++];
            if (char === '\\') {
                let escaped = this.#peek();
                if (escaped !== quote && escaped !== '\\') this.#fail('Invalid escape sequence');
                result += escaped;
                this.#at++;
            } else if (char === quote) {
                return result;
            } else {
                result += char;
            }
        }
        return this.#fail('Unclosed quoted string');
    }

    #isQuote(char: string): boolean {
        return char === '"' || char === '\'';
    }

    /** One value and nothing after it. */
    parseAll(): Tag {
        let tag = this.#value();
        this.#skipWhitespace();
        if (this.#canRead()) this.#fail('Unexpected trailing data');
        return tag;
    }

    #value(): Tag {
        this.#skipWhitespace();
        if (!this.#canRead()) this.#fail('Expected value');
        let char = this.#peek();
        if (char === '{') return this.#compound();
        if (char === '[') {
            return this.#canRead(3) && !this.#isQuote(this.#peek(1)) && this.#peek(2) === ';' ? this.#array() : this.#list();
        }
        if (this.#isQuote(char)) return { kind: 'string', value: this.#quoted() };
        let start = this.#at;
        let word = this.#unquoted();
        if (word === '') this.#fail('Expected value', start);
        return typed(word);
    }

    /** Skip a separator: true if there was one (a trailing one before the closing bracket is allowed). */
    #separator(): boolean {
        this.#skipWhitespace();
        if (this.#peek() !== ',') return false;
        this.#at++;
        this.#skipWhitespace();
        return true;
    }

    #compound(): Tag {
        this.#expect('{');
        let result: Record<string, unknown> = {};
        this.#skipWhitespace();
        while (this.#canRead() && this.#peek() !== '}') {
            let start = this.#at;
            this.#skipWhitespace();
            if (!this.#canRead()) this.#fail('Expected key');
            let key = this.#isQuote(this.#peek()) ? this.#quoted() : this.#unquoted();
            if (key === '') this.#fail('Expected key', start);
            this.#expect(':');
            Object.defineProperty(result, key, { value: this.#value().value, writable: true, enumerable: true, configurable: true });
            if (!this.#separator()) break;
            if (!this.#canRead()) this.#fail('Expected key');
        }
        this.#expect('}');
        return { kind: 'compound', value: result };
    }

    #list(): Tag {
        this.#expect('[');
        this.#skipWhitespace();
        if (!this.#canRead()) this.#fail('Expected value');
        let values: unknown[] = [];
        let kind: Kind | undefined;
        while (this.#peek() !== ']') {
            let start = this.#at;
            let tag = this.#value();
            if (kind === undefined) kind = tag.kind;
            else if (tag.kind !== kind) this.#fail(`Can't insert ${tag.kind} into a list of ${kind}`, start);
            values.push(tag.value);
            if (!this.#separator()) break;
            if (!this.#canRead()) this.#fail('Expected value');
        }
        this.#expect(']');
        return { kind: 'list', value: values };
    }

    #array(): Tag {
        this.#expect('[');
        let start = this.#at;
        let type = this.#peek();
        this.#at += 2;
        this.#skipWhitespace();
        if (!this.#canRead()) this.#fail('Expected value');
        let kinds = ARRAY_KINDS[type];
        if (kinds === undefined) this.#fail(`Invalid array type '${type}'`, start);
        let [arrayKind, elementKind] = kinds;
        let values: number[] = [];
        while (this.#peek() !== ']') {
            let at = this.#at;
            let tag = this.#value();
            if (tag.kind !== elementKind) this.#fail(`Can't insert ${tag.kind} into ${arrayKind}`, at);
            values.push(tag.value as number);
            if (!this.#separator()) break;
            if (!this.#canRead()) this.#fail('Expected value');
        }
        this.#expect(']');
        return { kind: arrayKind, value: values };
    }
}

/**
 * Read SNBT text: a compound, a list, an array, a string or a number, as Minecraft 1.21.1 reads it. Throws a
 * SyntaxError (code `ERR_SNBT_SYNTAX`, with the `position`) for text Minecraft would reject.
 */
export function parse(text: string): unknown {
    validateString(text, 'text');
    return new Parser(text).parseAll().value;
}

const SIMPLE_KEY = /^[0-9A-Za-z_\-.+]+$/;
const INT_MIN = -(2 ** 31);
const INT_MAX = 2 ** 31 - 1;
const [LONG_MIN, LONG_MAX] = INTEGER_RANGES.long;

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
