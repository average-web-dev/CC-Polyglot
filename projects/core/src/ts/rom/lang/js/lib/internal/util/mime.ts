// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/util/mime.ts — Node's util.MIMEType / util.MIMEParams: the WHATWG MIME Sniffing standard's
// "parse a MIME type" and "serialize a MIME type".
//
//   const mime = new MIMEType('text/html; charset="utf-8"');
//   mime.essence;               // 'text/html'
//   mime.params.get('charset'); // 'utf-8'
//   String(mime);               // 'text/html;charset=utf-8'

import { ERR_INVALID_ARG_TYPE } from '/rom/lang/js/lib/internal/errors';

const TOKEN = /^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$/;
const QUOTED_STRING_CHARS = /^[\t\u0020-\u007e\u0080-\u00ff]*$/;
const WHITESPACE = /^[\t\n\r ]+|[\t\n\r ]+$/g;

class ERR_INVALID_MIME_SYNTAX extends TypeError {
    readonly code = 'ERR_INVALID_MIME_SYNTAX';
    constructor(production: string, input: string, invalidIndex: number) {
        let at = invalidIndex !== -1 ? ` at ${invalidIndex}` : '';
        super(`The MIME syntax for a ${production} in "${input}" is invalid${at}`);
        this.name = 'TypeError';
    }
}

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

    /** Parse the parameters after the essence (from the first ';'), as the standard does: bad ones are skipped. */
    static parseInto(params: MIMEParams, text: string): void {
        let position = 0;
        while (position < text.length) {
            // Skip the ';' and whitespace.
            position++;
            while (position < text.length && /[\t\n\r ]/.test(text[position]!)) position++;
            let nameEnd = position;
            while (nameEnd < text.length && text[nameEnd] !== ';' && text[nameEnd] !== '=') nameEnd++;
            let name = text.slice(position, nameEnd).toLowerCase();
            position = nameEnd;
            if (position < text.length && text[position] === ';') continue;
            if (position >= text.length) break;
            position++; // '='
            let value: string;
            if (text[position] === '"') {
                value = '';
                position++;
                while (position < text.length) {
                    let c = text[position]!;
                    if (c === '\\') {
                        position++;
                        if (position >= text.length) { value += '\\'; break; }
                        value += text[position];
                        position++;
                    } else if (c === '"') {
                        position++;
                        break;
                    } else {
                        value += c;
                        position++;
                    }
                }
                while (position < text.length && text[position] !== ';') position++;
            } else {
                let valueEnd = text.indexOf(';', position);
                if (valueEnd < 0) valueEnd = text.length;
                value = text.slice(position, valueEnd).replace(/[\t\n\r ]+$/, '');
                position = valueEnd;
                if (value === '') continue;
            }
            if (name.length > 0 && TOKEN.test(name) && QUOTED_STRING_CHARS.test(value) && !params.has(name)) {
                params.#map.set(name, value);
            }
        }
    }
}

/** A MIME type: `type/subtype` (lower-case) and its parameters. */
export class MIMEType {
    #type: string;
    #subtype: string;
    #params = new MIMEParams();

    constructor(input: string | { toString(): string }) {
        if (typeof input !== 'string' && (typeof input !== 'object' || input === null)) {
            throw new ERR_INVALID_ARG_TYPE('input', ['string', 'object'], input);
        }
        let text = `${input}`.replace(WHITESPACE, '');
        let slash = text.indexOf('/');
        let type = (slash < 0 ? text : text.slice(0, slash)).toLowerCase();
        if (slash < 0 || type.length === 0 || !TOKEN.test(type)) {
            throw new ERR_INVALID_MIME_SYNTAX('type', text, slash < 0 ? -1 : 0);
        }
        let semicolon = text.indexOf(';', slash + 1);
        let subtype = text.slice(slash + 1, semicolon < 0 ? text.length : semicolon).replace(/[\t\n\r ]+$/, '')
            .toLowerCase();
        if (subtype.length === 0 || !TOKEN.test(subtype)) {
            throw new ERR_INVALID_MIME_SYNTAX('subtype', text, slash + 1);
        }
        this.#type = type;
        this.#subtype = subtype;
        if (semicolon >= 0) MIMEParams.parseInto(this.#params, text.slice(semicolon));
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
