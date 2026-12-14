// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/util/mime.ts — Node's util.MIMEType / util.MIMEParams: the WHATWG MIME Sniffing standard's
// "parse a MIME type" (Java's, `internal/url`, shared with Lua's `http.parseContentType`) and "serialize a MIME type".
//
//   const mime = new MIMEType('text/html; charset="utf-8"');
//   mime.essence;               // 'text/html'
//   mime.params.get('charset'); // 'utf-8'
//   String(mime);               // 'text/html;charset=utf-8'

import native from 'internal/url';
import { ERR_INVALID_ARG_TYPE } from '/rom/lib/internal/errors';

const TOKEN = /^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$/;
const QUOTED_STRING_CHARS = /^[\t\u0020-\u007e\u0080-\u00ff]*$/;

class ERR_INVALID_MIME_SYNTAX extends TypeError {
    readonly code = 'ERR_INVALID_MIME_SYNTAX';
    constructor(production: string, input: string, invalidIndex: number, message?: string) {
        let at = invalidIndex !== -1 ? ` at ${invalidIndex}` : '';
        super(message ?? `The MIME syntax for a ${production} in "${input}" is invalid${at}`);
        this.name = 'TypeError';
    }
}

/** Fills a new `MIMEParams` from parsed (already checked) parameters, without a public way to do so. */
let fillParams: (params: MIMEParams, pairs: readonly UrlNativePair[]) => void;

/** The parameters of a MIME type, in order; names are lower-case. */
export class MIMEParams {
    #map = new Map<string, string>();

    delete(name: string): void {
        this.#map.delete(name);
    }

    get(name: string): string | null {
        let value = this.#map.get(name);
        return value === undefined ? null : value;
    }

    has(name: string): boolean {
        return this.#map.has(name);
    }

    set(name: string, value: string): void {
        name = `${name}`;
        value = `${value}`;
        if (name.length === 0 || !TOKEN.test(name)) throw new ERR_INVALID_MIME_SYNTAX('parameter name', name, -1);
        if (!QUOTED_STRING_CHARS.test(value)) throw new ERR_INVALID_MIME_SYNTAX('parameter value', value, -1);
        this.#map.set(name, value);
    }

    entries(): IterableIterator<[string, string]> {
        return this.#map.entries();
    }

    keys(): IterableIterator<string> {
        return this.#map.keys();
    }

    values(): IterableIterator<string> {
        return this.#map.values();
    }

    [Symbol.iterator](): IterableIterator<[string, string]> {
        return this.#map.entries();
    }

    toString(): string {
        let out: string[] = [];
        for (let [name, value] of this.#map) {
            if (value.length === 0 || !TOKEN.test(value)) value = '"' + value.replace(/(["\\])/g, '\\$1') + '"';
            out.push(`${name}=${value}`);
        }
        return out.join(';');
    }

    toJSON(): string {
        return this.toString();
    }

    static {
        fillParams = (params, pairs) => {
            for (let pair of pairs) params.#map.set(pair.name, pair.value);
        };
    }
}

/** A MIME type: `type/subtype` (lower-case) and its parameters. */
export class MIMEType {
    #type: string;
    #subtype: string;
    #params: MIMEParams;

    constructor(input: string | { toString(): string }) {
        if (typeof input !== 'string' && (typeof input !== 'object' || input === null)) {
            throw new ERR_INVALID_ARG_TYPE('input', ['string', 'object'], input);
        }
        let parsed;
        try {
            parsed = native.parseMimeType(`${input}`);
        } catch (e) {
            throw new ERR_INVALID_MIME_SYNTAX('', '', -1, (e as Error).message);
        }
        this.#type = parsed.type;
        this.#subtype = parsed.subtype;
        this.#params = new MIMEParams();
        fillParams(this.#params, parsed.params);
    }

    get type(): string { return this.#type; }
    set type(value: string) {
        value = `${value}`;
        if (value.length === 0 || !TOKEN.test(value)) throw new ERR_INVALID_MIME_SYNTAX('type', value, -1);
        this.#type = value.toLowerCase();
    }

    get subtype(): string { return this.#subtype; }
    set subtype(value: string) {
        value = `${value}`;
        if (value.length === 0 || !TOKEN.test(value)) throw new ERR_INVALID_MIME_SYNTAX('subtype', value, -1);
        this.#subtype = value.toLowerCase();
    }

    /** `type/subtype`, without the parameters. */
    get essence(): string { return `${this.#type}/${this.#subtype}`; }

    get params(): MIMEParams { return this.#params; }

    toString(): string {
        let params = this.#params.toString();
        return params === '' ? this.essence : `${this.essence};${params}`;
    }

    toJSON(): string {
        return this.toString();
    }
}
