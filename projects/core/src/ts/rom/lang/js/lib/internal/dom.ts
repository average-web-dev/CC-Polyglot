// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/dom.ts — the small part of the DOM the web-standard globals build on: `DOMException`, `Event`,
// `CustomEvent`, `EventTarget`, `AbortController` and `AbortSignal` (`abort`, `timeout`, `any`, `throwIfAborted`).
// Dispatch has no tree (no capture / bubble phases): a target just calls its own listeners. Installed lazily by
// /rom/lang/js/lib/internal/globals; `fetch` and `WebSocket` use it too.

import events from 'internal/events';
import * as timers from '/rom/lang/js/lib/timers';
import { ERR_INVALID_ARG_TYPE, ERR_MISSING_ARGS, ERR_OUT_OF_RANGE } from '/rom/lang/js/lib/internal/errors';
import { TIMEOUT_MAX } from '/rom/lang/js/lib/internal/constants';

// ── DOMException ─────────────────────────────────────────────────────────────

/** Legacy error names with their code (WebIDL "DOMException names"); other names have code 0. */
const LEGACY_CODES: Record<string, number> = {
    IndexSizeError: 1, HierarchyRequestError: 3, WrongDocumentError: 4, InvalidCharacterError: 5,
    NoModificationAllowedError: 7, NotFoundError: 8, NotSupportedError: 9, InUseAttributeError: 10,
    InvalidStateError: 11, SyntaxError: 12, InvalidModificationError: 13, NamespaceError: 14,
    InvalidAccessError: 15, TypeMismatchError: 17, SecurityError: 18, NetworkError: 19, AbortError: 20,
    URLMismatchError: 21, QuotaExceededError: 22, TimeoutError: 23, InvalidNodeTypeError: 24, DataCloneError: 25,
};

const CODE_CONSTANTS: Record<string, number> = {
    INDEX_SIZE_ERR: 1, DOMSTRING_SIZE_ERR: 2, HIERARCHY_REQUEST_ERR: 3, WRONG_DOCUMENT_ERR: 4,
    INVALID_CHARACTER_ERR: 5, NO_DATA_ALLOWED_ERR: 6, NO_MODIFICATION_ALLOWED_ERR: 7, NOT_FOUND_ERR: 8,
    NOT_SUPPORTED_ERR: 9, INUSE_ATTRIBUTE_ERR: 10, INVALID_STATE_ERR: 11, SYNTAX_ERR: 12,
    INVALID_MODIFICATION_ERR: 13, NAMESPACE_ERR: 14, INVALID_ACCESS_ERR: 15, VALIDATION_ERR: 16,
    TYPE_MISMATCH_ERR: 17, SECURITY_ERR: 18, NETWORK_ERR: 19, ABORT_ERR: 20, URL_MISMATCH_ERR: 21,
    QUOTA_EXCEEDED_ERR: 22, TIMEOUT_ERR: 23, INVALID_NODE_TYPE_ERR: 24, DATA_CLONE_ERR: 25,
};

export interface DOMExceptionOptions {
    name?: string;
    cause?: unknown;
}

export class DOMException extends Error {
    constructor(message: unknown = '', options: string | DOMExceptionOptions = 'Error') {
        super(String(message));
        let name = 'Error';
        if (typeof options === 'object' && options !== null) {
            if (options.name !== undefined) name = String(options.name);
            if ('cause' in options) {
                Object.defineProperty(this, 'cause', { value: options.cause, writable: true, configurable: true });
            }
        } else if (options !== undefined) {
            name = String(options);
        }
        // `name` and `message` are accessors on the prototype in browsers; an own, non-enumerable property is the
        // same for every observable purpose and keeps `Error`'s own machinery out of the way.
        Object.defineProperty(this, 'name', { value: name, writable: true, configurable: true });
    }

    get code(): number { return LEGACY_CODES[this.name] ?? 0; }
}

for (let name of Object.keys(CODE_CONSTANTS)) {
    Object.defineProperty(DOMException, name, { value: CODE_CONSTANTS[name], enumerable: true });
    Object.defineProperty(DOMException.prototype, name, { value: CODE_CONSTANTS[name], enumerable: true });
}

// ── Event ────────────────────────────────────────────────────────────────────

export interface EventInit {
    bubbles?: boolean;
    cancelable?: boolean;
    composed?: boolean;
}

/** The flags dispatch sets on an event, kept off the public object. */
interface DispatchState {
    target: EventTarget | null;
    currentTarget: EventTarget | null;
    phase: number;
    stopped: boolean;
    immediateStopped: boolean;
    canceled: boolean;
    dispatching: boolean;
    passive: boolean;
}

const eventStates = new WeakMap<Event, DispatchState>();

function stateOf(event: Event): DispatchState {
    let state = eventStates.get(event);
    if (state === undefined) throw new TypeError('Illegal invocation');
    return state;
}

export class Event {
    static readonly NONE = 0;
    static readonly CAPTURING_PHASE = 1;
    static readonly AT_TARGET = 2;
    static readonly BUBBLING_PHASE = 3;

    readonly #type: string;
    readonly #bubbles: boolean;
    readonly #cancelable: boolean;
    readonly #composed: boolean;
    readonly #timeStamp = Date.now();

    constructor(type: unknown, init: EventInit = {}) {
        if (arguments.length === 0) throw new ERR_MISSING_ARGS('type');
        if (init !== undefined && init !== null && typeof init !== 'object' && typeof init !== 'function') {
            throw new ERR_INVALID_ARG_TYPE('eventInitDict', 'Object', init);
        }
        this.#type = String(type);
        this.#bubbles = Boolean(init?.bubbles);
        this.#cancelable = Boolean(init?.cancelable);
        this.#composed = Boolean(init?.composed);
        eventStates.set(this, {
            target: null, currentTarget: null, phase: 0, stopped: false, immediateStopped: false, canceled: false,
            dispatching: false, passive: false,
        });
    }

    get type(): string { return this.#type; }
    get target(): EventTarget | null { return stateOf(this).target; }
    get srcElement(): EventTarget | null { return stateOf(this).target; }
    get currentTarget(): EventTarget | null { return stateOf(this).currentTarget; }
    get eventPhase(): number { return stateOf(this).phase; }
    get bubbles(): boolean { return this.#bubbles; }
    get cancelable(): boolean { return this.#cancelable; }
    get composed(): boolean { return this.#composed; }
    get isTrusted(): boolean { return false; }
    get timeStamp(): number { return this.#timeStamp; }
    get defaultPrevented(): boolean { let s = stateOf(this); return this.#cancelable && s.canceled; }
    get cancelBubble(): boolean { return stateOf(this).stopped; }
    set cancelBubble(value: boolean) { if (value) stateOf(this).stopped = true; }
    get returnValue(): boolean { return !this.defaultPrevented; }
    set returnValue(value: boolean) { if (!value) this.preventDefault(); }

    composedPath(): EventTarget[] {
        let { currentTarget } = stateOf(this);
        return currentTarget === null ? [] : [currentTarget];
    }

    preventDefault(): void {
        let state = stateOf(this);
        if (this.#cancelable && !state.passive) state.canceled = true;
    }

    stopPropagation(): void { stateOf(this).stopped = true; }

    stopImmediatePropagation(): void {
        let state = stateOf(this);
        state.stopped = true;
        state.immediateStopped = true;
    }

    get [Symbol.toStringTag](): string { return 'Event'; }
}

export interface CustomEventInit<T = unknown> extends EventInit {
    detail?: T;
}

export class CustomEvent<T = unknown> extends Event {
    readonly #detail: T | null;

    constructor(type: unknown, init: CustomEventInit<T> = {}) {
        super(type, init);
        this.#detail = init?.detail ?? null;
    }

    get detail(): T | null { return this.#detail; }

    get [Symbol.toStringTag](): string { return 'CustomEvent'; }
}

// ── EventTarget ──────────────────────────────────────────────────────────────

export type EventListenerLike = ((event: Event) => unknown) | { handleEvent(event: Event): unknown };

export interface AddEventListenerOptions {
    capture?: boolean;
    once?: boolean;
    passive?: boolean;
    signal?: AbortSignal;
}

interface Registration {
    type: string;
    callback: EventListenerLike;
    capture: boolean;
    once: boolean;
    passive: boolean;
    removed: boolean;
}

const targetListeners = new WeakMap<EventTarget, Registration[]>();

function listenersOf(target: EventTarget): Registration[] {
    let list = targetListeners.get(target);
    if (list === undefined) {
        list = [];
        targetListeners.set(target, list);
    }
    return list;
}

function reportError(error: unknown): void {
    // Like a browser's "report the exception" and Node's EventTarget: the error is not the dispatcher's, it is thrown
    // from a microtask, i.e. it is an uncaught error that ends the thread that dispatched (the program), with the
    // listener's own error.
    events.queueMicrotask(() => { throw error; });
}

export class EventTarget {
    constructor() {
        listenersOf(this);
    }

    addEventListener(type: unknown, callback: EventListenerLike | null, options?: boolean | AddEventListenerOptions): void {
        if (arguments.length < 2) throw new ERR_MISSING_ARGS('type', 'listener');
        if (callback === null || callback === undefined) return;
        if (typeof callback !== 'function' && (typeof callback !== 'object' || typeof callback.handleEvent !== 'function')) {
            throw new ERR_INVALID_ARG_TYPE('listener', ['EventListener', 'EventListenerObject'], callback);
        }
        let capture = typeof options === 'boolean' ? options : Boolean(options?.capture);
        let once = typeof options === 'object' && options !== null && Boolean(options.once);
        let passive = typeof options === 'object' && options !== null && Boolean(options.passive);
        let signal = typeof options === 'object' && options !== null ? options.signal : undefined;
        if (signal !== undefined && !(signal instanceof AbortSignal)) {
            throw new ERR_INVALID_ARG_TYPE('options.signal', 'AbortSignal', signal);
        }
        if (signal?.aborted) return;
        let name = String(type);
        let list = listenersOf(this);
        for (let existing of list) {
            if (existing.type === name && existing.callback === callback && existing.capture === capture) return;
        }
        let registration: Registration = { type: name, callback, capture, once, passive, removed: false };
        list.push(registration);
        if (signal !== undefined) {
            signal.addEventListener('abort', () => { this.removeEventListener(name, callback, capture); }, { once: true });
        }
    }

    removeEventListener(type: unknown, callback: EventListenerLike | null, options?: boolean | { capture?: boolean }): void {
        if (arguments.length < 2) throw new ERR_MISSING_ARGS('type', 'listener');
        if (callback === null || callback === undefined) return;
        let capture = typeof options === 'boolean' ? options : Boolean(options?.capture);
        let name = String(type);
        let list = listenersOf(this);
        for (let i = 0; i < list.length; i++) {
            let registration = list[i];
            if (registration.type === name && registration.callback === callback && registration.capture === capture) {
                registration.removed = true;
                list.splice(i, 1);
                return;
            }
        }
    }

    dispatchEvent(event: Event): boolean {
        if (!(event instanceof Event)) throw new ERR_INVALID_ARG_TYPE('event', 'Event', event);
        let state = stateOf(event);
        if (state.dispatching) throw new DOMException('The event is already being dispatched.', 'InvalidStateError');
        state.dispatching = true;
        state.target = this;
        state.currentTarget = this;
        state.phase = Event.AT_TARGET;
        // Snapshot: listeners added during the dispatch do not run in it, removed ones do not run at all.
        let snapshot = listenersOf(this).filter((r) => r.type === event.type);
        for (let registration of snapshot) {
            if (registration.removed) continue;
            if (registration.once) this.removeEventListener(registration.type, registration.callback, registration.capture);
            state.passive = registration.passive;
            try {
                let callback = registration.callback;
                if (typeof callback === 'function') callback.call(this, event);
                else callback.handleEvent(event);
            } catch (e) {
                reportError(e);
            }
            state.passive = false;
            if (state.immediateStopped) break;
        }
        state.dispatching = false;
        state.currentTarget = null;
        state.phase = Event.NONE;
        state.stopped = false;
        state.immediateStopped = false;
        return !event.defaultPrevented;
    }

    get [Symbol.toStringTag](): string { return 'EventTarget'; }
}

for (let name of ['NONE', 'CAPTURING_PHASE', 'AT_TARGET', 'BUBBLING_PHASE']) {
    Object.defineProperty(Event.prototype, name, { value: (Event as any)[name], enumerable: true });
}

// ── Event handler attributes (`onopen`, `onabort`, …) ────────────────────────

const handlerTable = new WeakMap<EventTarget, Record<string, { handler: unknown }>>();

/**
 * Define `on<type>` accessors on `proto` for each event type, as WebIDL "event handler IDL attributes": setting a
 * function (re)places the one handler, anything else clears it; the handler is registered as a listener when it is
 * first set, so it keeps its place among `addEventListener` listeners.
 */
export function defineEventHandlers(proto: EventTarget, types: string[]): void {
    for (let type of types) {
        Object.defineProperty(proto, 'on' + type, {
            enumerable: true,
            configurable: true,
            get(this: EventTarget): unknown {
                return handlerTable.get(this)?.[type]?.handler ?? null;
            },
            set(this: EventTarget, value: unknown) {
                let slots = handlerTable.get(this);
                if (slots === undefined) {
                    slots = {};
                    handlerTable.set(this, slots);
                }
                let slot = slots[type];
                let handler = typeof value === 'function' || (typeof value === 'object' && value !== null) ? value : null;
                if (slot === undefined) {
                    slot = slots[type] = { handler: null };
                    let current = slot;
                    this.addEventListener(type, (event: Event) => {
                        let fn = current.handler;
                        if (typeof fn === 'function') fn.call(this, event);
                    });
                }
                slot.handler = handler;
            },
        });
    }
}

// ── AbortSignal / AbortController ────────────────────────────────────────────

interface SignalState {
    aborted: boolean;
    reason: unknown;
}

const signalStates = new WeakMap<AbortSignal, SignalState>();
let constructing = false;

function createSignal(): AbortSignal {
    constructing = true;
    try {
        return new AbortSignal();
    } finally {
        constructing = false;
    }
}

function signalState(signal: AbortSignal): SignalState {
    let state = signalStates.get(signal);
    if (state === undefined) throw new TypeError('Illegal invocation');
    return state;
}

function abortReason(): DOMException {
    return new DOMException('This operation was aborted', 'AbortError');
}

/** Signals made by `AbortSignal.any` that follow a source signal. */
const dependents = new WeakMap<AbortSignal, AbortSignal[]>();

/** Mark `signal` and the signals that follow it as aborted (not yet firing anything), in firing order. */
function markAborted(signal: AbortSignal, reason: unknown, marked: AbortSignal[]): void {
    let state = signalState(signal);
    if (state.aborted) return;
    state.aborted = true;
    state.reason = reason;
    marked.push(signal);
    for (let dependent of dependents.get(signal) ?? []) markAborted(dependent, reason, marked);
}

/** "Signal abort": mark the signal and its dependents, then fire `abort` on each of them. */
function signalAbort(signal: AbortSignal, reason: unknown): void {
    let marked: AbortSignal[] = [];
    markAborted(signal, reason === undefined ? abortReason() : reason, marked);
    for (let aborted of marked) aborted.dispatchEvent(new Event('abort'));
}

export interface AbortSignal {
    onabort: ((event: Event) => unknown) | null;
}

export class AbortSignal extends EventTarget {
    constructor() {
        if (!constructing) throw new TypeError('Illegal constructor');
        super();
        signalStates.set(this, { aborted: false, reason: undefined });
    }

    get aborted(): boolean { return signalState(this).aborted; }
    get reason(): unknown { return signalState(this).reason; }

    throwIfAborted(): void {
        let state = signalState(this);
        if (state.aborted) throw state.reason;
    }

    static abort(reason?: unknown): AbortSignal {
        let signal = createSignal();
        signalAbort(signal, reason);
        return signal;
    }

    static timeout(milliseconds: unknown): AbortSignal {
        if (typeof milliseconds !== 'number') throw new ERR_INVALID_ARG_TYPE('delay', 'number', milliseconds);
        if (!Number.isInteger(milliseconds) || milliseconds < 0 || milliseconds > Number.MAX_SAFE_INTEGER) {
            throw new ERR_OUT_OF_RANGE('delay', '>= 0 && <= 9007199254740991', milliseconds);
        }
        let signal = createSignal();
        // Timers take at most 2^31-1 ms (a longer delay would become 1 ms), so a longer wait is made in steps.
        // Unref'd, like Node's: a pending timeout signal does not keep a program alive.
        const arm = (remaining: number): void => {
            let step = Math.min(remaining, TIMEOUT_MAX);
            timers.setTimeout(() => {
                if (remaining > step) arm(remaining - step);
                else signalAbort(signal, new DOMException('The operation was aborted due to timeout', 'TimeoutError'));
            }, step).unref();
        };
        arm(milliseconds);
        return signal;
    }

    static any(signals: Iterable<AbortSignal>): AbortSignal {
        if (signals === null || signals === undefined || typeof (signals as any)[Symbol.iterator] !== 'function') {
            throw new ERR_INVALID_ARG_TYPE('signals', 'Iterable', signals);
        }
        let sources = [...signals];
        for (let source of sources) {
            if (!(source instanceof AbortSignal)) throw new ERR_INVALID_ARG_TYPE('signals', 'AbortSignal[]', source);
        }
        let result = createSignal();
        for (let source of sources) {
            if (source.aborted) {
                signalAbort(result, source.reason);
                return result;
            }
        }
        // The result is marked aborted together with its source, before any `abort` listener runs.
        for (let source of sources) {
            let list = dependents.get(source);
            if (list === undefined) dependents.set(source, [result]); else list.push(result);
        }
        return result;
    }

    get [Symbol.toStringTag](): string { return 'AbortSignal'; }
}

defineEventHandlers(AbortSignal.prototype, ['abort']);

export class AbortController {
    readonly #signal = createSignal();

    get signal(): AbortSignal { return this.#signal; }

    abort(reason?: unknown): void {
        signalAbort(this.#signal, reason);
    }

    get [Symbol.toStringTag](): string { return 'AbortController'; }
}
