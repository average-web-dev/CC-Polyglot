// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/storage.ts — what `storage` and `storage/promises` share (#95). The files (atomic replacement, the
// fallback after a restart, journals, lock files) are Java's `internal/storage`; this module turns values into JSON
// text and back, waits for locks and calls the caller's functions.
//
// Every operation is a generator that yields what differs between the flavours (`Step`): `runSync` waits with
// `system.sleep` and calls the caller's function as it is, `runAsync` waits with a timer and awaits it.

import native from 'internal/storage';
import proc from 'process';
import system from 'system';
import { setTimeout as delay } from 'timers/promises';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE } from '/rom/lib/internal/errors';
import { validateBoolean, validateFunction, validateInteger, validateObject } from '/rom/lib/internal/validators';

export const DIR = native.DIR;
export const DEFAULT_LOCK_TIMEOUT = native.DEFAULT_LOCK_TIMEOUT;
/** Milliseconds between two tries for a lock in promise work: a tick. */
const LOCK_RETRY = 50;

export class StorageError extends Error {
    readonly code: 'ERR_STORAGE_INVALID' | 'ERR_STORAGE_LOCKED';
    readonly path: string;

    constructor(code: StorageError['code'], message: string, file: string) {
        super(message);
        this.name = 'StorageError';
        this.code = code;
        this.path = file;
    }
}

export const valueFile = (name: unknown): string => native.valueFile(name as string);

// ── steps and their runners ────────────────────────────────────────────────────────────────────────────────────────

type Step =
    /** Wait a moment (a tick) before trying again. */
    | { kind: 'wait' }
    /** Call a caller's function; the async runner awaits its result. */
    | { kind: 'call'; fn: () => unknown };

export type Op<R> = Generator<Step, R, any>;

/** Whether an operation runs blocking (`storage`) or as a promise (`storage/promises`): locks treat them apart. */
export type Mode = 'sync' | 'async';

function isThenable(value: unknown): boolean {
    return value !== null && (typeof value === 'object' || typeof value === 'function')
        && typeof (value as { then?: unknown }).then === 'function';
}

export function runSync<R>(op: Op<R>): R {
    let input: unknown;
    let error: unknown;
    let failed = false;
    for (;;) {
        let next = failed ? op.throw(error) : op.next(input);
        if (next.done) return next.value;
        failed = false;
        try {
            if (next.value.kind === 'wait') {
                input = system.sleep(1);
            } else {
                input = next.value.fn();
                if (isThenable(input)) {
                    throw new ERR_INVALID_ARG_TYPE('fn', 'a function that returns no promise (use storage/promises)', input);
                }
            }
        } catch (thrown) {
            failed = true;
            error = thrown;
        }
    }
}

export async function runAsync<R>(op: Op<R>): Promise<R> {
    let input: unknown;
    let error: unknown;
    let failed = false;
    for (;;) {
        let next = failed ? op.throw(error) : op.next(input);
        if (next.done) return next.value;
        failed = false;
        try {
            input = await (next.value.kind === 'wait' ? delay(LOCK_RETRY) : next.value.fn());
        } catch (thrown) {
            failed = true;
            error = thrown;
        }
    }
}

// ── options ────────────────────────────────────────────────────────────────────────────────────────────────────────

export function indentOf(options: StoreOptions | undefined): number {
    if (options === undefined) return 0;
    validateObject(options, 'options');
    if (options.indent === undefined) return 0;
    validateInteger(options.indent, 'options.indent', 0, 10);
    return options.indent;
}

export function timeoutOf(options: LockOptions | undefined): number {
    if (options === undefined) return DEFAULT_LOCK_TIMEOUT;
    validateObject(options, 'options');
    if (options.timeout === undefined) return DEFAULT_LOCK_TIMEOUT;
    validateInteger(options.timeout, 'options.timeout', 0);
    return options.timeout;
}

export interface JournalSpec {
    readonly file: string;
    readonly limit: number | null;
    readonly json: boolean;
}

export function journalSpec(name: unknown, options: JournalOptions | undefined): JournalSpec {
    let file = native.journalFile(name as string);
    if (options === undefined) return { file, limit: null, json: false };
    validateObject(options, 'options');
    let { limit, json = false } = options;
    if (limit !== undefined) validateInteger(limit, 'options.limit', 0);
    validateBoolean(json, 'options.json');
    return { file, limit: limit ?? null, json };
}

// ── values ─────────────────────────────────────────────────────────────────────────────────────────────────────────

function serialize(value: unknown, indent: number): string {
    let text: string | undefined;
    try {
        text = JSON.stringify(value, null, indent);
    } catch (error) {
        throw new ERR_INVALID_ARG_VALUE('value', value, `cannot be stored as JSON: ${(error as Error)?.message ?? error}`);
    }
    if (text === undefined) throw new ERR_INVALID_ARG_TYPE('value', 'a JSON value', value);
    return text;
}

/** A native failure as a StorageError, when it is one. */
function storageError(error: unknown): unknown {
    let { code, message, path } = (error ?? {}) as { code?: unknown; message?: string; path?: string };
    return code === 'ERR_STORAGE_INVALID' ? new StorageError(code, message ?? '', path ?? '') : error;
}

/** The stored value, or undefined; a damaged file with nothing to fall back to is a StorageError. */
export function* getValue(file: string): Op<unknown> {
    let text: string | undefined;
    try {
        text = native.get(file);
    } catch (error) {
        throw storageError(error);
    }
    return text === undefined ? undefined : JSON.parse(text);
}

export function* setValue(file: string, value: unknown, indent: number): Op<void> {
    native.set(file, serialize(value, indent));
}

export function* deleteValue(file: string): Op<void> {
    native.delete(file);
}

/** Read, change and write the value under the lock; `fn` returning undefined deletes it. */
export function* updateValue(
    file: string, fn: (value: unknown) => unknown, indent: number, timeout: number, mode: Mode,
): Op<unknown> {
    validateFunction(fn, 'fn');
    return yield* withLock(file, timeout, mode, function* () {
        let old = yield* getValue(file);
        let value: unknown = yield { kind: 'call', fn: () => fn(old) };
        if (value === undefined) {
            native.delete(file);
        } else {
            native.set(file, serialize(value, indent));
        }
        return value;
    });
}

// ── locks ──────────────────────────────────────────────────────────────────────────────────────────────────────────

function lockedError(file: string, holder: number | undefined): StorageError {
    let by = holder === undefined ? '' : holder === proc.pid ? ' by this process' : ` by process ${holder}`;
    return new StorageError('ERR_STORAGE_LOCKED', `${file} is locked${by}`, file);
}

/**
 * Run `body` holding the lock of `file`. A blocking caller that holds it already enters again; a promise caller waits
 * until the process's other promise work released it. A blocking caller finding it held by the process's own promise
 * work fails at once: waiting would block the holder.
 */
export function* withLock<R>(file: string, timeout: number, mode: Mode, body: () => Op<R>): Op<R> {
    let deadline = Date.now() + timeout;
    for (;;) {
        let attempt = native.lock(file, mode === 'async');
        if (attempt.state === 'entered') return yield* body();
        if (attempt.state === 'acquired') break;
        if (attempt.state === 'blocked' || Date.now() >= deadline) throw lockedError(file, attempt.holder);
        yield { kind: 'wait' };
    }
    try {
        return yield* body();
    } finally {
        native.unlock(file);
    }
}

/** The caller's function under the lock of `name` (`storage.lock`). */
export function* lockAround(name: unknown, fn: () => unknown, timeout: number, mode: Mode): Op<unknown> {
    let file = valueFile(name);
    validateFunction(fn, 'fn');
    return yield* withLock(file, timeout, mode, function* () {
        return yield { kind: 'call', fn };
    });
}

// ── journals ───────────────────────────────────────────────────────────────────────────────────────────────────────

function lines(spec: JournalSpec, entries: readonly unknown[]): string[] {
    return spec.json ? entries.map((entry) => serialize(entry, 0)) : entries as string[];
}

/** The newest `limit` entries, oldest first. */
export function* readJournal(spec: JournalSpec): Op<unknown[]> {
    let entries = native.readJournal(spec.file, spec.limit, spec.json);
    return spec.json ? entries.map((line) => JSON.parse(line)) : entries;
}

/** Append entries under the lock; once the journal is 25 % over its limit, it is cut back to the newest `limit`. */
export function* appendJournal(spec: JournalSpec, entries: unknown[], mode: Mode): Op<void> {
    let text = lines(spec, entries);
    if (text.length === 0) return;
    yield* withLock(spec.file, DEFAULT_LOCK_TIMEOUT, mode, function* () {
        native.appendJournal(spec.file, text, spec.limit, spec.json);
    });
}

/** Replace the journal's entries (atomically, under the lock). */
export function* rewriteJournal(spec: JournalSpec, entries: unknown, mode: Mode): Op<void> {
    if (!Array.isArray(entries)) throw new ERR_INVALID_ARG_TYPE('entries', 'an array', entries);
    let text = lines(spec, entries);
    yield* withLock(spec.file, DEFAULT_LOCK_TIMEOUT, mode, function* () {
        native.rewriteJournal(spec.file, text, spec.limit);
    });
}

export function* clearJournal(spec: JournalSpec, mode: Mode): Op<void> {
    yield* withLock(spec.file, DEFAULT_LOCK_TIMEOUT, mode, function* () {
        native.delete(spec.file);
    });
}
