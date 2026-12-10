// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/websocket.ts — the WHATWG `WebSocket` (with `MessageEvent` and `CloseEvent`) over the native
// `internal/http` module: `open` / `message` / `error` / `close` events and their `on…` properties,
// `addEventListener`, `send(string | ArrayBuffer | view)`, `close(code?, reason?)`, `readyState`, `binaryType`.
// Installed lazily by /rom/lang/js/lib/internal/globals.
//
// Differences: binary messages always arrive as `ArrayBuffer`s (`binaryType` is `'arraybuffer'`, there are no
// `Blob`s). `close(code?, reason?)` runs the closing handshake: the `close` event reports the code and reason the
// server answered with, or 1006 (`wasClean` false) if it did not answer within 5 seconds. A WebSocket that is
// connecting, open or closing keeps the program alive until it is closed. If WebSocket connections are turned off,
// every connection fails (`error`, `close`).

import codec from 'internal/codec';
import events from 'internal/events';
import loop from 'internal/loop';
import * as timers from '/rom/lang/js/lib/timers';
import { DOMException, Event, EventInit, EventTarget, defineEventHandlers } from '/rom/lang/js/lib/internal/dom';
import { URL } from '/rom/lang/js/lib/internal/url';
import { ERR_MISSING_ARGS } from '/rom/lang/js/lib/internal/errors';

export interface MessageEventInit<T = unknown> extends EventInit {
    data?: T;
    origin?: string;
    lastEventId?: string;
}

export class MessageEvent<T = unknown> extends Event {
    readonly #data: T | null;
    readonly #origin: string;
    readonly #lastEventId: string;

    constructor(type: unknown, init: MessageEventInit<T> = {}) {
        super(type, init);
        this.#data = init?.data ?? null;
        this.#origin = init?.origin === undefined ? '' : String(init.origin);
        this.#lastEventId = init?.lastEventId === undefined ? '' : String(init.lastEventId);
    }

    get data(): T | null { return this.#data; }
    get origin(): string { return this.#origin; }
    get lastEventId(): string { return this.#lastEventId; }
    get source(): null { return null; }
    get ports(): readonly unknown[] { return []; }

    get [Symbol.toStringTag](): string { return 'MessageEvent'; }
}

export interface CloseEventInit extends EventInit {
    wasClean?: boolean;
    code?: number;
    reason?: string;
}

export class CloseEvent extends Event {
    readonly #wasClean: boolean;
    readonly #code: number;
    readonly #reason: string;

    constructor(type: unknown, init: CloseEventInit = {}) {
        super(type, init);
        this.#wasClean = Boolean(init?.wasClean);
        this.#code = init?.code === undefined ? 0 : Number(init.code) & 0xffff;
        this.#reason = init?.reason === undefined ? '' : String(init.reason);
    }

    get wasClean(): boolean { return this.#wasClean; }
    get code(): number { return this.#code; }
    get reason(): string { return this.#reason; }

    get [Symbol.toStringTag](): string { return 'CloseEvent'; }
}

/** What `internal/http` gives for the open connection (`WebsocketHandle`). */
interface SocketHandle {
    send(message: string | ArrayBuffer | ArrayBufferView): void;
    close(code?: number, reason?: string): void;
    getResponseHeaders(): Record<string, string>;
}

interface HttpModule {
    websocket(options: { url: string; headers?: Record<string, string> }): { id: number; close(): void };
}

export interface WebSocketOptions {
    protocols?: string | string[];
    headers?: Record<string, string>;
}

const TOKEN = /^[!#$%&'*+\-.^_`|~0-9A-Za-z]+$/;
const NORMAL_CLOSURE = 1000;
const GOING_AWAY = 1001;
const ABNORMAL_CLOSURE = 1006;

function toProtocols(value: unknown): string[] {
    let list = value === undefined ? [] : typeof value === 'string' ? [value] : [...(value as Iterable<string>)].map(String);
    for (let i = 0; i < list.length; i++) {
        if (!TOKEN.test(list[i]) || list.indexOf(list[i]) !== i) {
            throw new DOMException(`The subprotocol '${list[i]}' is invalid.`, 'SyntaxError');
        }
    }
    return list;
}

function toSocketUrl(input: unknown): URL {
    let url: URL;
    try {
        url = new URL(String(input));
    } catch (e) {
        throw new DOMException(`The URL '${String(input)}' is invalid.`, 'SyntaxError');
    }
    if (url.protocol === 'http:') url.protocol = 'ws:';
    else if (url.protocol === 'https:') url.protocol = 'wss:';
    if (url.protocol !== 'ws:' && url.protocol !== 'wss:') {
        throw new DOMException(`The URL's scheme must be either 'http', 'https', 'ws', or 'wss'. '${url.protocol.slice(0, -1)}' is not allowed.`, 'SyntaxError');
    }
    if (url.hash !== '') throw new DOMException("The URL contains a fragment identifier ('" + url.hash + "'). Fragment identifiers are not allowed in WebSocket URLs.", 'SyntaxError');
    return url;
}

function arrayBufferOf(bytes: Uint8Array): ArrayBuffer {
    return bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;
}

export class WebSocket extends EventTarget {
    static readonly CONNECTING = 0;
    static readonly OPEN = 1;
    static readonly CLOSING = 2;
    static readonly CLOSED = 3;

    #url: string;
    #state = 0;
    #protocol = '';
    #binaryType: 'arraybuffer' = 'arraybuffer';
    #socket: SocketHandle | null = null;
    #request: { id: number; close(): void } | null = null;
    #release: () => void = () => { /* set once connected */ };

    constructor(url: unknown, protocols?: string | string[] | WebSocketOptions) {
        super();
        if (arguments.length === 0) throw new ERR_MISSING_ARGS('url');
        let parsed = toSocketUrl(url);
        this.#url = parsed.href;

        let options: WebSocketOptions = {};
        let wanted: unknown = protocols;
        if (protocols !== undefined && protocols !== null && typeof protocols === 'object' && !Array.isArray(protocols)
            && typeof (protocols as any)[Symbol.iterator] !== 'function') {
            options = protocols as WebSocketOptions;
            wanted = options.protocols;
        }
        let subprotocols = toProtocols(wanted);

        let headers: Record<string, string> = { ...options.headers };
        if (subprotocols.length > 0) headers['Sec-WebSocket-Protocol'] = subprotocols.join(', ');

        let handle: { id: number; close(): void };
        try {
            let http = require('internal/http') as HttpModule;
            handle = http.websocket({ url: this.#url, headers });
        } catch (e) {
            this.#fail();
            return;
        }
        this.#request = handle;
        this.#listen(handle.id);
    }

    get url(): string { return this.#url; }
    get readyState(): number { return this.#state; }
    get bufferedAmount(): number { return 0; }
    get extensions(): string { return ''; }
    get protocol(): string { return this.#protocol; }

    get binaryType(): string { return this.#binaryType; }
    set binaryType(value: string) {
        if (value === 'blob') throw new DOMException("binaryType 'blob' is not supported: use 'arraybuffer'", 'NotSupportedError');
        if (value !== 'arraybuffer') return;
        this.#binaryType = value;
    }

    send(data: string | ArrayBuffer | ArrayBufferView): void {
        if (arguments.length === 0) throw new ERR_MISSING_ARGS('data');
        if (this.#state === WebSocket.CONNECTING) throw new DOMException('Still in CONNECTING state.', 'InvalidStateError');
        if (this.#state !== WebSocket.OPEN) return;
        if (typeof data !== 'string' && !(data instanceof ArrayBuffer) && !ArrayBuffer.isView(data)) {
            data = String(data);
        }
        try {
            this.#socket!.send(data);
        } catch (e) {
            // The server closed the connection and the `close` event has not been delivered yet: the message is lost,
            // as the standard says for a closing connection.
            if ((e as Error)?.message !== 'attempt to use a closed file') throw e;
        }
    }

    close(code?: number, reason?: string): void {
        if (code !== undefined) {
            code = Number(code);
            if (code !== NORMAL_CLOSURE && !(code >= 3000 && code <= 4999)) {
                throw new DOMException(`The code must be either 1000, or between 3000 and 4999. ${code} is neither.`, 'InvalidAccessError');
            }
        }
        let reasonText = reason === undefined ? '' : String(reason);
        if (codec.utf8Encode(reasonText).length > 123) {
            throw new DOMException('The message must not be greater than 123 bytes.', 'SyntaxError');
        }
        if (this.#state === WebSocket.CLOSING || this.#state === WebSocket.CLOSED) return;
        let wasConnecting = this.#state === WebSocket.CONNECTING;
        this.#state = WebSocket.CLOSING;
        if (wasConnecting) {
            this.#release();
            this.#request?.close();
            this.#fail();
        } else {
            // A reason needs a code to travel with (WHATWG: no code but a reason means 1000).
            if (code === undefined && reasonText !== '') code = NORMAL_CLOSURE;
            // The `close` event follows the server's answer (`websocket_closed`), or 1006 if it never answers.
            if (code === undefined) this.#socket!.close();
            else this.#socket!.close(code, reasonText);
        }
    }

    /** Run `fn` on the next tick (events are never dispatched from inside the call that caused them). */
    #later(fn: () => void): void {
        timers.setImmediate(fn);
    }

    #closed(code: number, reason: string, wasClean: boolean): void {
        this.#state = WebSocket.CLOSED;
        this.#release();
        this.dispatchEvent(new CloseEvent('close', { code, reason, wasClean }));
    }

    /** "Fail the connection": `error`, then `close` with code 1006. */
    #fail(): void {
        this.#later(() => {
            this.#state = WebSocket.CLOSED;
            this.#release();
            this.dispatchEvent(new Event('error'));
            this.dispatchEvent(new CloseEvent('close', { code: ABNORMAL_CLOSURE, reason: '', wasClean: false }));
        });
    }

    #listen(id: number): void {
        // If the program ends while the socket is connecting, open or closing, the engine calls this: close the
        // connection (it would keep one of the computer's websocket slots until the computer reboots). Nobody is left
        // to see events. An open socket says "going away"; the native side drops it if the server does not answer.
        let keepAlive = loop.handle(() => {
            let wasOpen = this.#state === WebSocket.OPEN;
            this.#state = WebSocket.CLOSED;
            this.#release();
            if (this.#socket === null) this.#request?.close();
            else if (wasOpen) this.#socket.close(GOING_AWAY);
        });
        let released = false;

        const onSuccess = (eventId: number, _url: string, socket: SocketHandle): void => {
            if (eventId !== id) return;
            // Closed (or failed) while the connection was being made: nobody wants it any more.
            if (this.#state !== WebSocket.CONNECTING) {
                socket.close();
                return;
            }
            this.#socket = socket;
            let headers = socket.getResponseHeaders();
            for (let name of Object.keys(headers)) {
                if (name.toLowerCase() === 'sec-websocket-protocol') this.#protocol = headers[name];
            }
            this.#state = WebSocket.OPEN;
            this.dispatchEvent(new Event('open'));
        };
        const onFailure = (eventId: number): void => {
            if (eventId !== id || this.#state !== WebSocket.CONNECTING) return;
            this.#state = WebSocket.CLOSING;
            this.#fail();
        };
        const onMessage = (eventId: number, _url: string, message: string | Uint8Array): void => {
            if (eventId !== id || this.#state !== WebSocket.OPEN) return;
            let data = typeof message === 'string' ? message : arrayBufferOf(message);
            this.dispatchEvent(new MessageEvent('message', { data }));
        };
        const onClosed = (eventId: number, _url: string, reason: string | null, code: number | null): void => {
            if (eventId !== id || this.#state === WebSocket.CLOSED) return;
            if (code === null || code === undefined) {
                // The connection was lost: no closing handshake took place.
                this.#state = WebSocket.CLOSING;
                this.#fail();
            } else {
                // 1006: we sent a close frame and the server never answered.
                this.#closed(code, reason ?? '', code !== ABNORMAL_CLOSURE);
            }
        };

        this.#release = () => {
            if (released) return;
            released = true;
            events.off('websocket_success', onSuccess as any);
            events.off('websocket_failure', onFailure as any);
            events.off('websocket_message', onMessage as any);
            events.off('websocket_closed', onClosed as any);
            loop.handleClose(keepAlive);
        };
        events.on('websocket_success', onSuccess as any);
        events.on('websocket_failure', onFailure as any);
        events.on('websocket_message', onMessage as any);
        events.on('websocket_closed', onClosed as any);
    }

    get [Symbol.toStringTag](): string { return 'WebSocket'; }
}

for (let [name, value] of [['CONNECTING', 0], ['OPEN', 1], ['CLOSING', 2], ['CLOSED', 3]] as const) {
    Object.defineProperty(WebSocket.prototype, name, { value, enumerable: true });
}

defineEventHandlers(WebSocket.prototype, ['open', 'message', 'error', 'close']);
