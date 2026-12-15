// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/url.ts — the WHATWG URL Standard: `URL` and `URLSearchParams`. The parser, its setters' state
// overrides, the serializer and `application/x-www-form-urlencoded` are Java's (`internal/url`, shared with Lua's
// `url`, 20.L L6c); a `URL` keeps its parts and changes go through its `href`. Installed lazily by
// /rom/lib/internal/globals.
//
// Differences: host names are mapped to ASCII with NFKC + lower-casing + Punycode instead of the full UTS #46 tables
// (so exotic mappings and the bidi / joiner checks are missing), and blob URLs are not special.

import native from 'internal/url';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_URL, ERR_MISSING_ARGS } from '/rom/lib/internal/errors';

type Pair = [string, string];

function parseForm(input: string): Pair[] {
    return native.parseForm(input).map((pair) => [pair.name, pair.value]);
}

function serializeForm(list: Pair[]): string {
    return list.map(([name, value]) => native.formEncode(name) + '=' + native.formEncode(value)).join('&');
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

const records = new WeakMap<URL, UrlNativeParts>();
const searchParamsOf = new WeakMap<URL, URLSearchParams>();

function recordOf(url: URL): UrlNativeParts {
    let record = records.get(url);
    if (record === undefined) throw new TypeError('Value of "this" must be of type URL');
    return record;
}

/** Set the query from the `URLSearchParams` object's list (the "update steps"). */
function updateQuery(url: URL, query: string | null): void {
    records.set(url, native.set(recordOf(url).href, 'query', query ?? ''));
}

function parseOrNull(input: string, base?: string): UrlNativeParts | null {
    return native.parse(input, base) ?? null;
}

function syncSearchParams(url: URL): void {
    let params = searchParamsOf.get(url);
    if (params === undefined) return;
    let list = listOf(params);
    list.length = 0;
    for (let pair of parseForm(recordOf(url).query ?? '')) list.push(pair);
}

/** Apply a setter of the standard (Java's) to the URL. */
function setComponent(url: URL, component: UrlNativeComponent, value: unknown): void {
    records.set(url, native.set(recordOf(url).href, component, usv(value)));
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

    get href(): string { return recordOf(this).href; }
    set href(value: string) {
        let record = parseOrNull(usv(value));
        if (record === null) throw new ERR_INVALID_URL(usv(value));
        records.set(this, record);
        syncSearchParams(this);
    }

    get origin(): string { return recordOf(this).origin; }

    get protocol(): string { return recordOf(this).protocol; }
    set protocol(value: string) { setComponent(this, 'protocol', value); }

    get username(): string { return recordOf(this).username; }
    set username(value: string) { setComponent(this, 'username', value); }

    get password(): string { return recordOf(this).password; }
    set password(value: string) { setComponent(this, 'password', value); }

    get host(): string { return recordOf(this).host; }
    set host(value: string) { setComponent(this, 'host', value); }

    get hostname(): string { return recordOf(this).hostname; }
    set hostname(value: string) { setComponent(this, 'hostname', value); }

    get port(): string { return recordOf(this).port; }
    set port(value: string) { setComponent(this, 'port', value); }

    get pathname(): string { return recordOf(this).pathname; }
    set pathname(value: string) { setComponent(this, 'pathname', value); }

    get search(): string { return recordOf(this).search; }
    set search(value: string) {
        setComponent(this, 'search', value);
        syncSearchParams(this);
    }

    get searchParams(): URLSearchParams { return searchParamsOf.get(this)!; }

    get hash(): string { return recordOf(this).hash; }
    set hash(value: string) { setComponent(this, 'hash', value); }

    toString(): string { return this.href; }
    toJSON(): string { return this.href; }

    get [Symbol.toStringTag](): string { return 'URL'; }
}
