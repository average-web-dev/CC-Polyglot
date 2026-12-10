// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/fetch.ts — the WHATWG Fetch API: `fetch`, `Request`, `Response` and `Headers` over the native
// `internal/http` module (request ids, `abort()`). Bodies are plain bytes: `Response#text() / json() / arrayBuffer() /
// bytes()` and request bodies of a string, `Uint8Array` (or other view), `ArrayBuffer` or `URLSearchParams`; there are
// no streams (`body`), `Blob`s or `FormData` yet. Installed lazily by /rom/lang/js/lib/internal/globals.
//
// The whole response is received before `fetch` resolves, so a redirect target is not reported (`url` is the
// requested URL, `redirected` is false). Network errors reject with `TypeError('fetch failed', { cause })`, also when
// HTTP is turned off for the computer.

import codec from 'internal/codec';
import events from 'internal/events';
import loop from 'internal/loop';
import { AbortController, AbortSignal } from '/rom/lang/js/lib/internal/dom';
import { URL, URLSearchParams } from '/rom/lang/js/lib/internal/url';
import { ERR_INVALID_ARG_TYPE, ERR_MISSING_ARGS } from '/rom/lang/js/lib/internal/errors';

// ── Headers ──────────────────────────────────────────────────────────────────

const TOKEN = /^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$/;

function normalizeValue(value: string): string {
    return value.replace(/^[\t\n\r ]+|[\t\n\r ]+$/g, '');
}

function checkName(name: string): string {
    if (!TOKEN.test(name)) throw new TypeError(`Headers.append: "${name}" is an invalid header name.`);
    return name.toLowerCase();
}

function checkValue(value: string, name: string): string {
    let normalized = normalizeValue(value);
    if (/[\u0000\r\n]/.test(normalized) || /[^\u0000-ÿ]/.test(normalized)) {
        throw new TypeError(`Headers.append: "${value}" is an invalid header value for "${name}".`);
    }
    return normalized;
}

type HeadersInit = Headers | Iterable<[string, string]> | Record<string, string>;

const headerLists = new WeakMap<Headers, Map<string, string[]>>();
const immutableHeaders = new WeakSet<Headers>();

function listOf(headers: Headers): Map<string, string[]> {
    let list = headerLists.get(headers);
    if (list === undefined) throw new TypeError('Illegal invocation');
    return list;
}

function mutableListOf(headers: Headers): Map<string, string[]> {
    if (immutableHeaders.has(headers)) throw new TypeError('immutable');
    return listOf(headers);
}

function appendHeader(list: Map<string, string[]>, name: unknown, value: unknown): void {
    let lower = checkName(String(name));
    let normalized = checkValue(String(value), String(name));
    let values = list.get(lower);
    if (values === undefined) list.set(lower, [normalized]); else values.push(normalized);
}

/** The sorted, combined list the iteration methods and `forEach` walk (`set-cookie` stays separate). */
function sortedEntries(headers: Headers): [string, string][] {
    let list = listOf(headers);
    let out: [string, string][] = [];
    for (let name of [...list.keys()].sort()) {
        let values = list.get(name)!;
        if (name === 'set-cookie') for (let value of values) out.push([name, value]);
        else out.push([name, values.join(', ')]);
    }
    return out;
}

export class Headers {
    constructor(init?: HeadersInit) {
        let list = new Map<string, string[]>();
        headerLists.set(this, list);
        if (init === undefined || init === null) return;
        if (init instanceof Headers) {
            for (let [name, values] of listOf(init)) list.set(name, values.slice());
        } else if (typeof init === 'object' && typeof (init as any)[Symbol.iterator] === 'function') {
            for (let pair of init as Iterable<unknown>) {
                let items = pair !== null && typeof pair === 'object' ? [...(pair as Iterable<unknown>)] : [];
                if (items.length !== 2) throw new TypeError('Headers constructor: expected name/value pair to be length 2, found ' + items.length + '.');
                appendHeader(list, items[0], items[1]);
            }
        } else if (typeof init === 'object' || typeof init === 'function') {
            for (let key of Object.keys(init)) appendHeader(list, key, (init as Record<string, unknown>)[key]);
        } else {
            throw new TypeError('Headers constructor: The provided value is not of type \'(record<ByteString, ByteString> or sequence<sequence<ByteString>>)\'.');
        }
    }

    append(name: unknown, value: unknown): void {
        if (arguments.length < 2) throw new ERR_MISSING_ARGS('name', 'value');
        appendHeader(mutableListOf(this), name, value);
    }

    delete(name: unknown): void {
        if (arguments.length < 1) throw new ERR_MISSING_ARGS('name');
        let list = mutableListOf(this);
        list.delete(checkName(String(name)));
    }

    get(name: unknown): string | null {
        if (arguments.length < 1) throw new ERR_MISSING_ARGS('name');
        let values = listOf(this).get(checkName(String(name)));
        return values === undefined ? null : values.join(', ');
    }

    getSetCookie(): string[] {
        return (listOf(this).get('set-cookie') ?? []).slice();
    }

    has(name: unknown): boolean {
        if (arguments.length < 1) throw new ERR_MISSING_ARGS('name');
        return listOf(this).has(checkName(String(name)));
    }

    set(name: unknown, value: unknown): void {
        if (arguments.length < 2) throw new ERR_MISSING_ARGS('name', 'value');
        let list = mutableListOf(this);
        let lower = checkName(String(name));
        list.set(lower, [checkValue(String(value), String(name))]);
    }

    forEach(callback: (value: string, name: string, parent: Headers) => void, thisArg?: unknown): void {
        if (typeof callback !== 'function') throw new ERR_INVALID_ARG_TYPE('callback', 'function', callback);
        for (let [name, value] of this.entries()) callback.call(thisArg, value, name, this);
    }

    keys(): IterableIterator<string> { return sortedEntries(this).map((pair) => pair[0])[Symbol.iterator](); }
    values(): IterableIterator<string> { return sortedEntries(this).map((pair) => pair[1])[Symbol.iterator](); }
    entries(): IterableIterator<[string, string]> { return sortedEntries(this)[Symbol.iterator](); }
    [Symbol.iterator](): IterableIterator<[string, string]> { return this.entries(); }

    get [Symbol.toStringTag](): string { return 'Headers'; }
}

/** The headers as the plain object `internal/http` takes (values of one name joined with `, `). */
function headerRecord(headers: Headers): Record<string, string> {
    let out: Record<string, string> = {};
    for (let [name, values] of listOf(headers)) out[name] = values.join(', ');
    return out;
}

// ── Bodies ───────────────────────────────────────────────────────────────────

type BodyInit = string | ArrayBuffer | ArrayBufferView | URLSearchParams;

interface BodyState {
    bytes: Uint8Array | null;
    used: boolean;
}

const bodies = new WeakMap<object, BodyState>();
const EMPTY = new Uint8Array(0);

function copyBytes(source: ArrayBuffer | ArrayBufferView): Uint8Array {
    if (ArrayBuffer.isView(source)) {
        return new Uint8Array(source.buffer.slice(source.byteOffset, source.byteOffset + source.byteLength));
    }
    return new Uint8Array(source.slice(0));
}

/** The bytes of a body init and its default `Content-Type` (null for none). */
function extractBody(init: BodyInit): { bytes: Uint8Array; type: string | null } {
    if (typeof init === 'string') return { bytes: codec.utf8Encode(init), type: 'text/plain;charset=UTF-8' };
    if (init instanceof URLSearchParams) {
        return { bytes: codec.utf8Encode(init.toString()), type: 'application/x-www-form-urlencoded;charset=UTF-8' };
    }
    if (init instanceof ArrayBuffer || ArrayBuffer.isView(init)) return { bytes: copyBytes(init), type: null };
    return { bytes: codec.utf8Encode(String(init)), type: 'text/plain;charset=UTF-8' };
}

function stateOf(body: object): BodyState {
    let state = bodies.get(body);
    if (state === undefined) throw new TypeError('Illegal invocation');
    return state;
}

function consume(body: object): Promise<Uint8Array> {
    let state = stateOf(body);
    if (state.used) return Promise.reject(new TypeError('Body is unusable: Body has already been read'));
    // Only a body can be used up: reading none leaves an empty body and `bodyUsed` false, as in browsers.
    if (state.bytes !== null) state.used = true;
    return Promise.resolve(state.bytes ?? EMPTY);
}

/** The shared `Body` mixin of `Request` and `Response`. */
abstract class BodyMixin {
    get bodyUsed(): boolean { return stateOf(this).used; }

    text(): Promise<string> {
        return consume(this).then((bytes) => codec.utf8Decode(bytes));
    }

    json(): Promise<unknown> {
        return this.text().then((text) => JSON.parse(text));
    }

    arrayBuffer(): Promise<ArrayBuffer> {
        return consume(this).then((bytes) => bytes.slice().buffer as ArrayBuffer);
    }

    bytes(): Promise<Uint8Array> {
        return consume(this).then((bytes) => bytes.slice());
    }
}

// ── Request ──────────────────────────────────────────────────────────────────

export type RequestRedirect = 'follow' | 'error' | 'manual';

export interface RequestInit {
    method?: string;
    headers?: HeadersInit;
    body?: BodyInit | null;
    redirect?: RequestRedirect;
    signal?: AbortSignal | null;
}

interface RequestData {
    method: string;
    url: string;
    headers: Headers;
    redirect: RequestRedirect;
    signal: AbortSignal;
}

const requests = new WeakMap<Request, RequestData>();

function requestData(request: Request): RequestData {
    let data = requests.get(request);
    if (data === undefined) throw new TypeError('Illegal invocation');
    return data;
}

const NORMALIZED_METHODS = ['DELETE', 'GET', 'HEAD', 'OPTIONS', 'POST', 'PUT'];

function normalizeMethod(method: string): string {
    if (!TOKEN.test(method)) throw new TypeError(`'${method}' is not a valid HTTP method.`);
    let upper = method.toUpperCase();
    if (upper === 'CONNECT' || upper === 'TRACE' || upper === 'TRACK') {
        throw new TypeError(`'${method}' HTTP method is unsupported.`);
    }
    return NORMALIZED_METHODS.includes(upper) ? upper : method;
}

export class Request extends BodyMixin {
    constructor(input: string | URL | Request, init: RequestInit = {}) {
        super();
        if (arguments.length === 0) throw new ERR_MISSING_ARGS('input');
        if (init === null || (init !== undefined && typeof init !== 'object' && typeof init !== 'function')) {
            throw new ERR_INVALID_ARG_TYPE('init', 'Object', init);
        }

        let data: RequestData;
        let bytes: Uint8Array | null = null;
        if (input instanceof Request) {
            let source = requestData(input);
            data = { ...source, headers: new Headers(source.headers) };
            let state = stateOf(input);
            if (state.used) throw new TypeError('Cannot construct a Request with a Request object that has already been used.');
            bytes = state.bytes;
            if (init.body !== undefined && init.body !== null) bytes = null;
            else if (bytes !== null) state.used = true;
        } else {
            let url: URL;
            try {
                url = new URL(String(input));
            } catch (e) {
                throw new TypeError(`Failed to parse URL from ${String(input)}`, { cause: e } as ErrorOptions);
            }
            if (url.username !== '' || url.password !== '') {
                throw new TypeError('Request cannot be constructed from a URL that includes credentials: ' + String(input));
            }
            url.hash = '';
            data = { method: 'GET', url: url.href, headers: new Headers(), redirect: 'follow', signal: new AbortController().signal };
        }

        if (init.method !== undefined) data.method = normalizeMethod(String(init.method));
        if (init.redirect !== undefined) {
            if (init.redirect !== 'follow' && init.redirect !== 'error' && init.redirect !== 'manual') {
                throw new TypeError(`RequestInit: '${String(init.redirect)}' is not a valid value for redirect.`);
            }
            data.redirect = init.redirect;
        }
        if (init.signal !== undefined && init.signal !== null) {
            if (!(init.signal instanceof AbortSignal)) throw new ERR_INVALID_ARG_TYPE('init.signal', 'AbortSignal', init.signal);
            data.signal = init.signal;
        }
        if (init.headers !== undefined) data.headers = new Headers(init.headers);

        if (init.body !== undefined && init.body !== null) {
            let extracted = extractBody(init.body);
            bytes = extracted.bytes;
            if (extracted.type !== null && !data.headers.has('content-type')) data.headers.set('content-type', extracted.type);
        }
        if (bytes !== null && (data.method === 'GET' || data.method === 'HEAD')) {
            throw new TypeError('Request with GET/HEAD method cannot have body.');
        }

        requests.set(this, data);
        bodies.set(this, { bytes, used: false });
    }

    get method(): string { return requestData(this).method; }
    get url(): string { return requestData(this).url; }
    get headers(): Headers { return requestData(this).headers; }
    get redirect(): RequestRedirect { return requestData(this).redirect; }
    get signal(): AbortSignal { return requestData(this).signal; }

    clone(): Request {
        let state = stateOf(this);
        if (state.used) throw new TypeError('Request.clone: Body has already been consumed.');
        let copy = new Request(this.url, { method: this.method, headers: this.headers, redirect: this.redirect, signal: this.signal });
        bodies.set(copy, { bytes: state.bytes, used: false });
        return copy;
    }

    get [Symbol.toStringTag](): string { return 'Request'; }
}

// ── Response ─────────────────────────────────────────────────────────────────

export interface ResponseInit {
    status?: number;
    statusText?: string;
    headers?: HeadersInit;
}

type ResponseType = 'basic' | 'default' | 'error';

interface ResponseData {
    type: ResponseType;
    status: number;
    statusText: string;
    headers: Headers;
    url: string;
    redirected: boolean;
}

const responses = new WeakMap<Response, ResponseData>();

function responseData(response: Response): ResponseData {
    let data = responses.get(response);
    if (data === undefined) throw new TypeError('Illegal invocation');
    return data;
}

const NULL_BODY_STATUSES = [101, 204, 205, 304];
const REASON_PHRASE = /^[\t -~\u0080-ÿ]*$/;

export class Response extends BodyMixin {
    constructor(body: BodyInit | null = null, init: ResponseInit = {}) {
        super();
        if (init === null || (typeof init !== 'object' && typeof init !== 'function')) {
            throw new ERR_INVALID_ARG_TYPE('init', 'Object', init);
        }
        let status = init.status === undefined ? 200 : Number(init.status);
        if (!Number.isInteger(status) || status < 200 || status > 599) {
            throw new RangeError(`init["status"] must be in the range of 200 to 599, inclusive.`);
        }
        let statusText = init.statusText === undefined ? '' : String(init.statusText);
        if (!REASON_PHRASE.test(statusText)) throw new TypeError('Invalid statusText');
        let headers = new Headers(init.headers);
        let bytes: Uint8Array | null = null;
        if (body !== null && body !== undefined) {
            if (NULL_BODY_STATUSES.includes(status)) throw new TypeError('Response constructor: Invalid response status code ' + status);
            let extracted = extractBody(body);
            bytes = extracted.bytes;
            if (extracted.type !== null && !headers.has('content-type')) headers.set('content-type', extracted.type);
        }
        responses.set(this, { type: 'default', status, statusText, headers, url: '', redirected: false });
        bodies.set(this, { bytes, used: false });
    }

    static error(): Response {
        let response = new Response(null, { status: 200 });
        let data = responseData(response);
        data.type = 'error';
        data.status = 0;
        immutableHeaders.add(data.headers);
        return response;
    }

    static json(data: unknown, init: ResponseInit = {}): Response {
        let text = JSON.stringify(data);
        if (text === undefined) throw new TypeError('The data is not JSON serializable');
        let headers = new Headers(init.headers);
        if (!headers.has('content-type')) headers.set('content-type', 'application/json');
        return new Response(text, { ...init, headers });
    }

    static redirect(url: string | URL, status = 302): Response {
        let parsed: URL;
        try {
            parsed = new URL(String(url));
        } catch (e) {
            throw new TypeError(`Failed to parse URL from ${String(url)}`, { cause: e } as ErrorOptions);
        }
        if (![301, 302, 303, 307, 308].includes(status)) throw new RangeError(`Invalid status code ${status}`);
        let response = new Response(null, { status: 200 });
        let data = responseData(response);
        data.status = status;
        data.headers.set('location', parsed.href);
        immutableHeaders.add(data.headers);
        return response;
    }

    get type(): ResponseType { return responseData(this).type; }
    get url(): string { return responseData(this).url; }
    get redirected(): boolean { return responseData(this).redirected; }
    get status(): number { return responseData(this).status; }
    get ok(): boolean { let status = responseData(this).status; return status >= 200 && status <= 299; }
    get statusText(): string { return responseData(this).statusText; }
    get headers(): Headers { return responseData(this).headers; }

    clone(): Response {
        let state = stateOf(this);
        if (state.used) throw new TypeError('Response.clone: Body has already been consumed.');
        let data = responseData(this);
        let copy = new Response(null, { status: data.status === 0 ? 200 : data.status, statusText: data.statusText, headers: data.headers });
        Object.assign(responseData(copy), { type: data.type, status: data.status, url: data.url, redirected: data.redirected });
        if (immutableHeaders.has(data.headers)) immutableHeaders.add(responseData(copy).headers);
        bodies.set(copy, { bytes: state.bytes, used: false });
        return copy;
    }

    get [Symbol.toStringTag](): string { return 'Response'; }
}

// ── fetch ────────────────────────────────────────────────────────────────────

/** What `internal/http` gives for a received response (`HttpResponseHandle`). */
interface ResponseHandle {
    getResponseCode(): { code: number; message: string };
    getResponseHeaders(): Record<string, string>;
    readAll(): Uint8Array | string | null;
    close(): void;
}

interface HttpModule {
    request(options: {
        url: string; method?: string; body?: Uint8Array | null; headers?: Record<string, string>;
        binary?: boolean; redirect?: boolean;
    }): { id: number; abort(): boolean };
}

function fetchFailed(cause: unknown): TypeError {
    let reason = cause instanceof Error ? cause : new Error(String(cause));
    return new TypeError('fetch failed', { cause: reason } as ErrorOptions);
}

function responseFrom(handle: ResponseHandle, url: string): Response {
    let { code, message } = handle.getResponseCode();
    let headers = handle.getResponseHeaders();
    let data = handle.readAll();
    handle.close();
    let bytes = data === null ? EMPTY : typeof data === 'string' ? codec.latin1Encode(data) : data;
    let response = new Response(NULL_BODY_STATUSES.includes(code) || bytes.length === 0 ? null : bytes, {
        status: code,
        statusText: message,
        headers,
    });
    let info = responseData(response);
    info.type = 'basic';
    info.url = url;
    immutableHeaders.add(info.headers);
    return response;
}

const REDIRECT_STATUSES = [301, 302, 303, 307, 308];

export function fetch(input: string | URL | Request, init?: RequestInit): Promise<Response> {
    return new Promise<Response>((resolve, reject) => {
        let request: Request;
        try {
            if (arguments.length === 0) throw new ERR_MISSING_ARGS('input');
            request = new Request(input, init);
        } catch (e) {
            reject(e);
            return;
        }
        let data = requestData(request);
        let signal = data.signal;
        if (signal.aborted) {
            reject(signal.reason);
            return;
        }

        let handle: { id: number; abort(): boolean };
        try {
            let http = require('internal/http') as HttpModule;
            let state = stateOf(request);
            let bytes = state.bytes;
            if (state.used) throw new TypeError('Request body is unusable: it has already been read');
            if (bytes !== null) state.used = true;
            handle = http.request({
                url: data.url,
                method: data.method,
                body: bytes,
                headers: headerRecord(data.headers),
                binary: true,
                redirect: data.redirect === 'follow',
            });
        } catch (e) {
            reject(fetchFailed(e));
            return;
        }

        // A pending request keeps the program alive, like a pending request keeps Node's process alive.
        // If the program ends while the request is pending (process.exit, Ctrl+C, an error), the engine calls this:
        // the request is aborted so it does not hold one of the computer's request slots until it times out, and the
        // promise (which nobody of the dead program will see) is rejected for the threads that still wait for it.
        let keepAlive = loop.handle(() => {
            if (!finish()) return;
            handle.abort();
            reject(new Error('Terminated'));
        });
        let settled = false;

        const finish = (): boolean => {
            if (settled) return false;
            settled = true;
            events.off('http_success', onSuccess);
            events.off('http_failure', onFailure);
            signal.removeEventListener('abort', onAbort);
            loop.handleClose(keepAlive);
            return true;
        };
        const deliver = (response: ResponseHandle): void => {
            try {
                let result = responseFrom(response, data.url);
                if (data.redirect === 'error' && REDIRECT_STATUSES.includes(result.status)) {
                    reject(fetchFailed(new Error('unexpected redirect')));
                } else {
                    resolve(result);
                }
            } catch (e) {
                reject(fetchFailed(e));
            }
        };
        const onSuccess = (id: number, _url: string, response: ResponseHandle): void => {
            if (id === handle.id && finish()) deliver(response);
        };
        const onFailure = (id: number, _url: string, reason: string, response: ResponseHandle | null): void => {
            if (id !== handle.id || !finish()) return;
            // An error status is still a response.
            if (response !== null && response !== undefined) deliver(response); else reject(fetchFailed(new Error(reason)));
        };
        const onAbort = (): void => {
            if (!finish()) return;
            handle.abort();
            reject(signal.reason);
        };

        events.on('http_success', onSuccess as any);
        events.on('http_failure', onFailure as any);
        signal.addEventListener('abort', onAbort);
    });
}
