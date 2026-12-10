// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The web-standard globals (ROM modules /rom/lang/js/lib/internal/{encoding,dom,url,structured_clone,fetch,websocket}): the
// standard APIs of the browser and Node, as far as the runtime has them. The globals are installed lazily (their
// module loads on first use). Not covered: streams (`Response#body`), `Blob`, `FormData`, `Headers` guards other than
// the immutable one of fetched responses.

// --- ES additions the runtime has but the type-checking library level does not know ---

interface ErrorOptions {
    cause?: unknown;
}

interface Error {
    cause?: unknown;
}

interface ErrorConstructor {
    new (message?: string, options?: ErrorOptions): Error;
}
interface TypeErrorConstructor {
    new (message?: string, options?: ErrorOptions): TypeError;
}
interface RangeErrorConstructor {
    new (message?: string, options?: ErrorOptions): RangeError;
}
interface SyntaxErrorConstructor {
    new (message?: string, options?: ErrorOptions): SyntaxError;
}

interface String {
    /** Whether the string has no lone surrogates. */
    isWellFormed(): boolean;
    /** The string with every lone surrogate replaced by U+FFFD. */
    toWellFormed(): string;
}

/** Options of `Uint8Array.fromBase64` and `setFromBase64`. */
interface Uint8ArrayFromBase64Options {
    alphabet?: "base64" | "base64url";
    /** `"loose"` (default), `"strict"` or `"stop-before-partial"`. */
    lastChunkHandling?: "loose" | "strict" | "stop-before-partial";
}

/** Options of `Uint8Array#toBase64`. */
interface Uint8ArrayToBase64Options {
    alphabet?: "base64" | "base64url";
    /** Leave out the trailing `=`. */
    omitPadding?: boolean;
}

interface Uint8ArrayConstructor {
    /** Decode base64 / base64url text (ES2026). Throws a `SyntaxError` for invalid text. */
    fromBase64(text: string, options?: Uint8ArrayFromBase64Options): Uint8Array;
    /** Decode hexadecimal text of either case (ES2026). Throws a `SyntaxError` for invalid text. */
    fromHex(text: string): Uint8Array;
}

interface Uint8Array {
    /** The bytes as base64 (or base64url) text. */
    toBase64(options?: Uint8ArrayToBase64Options): string;
    /** The bytes as lower-case hexadecimal text. */
    toHex(): string;
    /** Decode base64 text into this array as far as it fits: how many characters were read and bytes written. */
    setFromBase64(text: string, options?: Uint8ArrayFromBase64Options): { read: number; written: number };
    /** Decode hexadecimal text into this array as far as it fits. */
    setFromHex(text: string): { read: number; written: number };
}

// --- Encoding ---

/** Encodes strings as UTF-8 (the only encoding, as in browsers). */
interface TextEncoder {
    readonly encoding: "utf-8";
    encode(input?: string): Uint8Array;
    /** Encode as much of `source` as fits into `destination` (never half a character). */
    encodeInto(source: string, destination: Uint8Array): { read: number; written: number };
}
declare var TextEncoder: { new (): TextEncoder; prototype: TextEncoder };

interface TextDecoderOptions {
    /** Throw a `TypeError` (code `ERR_ENCODING_INVALID_ENCODED_DATA`) on invalid data instead of inserting U+FFFD. */
    fatal?: boolean;
    /** Keep a leading byte order mark instead of dropping it. */
    ignoreBOM?: boolean;
}

interface TextDecodeOptions {
    /** More chunks follow: an incomplete sequence at the end is kept for the next call. */
    stream?: boolean;
}

/**
 * Decodes bytes. Supported labels: UTF-8 (`utf-8`, `utf8`, …) and windows-1252 (`latin1`, `iso-8859-1`, `ascii`,
 * `windows-1252`, …, which is what the Encoding Standard makes of them). Others throw a `RangeError`.
 */
interface TextDecoder {
    readonly encoding: "utf-8" | "windows-1252";
    readonly fatal: boolean;
    readonly ignoreBOM: boolean;
    decode(input?: ArrayBuffer | ArrayBufferView, options?: TextDecodeOptions): string;
}
declare var TextDecoder: { new (label?: string, options?: TextDecoderOptions): TextDecoder; prototype: TextDecoder };

/** Encode a "binary string" (every code unit below 256) as base64. Throws an `InvalidCharacterError` otherwise. */
declare function btoa(data: string): string;
/** Decode base64 into a binary string. Whitespace is ignored, padding is optional; invalid text throws an `InvalidCharacterError`. */
declare function atob(data: string): string;

// --- DOM: errors, events, abort ---

interface DOMException extends Error {
    readonly name: string;
    readonly message: string;
    /** The legacy code of the name (`AbortError` is 20), 0 for other names. */
    readonly code: number;
}
declare var DOMException: {
    new (message?: string, nameOrOptions?: string | { name?: string; cause?: unknown }): DOMException;
    prototype: DOMException;
    readonly INDEX_SIZE_ERR: 1;
    readonly INVALID_CHARACTER_ERR: 5;
    readonly NOT_FOUND_ERR: 8;
    readonly NOT_SUPPORTED_ERR: 9;
    readonly INVALID_STATE_ERR: 11;
    readonly SYNTAX_ERR: 12;
    readonly INVALID_ACCESS_ERR: 15;
    readonly NETWORK_ERR: 19;
    readonly ABORT_ERR: 20;
    readonly TIMEOUT_ERR: 23;
    readonly DATA_CLONE_ERR: 25;
};

interface EventInit {
    bubbles?: boolean;
    cancelable?: boolean;
    composed?: boolean;
}

/** An event. There is no tree: events are only delivered to the target they are dispatched on. */
interface Event {
    readonly type: string;
    readonly target: EventTarget | null;
    readonly currentTarget: EventTarget | null;
    readonly eventPhase: number;
    readonly bubbles: boolean;
    readonly cancelable: boolean;
    readonly composed: boolean;
    readonly defaultPrevented: boolean;
    readonly isTrusted: boolean;
    readonly timeStamp: number;
    composedPath(): EventTarget[];
    preventDefault(): void;
    stopPropagation(): void;
    stopImmediatePropagation(): void;
}
declare var Event: {
    new (type: string, eventInitDict?: EventInit): Event;
    prototype: Event;
    readonly NONE: 0;
    readonly CAPTURING_PHASE: 1;
    readonly AT_TARGET: 2;
    readonly BUBBLING_PHASE: 3;
};

interface CustomEventInit<T = any> extends EventInit {
    detail?: T;
}
interface CustomEvent<T = any> extends Event {
    readonly detail: T;
}
declare var CustomEvent: { new <T = any>(type: string, eventInitDict?: CustomEventInit<T>): CustomEvent<T>; prototype: CustomEvent };

interface EventListener {
    (event: Event): void;
}
interface EventListenerObject {
    handleEvent(event: Event): void;
}
type EventListenerOrEventListenerObject = EventListener | EventListenerObject;

interface AddEventListenerOptions {
    capture?: boolean;
    /** Remove the listener after its first call. */
    once?: boolean;
    passive?: boolean;
    /** Remove the listener when this signal aborts. */
    signal?: AbortSignal;
}

/**
 * An object events are dispatched on. An error thrown by a listener does not stop the dispatch: it is reported as an
 * unhandled rejection, which ends the thread that dispatched, as an uncaught error does.
 */
interface EventTarget {
    addEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: AddEventListenerOptions | boolean): void;
    removeEventListener(type: string, callback: EventListenerOrEventListenerObject | null, options?: { capture?: boolean } | boolean): void;
    /** Call the listeners of `event.type`; `false` if a listener cancelled the (cancelable) event. */
    dispatchEvent(event: Event): boolean;
}
declare var EventTarget: { new (): EventTarget; prototype: EventTarget };

interface AbortSignalEventMap {
    abort: Event;
}

/** Tells an operation to stop. Obtain one from an `AbortController`, `AbortSignal.abort()`, `timeout()` or `any()`. */
interface AbortSignal extends EventTarget {
    readonly aborted: boolean;
    /** Why the signal aborted (a `DOMException` named `AbortError` unless a reason was given). */
    readonly reason: any;
    onabort: ((this: AbortSignal, event: Event) => any) | null;
    /** Throw the reason if the signal is aborted. */
    throwIfAborted(): void;
    addEventListener<K extends keyof AbortSignalEventMap>(type: K, listener: (this: AbortSignal, ev: AbortSignalEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
    addEventListener(type: string, listener: EventListenerOrEventListenerObject, options?: AddEventListenerOptions | boolean): void;
}
declare var AbortSignal: {
    prototype: AbortSignal;
    new (): AbortSignal;
    /** An already aborted signal. */
    abort(reason?: any): AbortSignal;
    /** A signal that aborts after `milliseconds` with a `TimeoutError`. It does not keep a program alive. */
    timeout(milliseconds: number): AbortSignal;
    /** A signal that aborts as soon as any of `signals` does, with its reason. */
    any(signals: Iterable<AbortSignal>): AbortSignal;
};

interface AbortController {
    readonly signal: AbortSignal;
    abort(reason?: any): void;
}
declare var AbortController: { new (): AbortController; prototype: AbortController };

// --- URL ---

/** An `application/x-www-form-urlencoded` list of name / value pairs; of a `URL#searchParams`, live. */
interface URLSearchParams extends Iterable<[string, string]> {
    readonly size: number;
    append(name: string, value: string): void;
    /** Remove all pairs of that name (and value, if given). */
    delete(name: string, value?: string): void;
    get(name: string): string | null;
    getAll(name: string): string[];
    has(name: string, value?: string): boolean;
    /** Replace the first pair of that name, remove the others (append if there is none). */
    set(name: string, value: string): void;
    /** Sort the pairs by name (stable, by UTF-16 code units). */
    sort(): void;
    forEach(callback: (value: string, key: string, parent: URLSearchParams) => void, thisArg?: any): void;
    keys(): IterableIterator<string>;
    values(): IterableIterator<string>;
    entries(): IterableIterator<[string, string]>;
    [Symbol.iterator](): IterableIterator<[string, string]>;
    toString(): string;
}
declare var URLSearchParams: {
    new (init?: string | Record<string, string> | Iterable<[string, string]> | URLSearchParams): URLSearchParams;
    prototype: URLSearchParams;
};

/**
 * A URL as the URL Standard parses it. Host names are mapped to ASCII with NFKC, lower-casing and Punycode (not the
 * full UTS #46 tables).
 */
interface URL {
    href: string;
    readonly origin: string;
    protocol: string;
    username: string;
    password: string;
    host: string;
    hostname: string;
    port: string;
    pathname: string;
    search: string;
    readonly searchParams: URLSearchParams;
    hash: string;
    toString(): string;
    toJSON(): string;
}
declare var URL: {
    /** Throws a `TypeError` (code `ERR_INVALID_URL`) if the URL, resolved against `base`, is invalid. */
    new (url: string | URL, base?: string | URL): URL;
    prototype: URL;
    canParse(url: string | URL, base?: string | URL): boolean;
    /** Like the constructor, but returns `null` instead of throwing. */
    parse(url: string | URL, base?: string | URL): URL | null;
};

// --- structuredClone ---

interface StructuredSerializeOptions {
    /** `ArrayBuffer`s to move instead of copy (the source buffer is detached). */
    transfer?: ArrayBuffer[];
}

/**
 * A deep copy of `value` that keeps shared references and cycles: primitives, boxed primitives, `Date`, `RegExp`,
 * `ArrayBuffer`, typed arrays, `DataView`, `Map`, `Set`, arrays, plain objects (own enumerable string keys; getters are
 * read, prototypes dropped) and the standard error types. Anything else (functions, symbols, promises, `URL`, …) throws a
 * `DOMException` named `DataCloneError`.
 */
declare function structuredClone<T = any>(value: T, options?: StructuredSerializeOptions): T;

// --- Fetch ---

type HeadersInit = Headers | Iterable<[string, string]> | Record<string, string>;

/** HTTP headers; names are case-insensitive and listed in lower case, sorted. */
interface Headers extends Iterable<[string, string]> {
    append(name: string, value: string): void;
    delete(name: string): void;
    /** All values of the header, joined with `, `. */
    get(name: string): string | null;
    getSetCookie(): string[];
    has(name: string): boolean;
    set(name: string, value: string): void;
    forEach(callback: (value: string, name: string, parent: Headers) => void, thisArg?: any): void;
    keys(): IterableIterator<string>;
    values(): IterableIterator<string>;
    entries(): IterableIterator<[string, string]>;
    [Symbol.iterator](): IterableIterator<[string, string]>;
}
declare var Headers: { new (init?: HeadersInit): Headers; prototype: Headers };

type BodyInit = string | ArrayBuffer | ArrayBufferView | URLSearchParams;

interface Body {
    readonly bodyUsed: boolean;
    arrayBuffer(): Promise<ArrayBuffer>;
    bytes(): Promise<Uint8Array>;
    json(): Promise<any>;
    /** The body decoded as UTF-8. */
    text(): Promise<string>;
}

type RequestRedirect = "error" | "follow" | "manual";

interface RequestInit {
    method?: string;
    headers?: HeadersInit;
    body?: BodyInit | null;
    /** `"follow"` (default), `"manual"` (the 3xx response is returned) or `"error"` (a redirect rejects). */
    redirect?: RequestRedirect;
    /** Abort the request: the promise rejects with the signal's reason. */
    signal?: AbortSignal | null;
}

interface Request extends Body {
    readonly method: string;
    readonly url: string;
    readonly headers: Headers;
    readonly redirect: RequestRedirect;
    readonly signal: AbortSignal;
    clone(): Request;
}
declare var Request: { new (input: string | URL | Request, init?: RequestInit): Request; prototype: Request };

interface ResponseInit {
    status?: number;
    statusText?: string;
    headers?: HeadersInit;
}

interface Response extends Body {
    readonly type: "basic" | "default" | "error";
    /** The requested URL (a redirect target is not reported). */
    readonly url: string;
    /** Always `false`: redirects are followed without being reported. */
    readonly redirected: boolean;
    readonly status: number;
    readonly ok: boolean;
    readonly statusText: string;
    readonly headers: Headers;
    clone(): Response;
}
declare var Response: {
    new (body?: BodyInit | null, init?: ResponseInit): Response;
    prototype: Response;
    error(): Response;
    json(data: any, init?: ResponseInit): Response;
    redirect(url: string | URL, status?: number): Response;
};

/**
 * Make an HTTP request (over the computer's `internal/http`, so the server's `http` rules apply). Resolves with the
 * response once it has been received completely, for any status; rejects with a `TypeError("fetch failed", { cause })`
 * if the request could not be made (also when HTTP is turned off), or with the signal's reason if it aborted. A
 * pending request keeps the program alive.
 */
declare function fetch(input: string | URL | Request, init?: RequestInit): Promise<Response>;

// --- WebSocket ---

interface MessageEventInit<T = any> extends EventInit {
    data?: T;
    origin?: string;
    lastEventId?: string;
}
interface MessageEvent<T = any> extends Event {
    /** A string for text frames, an `ArrayBuffer` for binary frames. */
    readonly data: T;
    readonly origin: string;
    readonly lastEventId: string;
    readonly source: null;
    readonly ports: readonly any[];
}
declare var MessageEvent: { new <T = any>(type: string, eventInitDict?: MessageEventInit<T>): MessageEvent<T>; prototype: MessageEvent };

interface CloseEventInit extends EventInit {
    wasClean?: boolean;
    code?: number;
    reason?: string;
}
interface CloseEvent extends Event {
    readonly wasClean: boolean;
    readonly code: number;
    readonly reason: string;
}
declare var CloseEvent: { new (type: string, eventInitDict?: CloseEventInit): CloseEvent; prototype: CloseEvent };

interface WebSocketEventMap {
    close: CloseEvent;
    error: Event;
    message: MessageEvent;
    open: Event;
}

/** Options of the second constructor argument besides a list of subprotocols (as in Node's `WebSocket`). */
interface WebSocketInit {
    protocols?: string | string[];
    /** Extra headers of the handshake request. */
    headers?: Record<string, string>;
}

/**
 * A WebSocket connection (`ws:`, `wss:`; `http:` and `https:` URLs are mapped). Binary messages arrive as `ArrayBuffer`s
 * (`binaryType` is always `"arraybuffer"`). `close()` ends the connection without a closing handshake. A connecting or
 * open socket keeps the program alive until it is closed.
 */
interface WebSocket extends EventTarget {
    readonly url: string;
    readonly readyState: 0 | 1 | 2 | 3;
    readonly bufferedAmount: number;
    readonly extensions: string;
    /** The subprotocol the server selected. */
    readonly protocol: string;
    binaryType: "arraybuffer";
    onclose: ((this: WebSocket, ev: CloseEvent) => any) | null;
    onerror: ((this: WebSocket, ev: Event) => any) | null;
    onmessage: ((this: WebSocket, ev: MessageEvent) => any) | null;
    onopen: ((this: WebSocket, ev: Event) => any) | null;
    /** Send a text (string) or binary message; throws an `InvalidStateError` while connecting. */
    send(data: string | ArrayBuffer | ArrayBufferView): void;
    /** `code` must be 1000 or 3000–4999, `reason` at most 123 bytes of UTF-8. */
    close(code?: number, reason?: string): void;
    readonly CONNECTING: 0;
    readonly OPEN: 1;
    readonly CLOSING: 2;
    readonly CLOSED: 3;
    addEventListener<K extends keyof WebSocketEventMap>(type: K, listener: (this: WebSocket, ev: WebSocketEventMap[K]) => any, options?: AddEventListenerOptions | boolean): void;
    addEventListener(type: string, listener: EventListenerOrEventListenerObject, options?: AddEventListenerOptions | boolean): void;
}
declare var WebSocket: {
    new (url: string | URL, protocols?: string | string[] | WebSocketInit): WebSocket;
    prototype: WebSocket;
    readonly CONNECTING: 0;
    readonly OPEN: 1;
    readonly CLOSING: 2;
    readonly CLOSED: 3;
};
