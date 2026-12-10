// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/timers/promises.ts — Node's `timers/promises` (#45): setTimeout/setImmediate returning promises,
// setInterval as an async iterator, and `scheduler.wait`/`scheduler.yield`. Built on /rom/lang/js/lib/timers, so delays are
// rounded up to whole ticks and the timers belong to the calling thread.
//
// `options.ref = false` unrefs the timer (it does not keep a shell job alive). `options.signal` (an AbortSignal) cancels
// the wait: the promise rejects with an `AbortError` (code `ABORT_ERR`, `cause` = the signal's reason), at once if the
// signal is already aborted; `setInterval`'s iterator throws it from `next()`.

import * as timers from '/rom/lang/js/lib/timers';
import { AbortError, ERR_INVALID_ARG_TYPE } from '/rom/lang/js/lib/internal/errors';

type DomModule = typeof import('/rom/lang/js/lib/internal/dom');

/** The module is only loaded by programs that pass a signal. */
function dom(): DomModule { return require('/rom/lang/js/lib/internal/dom') as DomModule; }

/** The options' signal: `undefined` for none, an error for anything that is not an `AbortSignal`. */
function signalOf(options: TimerOptions | undefined): AbortSignal | undefined {
    let signal = options?.signal;
    if (signal === undefined) return undefined;
    if (!(signal instanceof dom().AbortSignal)) throw new ERR_INVALID_ARG_TYPE('options.signal', 'AbortSignal', signal);
    return signal;
}

function abortError(signal: AbortSignal): AbortError {
    return new AbortError(undefined, { cause: signal.reason });
}

function invalidOptions(options: unknown): TypeError {
    return new ERR_INVALID_ARG_TYPE('options', 'Object', options);
}

/** Whether `options` asks for a ref'd timer; throws for options that are not an object. */
function isRef(options: TimerOptions | undefined): boolean {
    if (options === undefined) return true;
    if (options === null || typeof options !== 'object') throw invalidOptions(options);
    return options.ref !== false;
}

export function setTimeout<T = void>(delay?: number, value?: T, options?: TimerOptions): Promise<T> {
    let ref: boolean;
    let signal: AbortSignal | undefined;
    try {
        ref = isRef(options);
        signal = signalOf(options);
    } catch (e) {
        return Promise.reject(e);
    }
    if (signal?.aborted) return Promise.reject(abortError(signal));
    return new Promise<T>(function (resolve, reject) {
        let onAbort = (): void => {
            timers.clearTimeout(t);
            reject(abortError(signal!));
        };
        let t = timers.setTimeout(function () {
            signal?.removeEventListener('abort', onAbort);
            resolve(value as T);
        }, delay);
        if (!ref) t.unref();
        signal?.addEventListener('abort', onAbort, { once: true });
    });
}

export function setImmediate<T = void>(value?: T, options?: TimerOptions): Promise<T> {
    let ref: boolean;
    let signal: AbortSignal | undefined;
    try {
        ref = isRef(options);
        signal = signalOf(options);
    } catch (e) {
        return Promise.reject(e);
    }
    if (signal?.aborted) return Promise.reject(abortError(signal));
    return new Promise<T>(function (resolve, reject) {
        let onAbort = (): void => {
            timers.clearImmediate(i);
            reject(abortError(signal!));
        };
        let i = timers.setImmediate(function () {
            signal?.removeEventListener('abort', onAbort);
            resolve(value as T);
        });
        if (!ref) i.unref();
        signal?.addEventListener('abort', onAbort, { once: true });
    });
}

/**
 * An async iterator that yields `value` every `delay` ms, for `for await`. The interval starts at once; ticks that
 * fire while nobody waits are queued, as in Node. Leaving the loop (`break`, `return`, an error) calls `return()`,
 * which clears the interval.
 */
export function setInterval<T = void>(delay?: number, value?: T, options?: TimerOptions): AsyncIterableIterator<T> {
    let ref = isRef(options);
    let signal = signalOf(options);
    let fired = 0;
    let done = false;
    let aborted = signal?.aborted === true;
    let waiting: { resolve: (result: IteratorResult<T>) => void; reject: (error: unknown) => void }[] = [];
    let interval = timers.setInterval(function () {
        let next = waiting.shift();
        if (next !== undefined) next.resolve({ value: value as T, done: false }); else fired++;
    }, delay);
    if (!ref) interval.unref();

    let onAbort = (): void => {
        aborted = true;
        timers.clearInterval(interval);
        let pendingNext = waiting;
        waiting = [];
        for (let next of pendingNext) next.reject(abortError(signal!));
    };
    if (aborted) timers.clearInterval(interval); else signal?.addEventListener('abort', onAbort, { once: true });

    let iterator = {
        next(): Promise<IteratorResult<T>> {
            if (aborted) return Promise.reject(abortError(signal!));
            if (done) return Promise.resolve({ value: undefined as any, done: true });
            if (fired > 0) {
                fired--;
                return Promise.resolve({ value: value as T, done: false });
            }
            return new Promise<IteratorResult<T>>(function (resolve, reject) { waiting.push({ resolve, reject }); });
        },
        return(): Promise<IteratorResult<T>> {
            done = true;
            timers.clearInterval(interval);
            signal?.removeEventListener('abort', onAbort);
            let pendingNext = waiting;
            waiting = [];
            for (let next of pendingNext) next.resolve({ value: undefined as any, done: true });
            return Promise.resolve({ value: undefined as any, done: true });
        },
    } as AsyncIterableIterator<T>;
    (iterator as any)[Symbol.asyncIterator] = function () { return iterator; };
    return iterator;
}

export const scheduler: TimersPromisesModule['scheduler'] = {
    wait(delay: number, options?: TimerOptions): Promise<void> { return setTimeout<void>(delay, undefined, options); },
    yield(): Promise<void> { return setImmediate<void>(); },
};

// The exports implement the module's public type (types/timers.d.ts).
type Exports<T extends TimersPromisesModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/timers/promises')>;
