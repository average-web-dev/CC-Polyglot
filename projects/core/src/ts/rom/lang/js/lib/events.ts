// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/events.ts — Node's `events` module: the EventEmitter class plus its helpers.
//
//   import EventEmitter from 'events';                   class Job extends EventEmitter { … }
//   import { once, on } from 'events';
//   let [code] = await once(child, 'exit');              the arguments of the next 'exit' (rejects on 'error')
//   for await (let [line] of on(rl, 'line')) { … }       every 'line', until the loop is left
//
// As in Node, the module *is* the EventEmitter class (`require('events') === require('events').EventEmitter`), with
// the helpers as its static members. The computer's event bus (redstone, timer, peripheral, …) is not here: it is
// `system.on` / `system.emit` (#62).

import { EventEmitter, errorMonitor } from '/rom/lang/js/lib/internal/emitter';
import { AbortError } from '/rom/lang/js/lib/internal/errors';
import { validateFunction, validateInteger, validateObject } from '/rom/lang/js/lib/internal/validators';

type Listener = (...args: any[]) => void;

/** What the helpers need of an emitter: Node's `on` / `off` pair. */
interface EmitterLike {
    on(event: string | symbol, listener: Listener): unknown;
    off?(event: string | symbol, listener: Listener): unknown;
    removeListener?(event: string | symbol, listener: Listener): unknown;
}

interface AbortSignalLike {
    readonly aborted: boolean;
    readonly reason?: unknown;
    addEventListener?(type: 'abort', listener: () => void, options?: { once?: boolean }): void;
    removeEventListener?(type: 'abort', listener: () => void): void;
}

interface HelperOptions { signal?: AbortSignalLike; }

function checkEmitter(emitter: unknown): asserts emitter is EmitterLike {
    validateObject(emitter, 'emitter', { allowFunction: true });
    validateFunction((emitter as EmitterLike).on, 'emitter.on');
}

function remove(emitter: EmitterLike, event: string | symbol, listener: Listener): void {
    if (typeof emitter.off === 'function') emitter.off(event, listener);
    else if (typeof emitter.removeListener === 'function') emitter.removeListener(event, listener);
}

function abortError(signal: AbortSignalLike): AbortError {
    let err = new AbortError();
    (err as { cause?: unknown }).cause = signal.reason;
    return err;
}

/**
 * A promise of the arguments of the next `event` of `emitter`. It rejects with the error if the emitter emits
 * 'error' first (unless `event` is 'error' itself), or with an AbortError when `options.signal` aborts.
 */
export function once(emitter: EmitterLike, event: string | symbol, options: HelperOptions = {}): Promise<any[]> {
    checkEmitter(emitter);
    let signal = options.signal;
    if (signal?.aborted) return Promise.reject(abortError(signal));
    return new Promise<any[]>((resolve, reject) => {
        let cleanup = (): void => {
            remove(emitter, event, onEvent);
            if (event !== 'error') remove(emitter, 'error', onError);
            signal?.removeEventListener?.('abort', onAbort);
        };
        let onEvent = (...args: any[]): void => { cleanup(); resolve(args); };
        let onError = (err: unknown): void => { cleanup(); reject(err); };
        let onAbort = (): void => { cleanup(); reject(abortError(signal!)); };
        emitter.on(event, onEvent);
        if (event !== 'error') emitter.on('error', onError);
        signal?.addEventListener?.('abort', onAbort, { once: true });
    });
}

/**
 * An async iterator over every `event` of `emitter` (each value is the array of its arguments), from now until the
 * loop is left (`return()`), the emitter emits 'error' (the iterator throws it), or `options.signal` aborts.
 * Events that arrive faster than they are consumed are queued.
 */
export function on(emitter: EmitterLike, event: string | symbol, options: HelperOptions = {}): AsyncIterableIterator<any[]> {
    checkEmitter(emitter);
    let signal = options.signal;
    let queued: any[][] = [];
    let waiting: { resolve: (r: IteratorResult<any[]>) => void; reject: (e: unknown) => void }[] = [];
    let error: unknown = undefined;
    let failed = false;
    let done = false;

    let finish = (): void => {
        if (done) return;
        done = true;
        remove(emitter, event, onEvent);
        if (event !== 'error') remove(emitter, 'error', onError);
        signal?.removeEventListener?.('abort', onAbort);
    };
    let fail = (err: unknown): void => {
        finish();
        let first = waiting.shift();
        if (first !== undefined) first.reject(err);
        else { error = err; failed = true; }
        for (let w of waiting.splice(0)) w.resolve({ value: undefined, done: true });
    };
    let onEvent = (...args: any[]): void => {
        let w = waiting.shift();
        if (w !== undefined) w.resolve({ value: args, done: false });
        else queued.push(args);
    };
    let onError = (err: unknown): void => fail(err);
    let onAbort = (): void => fail(abortError(signal!));

    let iterator: AsyncIterableIterator<any[]> = {
        next(): Promise<IteratorResult<any[]>> {
            if (queued.length > 0) return Promise.resolve({ value: queued.shift()!, done: false });
            if (failed) {
                failed = false;
                let err = error;
                error = undefined;
                return Promise.reject(err);
            }
            if (done) return Promise.resolve({ value: undefined, done: true });
            return new Promise((resolve, reject) => waiting.push({ resolve, reject }));
        },
        return(): Promise<IteratorResult<any[]>> {
            finish();
            queued.length = 0;
            for (let w of waiting.splice(0)) w.resolve({ value: undefined, done: true });
            return Promise.resolve({ value: undefined, done: true });
        },
        throw(err: unknown): Promise<IteratorResult<any[]>> {
            fail(err);
            return iterator.next();
        },
        [Symbol.asyncIterator]() { return iterator; },
    };

    if (signal?.aborted) {
        fail(abortError(signal));
        return iterator;
    }
    emitter.on(event, onEvent);
    if (event !== 'error') emitter.on('error', onError);
    signal?.addEventListener?.('abort', onAbort, { once: true });
    return iterator;
}

/** The listeners of `event` on `emitter` (Node's `events.getEventListeners`). */
export function getEventListeners(emitter: EventEmitter, event: string | symbol): Listener[] {
    return emitter.listeners(event);
}

/** The listener limit of `emitter`. */
export function getMaxListeners(emitter: EventEmitter): number {
    return emitter.getMaxListeners();
}

/** Set the listener limit of `emitters`, or with none, the default for new emitters. */
export function setMaxListeners(n: number = defaults.defaultMaxListeners, ...emitters: EventEmitter[]): void {
    validateInteger(n, 'n', 0);
    if (emitters.length === 0) defaults.defaultMaxListeners = n;
    else for (let emitter of emitters) emitter.setMaxListeners(n);
}

/** @deprecated Node's `events.listenerCount(emitter, event)`; use `emitter.listenerCount(event)`. */
export function listenerCount(emitter: EventEmitter, event: string | symbol): number {
    return emitter.listenerCount(event);
}

const defaults = { defaultMaxListeners: 10 };

// The module is the class; the helpers are its static members, as in Node.
let statics: Record<string, unknown> = {
    EventEmitter, errorMonitor, once, on, getEventListeners, getMaxListeners, setMaxListeners, listenerCount,
};
for (let key of Object.keys(statics)) {
    Object.defineProperty(EventEmitter, key, { value: statics[key], writable: true, enumerable: true, configurable: true });
}
Object.defineProperty(EventEmitter, 'defaultMaxListeners', {
    get: () => defaults.defaultMaxListeners,
    set: (n: number) => setMaxListeners(n),
    enumerable: true,
    configurable: true,
});
// The module's value is the class (Node's "module.exports" export: require('events') === EventEmitter, also on
// GraalJS); EventEmitter and errorMonitor are named exports for ES module importers, as in Node.
export { EventEmitter, errorMonitor, EventEmitter as 'module.exports' };
