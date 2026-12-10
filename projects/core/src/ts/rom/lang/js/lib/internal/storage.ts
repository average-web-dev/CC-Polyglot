// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/storage.ts — what `storage` and `storage/promises` share (#95): values and journals kept in files
// so that a restart at any moment leaves a whole state, and the lock files both take.
//
// Every operation is a generator that yields the file-system steps it needs (`Step`): `runSync` performs them with the
// blocking `fs`, `runAsync` with `fs/promises`, so both flavours run the same code.
//
// On disk, next to a file `<dir>/<base>`:
//   <dir>/.<base>.tmp    a replacement being written; renamed over the file once complete
//   <dir>/.<base>.lock   {"pid":…,"startTime":…} of the process holding the lock

import fs from 'fs';
import fsp from 'fs/promises';
import path from 'path';
import proc from 'process';
import system from 'system';
import { setTimeout as delay } from 'timers/promises';
import { Dir } from '/rom/lang/js/lib/internal/constants';
import { ERR_INVALID_ARG_TYPE, ERR_INVALID_ARG_VALUE } from '/rom/lang/js/lib/internal/errors';
import { validateBoolean, validateFunction, validateInteger, validateObject, validateString } from '/rom/lang/js/lib/internal/validators';

export const DIR = Dir.VAR_LIB;
export const VALUE_EXTENSION = '.json';
export const JOURNAL_EXTENSION = '.log';

/** How long a lock is waited for by default, in milliseconds. */
export const DEFAULT_LOCK_TIMEOUT = 10_000;
/** How long a lock file without a readable owner (being written, or damaged) counts as held, in milliseconds. */
const UNOWNED_LOCK_AGE = 2_000;
/** How far past its limit a journal grows before it is cut back (25 %). */
const JOURNAL_SLACK = 1.25;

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

// ── paths ──────────────────────────────────────────────────────────────────────────────────────────────────────────

/** The file a name stands for: an absolute path as it is, a relative name under /var/lib with `extension`. */
export function fileOf(name: unknown, extension: string): string {
    validateString(name, 'name');
    if (name.startsWith('/')) {
        let file = path.normalize(name);
        if (file === '/' || name.endsWith('/')) throw new ERR_INVALID_ARG_VALUE('name', name, 'must name a file');
        return file;
    }
    if (name === '' || name.split('/').some((part) => part === '' || part === '.' || part === '..')) {
        throw new ERR_INVALID_ARG_VALUE('name', name, 'must be an absolute path or a relative name without empty, "." or ".." parts');
    }
    return `${DIR}/${name}${extension}`;
}

function sibling(file: string, suffix: string): string {
    return path.join(path.dirname(file), `.${path.basename(file)}${suffix}`);
}

export function tempOf(file: string): string {
    return sibling(file, '.tmp');
}

export function lockOf(file: string): string {
    return sibling(file, '.lock');
}

// ── steps and their runners ────────────────────────────────────────────────────────────────────────────────────────

type Step =
    /** The file's text, or undefined if it does not exist. */
    | { kind: 'read'; file: string }
    /** Write a file; with `exclusive`, false instead of replacing an existing one. */
    | { kind: 'write'; file: string; text: string; exclusive?: boolean }
    | { kind: 'append'; file: string; text: string }
    | { kind: 'rename'; from: string; to: string }
    | { kind: 'remove'; file: string }
    | { kind: 'mkdir'; dir: string }
    /** Milliseconds since the file was last written, or undefined if it does not exist. */
    | { kind: 'age'; file: string }
    /** Wait a moment (a tick) before trying again. */
    | { kind: 'wait' }
    /** Call a caller's function; the async runner awaits its result. */
    | { kind: 'call'; fn: () => unknown };

export type Op<R> = Generator<Step, R, any>;

/** Whether an operation runs blocking (`storage`) or as a promise (`storage/promises`): locks treat them apart. */
export type Mode = 'sync' | 'async';

function isNoEntry(error: unknown): boolean {
    return (error as { code?: unknown } | null)?.code === 'ENOENT';
}

function isThenable(value: unknown): boolean {
    return value !== null && (typeof value === 'object' || typeof value === 'function')
        && typeof (value as { then?: unknown }).then === 'function';
}

function performSync(step: Step): unknown {
    switch (step.kind) {
        case 'read':
            try {
                return fs.readFileSync(step.file, 'utf8');
            } catch (error) {
                if (isNoEntry(error)) return undefined;
                throw error;
            }
        case 'write':
            try {
                fs.writeFileSync(step.file, step.text, { flag: step.exclusive ? 'wx' : 'w' });
                return true;
            } catch (error) {
                if (step.exclusive && (error as { code?: unknown } | null)?.code === 'EEXIST') return false;
                throw error;
            }
        case 'append':
            return fs.appendFileSync(step.file, step.text);
        case 'rename':
            return fs.renameSync(step.from, step.to);
        case 'remove':
            return fs.rmSync(step.file, { force: true });
        case 'mkdir':
            return fs.mkdirSync(step.dir, { recursive: true });
        case 'age':
            try {
                return Date.now() - fs.statSync(step.file).mtimeMs;
            } catch (error) {
                if (isNoEntry(error)) return undefined;
                throw error;
            }
        case 'wait':
            return system.sleep(1);
        case 'call': {
            let result = step.fn();
            if (isThenable(result)) {
                throw new ERR_INVALID_ARG_TYPE('fn', 'a function that returns no promise (use storage/promises)', result);
            }
            return result;
        }
    }
}

async function performAsync(step: Step): Promise<unknown> {
    switch (step.kind) {
        case 'read':
            try {
                return await fsp.readFile(step.file, 'utf8');
            } catch (error) {
                if (isNoEntry(error)) return undefined;
                throw error;
            }
        case 'write':
            try {
                await fsp.writeFile(step.file, step.text, { flag: step.exclusive ? 'wx' : 'w' });
                return true;
            } catch (error) {
                if (step.exclusive && (error as { code?: unknown } | null)?.code === 'EEXIST') return false;
                throw error;
            }
        case 'append':
            return fsp.appendFile(step.file, step.text);
        case 'rename':
            return fsp.rename(step.from, step.to);
        case 'remove':
            return fsp.rm(step.file, { force: true });
        case 'mkdir':
            return fsp.mkdir(step.dir, { recursive: true });
        case 'age':
            try {
                return Date.now() - (await fsp.stat(step.file)).mtimeMs;
            } catch (error) {
                if (isNoEntry(error)) return undefined;
                throw error;
            }
        case 'wait':
            return delay(50);
        case 'call':
            return step.fn();
    }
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
            input = performSync(next.value);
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
            input = await performAsync(next.value);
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
    let file = fileOf(name, JOURNAL_EXTENSION);
    if (options === undefined) return { file, limit: null, json: false };
    validateObject(options, 'options');
    let { limit, json = false } = options;
    if (limit !== undefined) validateInteger(limit, 'options.limit', 0);
    validateBoolean(json, 'options.json');
    return { file, limit: limit ?? null, json };
}

// ── values ─────────────────────────────────────────────────────────────────────────────────────────────────────────

const INVALID = Symbol('invalid');

function parse(text: string): unknown {
    try {
        return JSON.parse(text);
    } catch {
        return INVALID;
    }
}

function serialize(value: unknown, indent: number): string {
    let text: string | undefined;
    try {
        text = JSON.stringify(value, null, indent);
    } catch (error) {
        throw new ERR_INVALID_ARG_VALUE('value', value, `cannot be stored as JSON: ${(error as Error)?.message ?? error}`);
    }
    if (text === undefined) throw new ERR_INVALID_ARG_TYPE('value', 'a JSON value', value);
    return text + '\n';
}

/**
 * The stored value: the file's, else a complete replacement left by a restart before its rename, else undefined (no
 * value). A damaged file with nothing to fall back to is an error, so that it is not silently replaced.
 */
export function* getValue(file: string): Op<unknown> {
    let text: string | undefined = yield { kind: 'read', file };
    if (text !== undefined) {
        let value = parse(text);
        if (value !== INVALID) return value;
    }
    let temp: string | undefined = yield { kind: 'read', file: tempOf(file) };
    if (temp !== undefined) {
        let value = parse(temp);
        if (value !== INVALID) return value;
    }
    if (text === undefined) return undefined;
    throw new StorageError('ERR_STORAGE_INVALID', `${file}: not valid JSON`, file);
}

/** Replace the value: write the replacement completely, then rename it over the file. */
export function* setValue(file: string, value: unknown, indent: number): Op<void> {
    yield* replace(file, serialize(value, indent));
}

export function* deleteValue(file: string): Op<void> {
    yield { kind: 'remove', file };
    yield { kind: 'remove', file: tempOf(file) };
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
            yield* deleteValue(file);
        } else {
            yield* setValue(file, value, indent);
        }
        return value;
    });
}

function* replace(file: string, text: string): Op<void> {
    let temp = tempOf(file);
    yield { kind: 'mkdir', dir: path.dirname(file) };
    yield { kind: 'write', file: temp, text };
    yield { kind: 'rename', from: temp, to: file };
}

// ── locks ──────────────────────────────────────────────────────────────────────────────────────────────────────────

/** The locks this process holds (by lock file) and whether blocking or promise work took them. */
const held = new Map<string, Mode>();

interface LockOwner {
    pid: number;
    startTime: number | null;
}

function owner(): LockOwner {
    return { pid: proc.pid, startTime: system.process(proc.pid)?.startTime ?? null };
}

function* isAbandoned(lock: string, text: string): Op<boolean> {
    let found = parse(text) as Partial<LockOwner> | typeof INVALID | null;
    if (found === INVALID || found === null || typeof found !== 'object' || typeof found.pid !== 'number') {
        // Being written by its owner right now, or damaged: abandoned once it stays like that.
        let age: number | undefined = yield { kind: 'age', file: lock };
        return age === undefined || age > UNOWNED_LOCK_AGE;
    }
    // Ours without our holding it is left over from a failure; a pid reused after a reboot has another start time.
    if (found.pid === proc.pid) return true;
    let info = system.process(found.pid);
    return info === undefined || (found.startTime ?? null) !== info.startTime;
}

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
    let lock = lockOf(file);
    if (mode === 'sync' && held.get(lock) === 'sync') return yield* body();

    let deadline = Date.now() + timeout;
    let holder: number | undefined;
    yield { kind: 'mkdir', dir: path.dirname(lock) };
    for (;;) {
        if (held.has(lock)) {
            if (mode === 'sync') throw lockedError(file, proc.pid);
            holder = proc.pid;
        } else {
            let created: boolean = yield { kind: 'write', file: lock, text: JSON.stringify(owner()), exclusive: true };
            if (created) break;
            let text: string | undefined = yield { kind: 'read', file: lock };
            if (text === undefined) continue;
            if (yield* isAbandoned(lock, text)) {
                yield { kind: 'remove', file: lock };
                continue;
            }
            holder = (parse(text) as Partial<LockOwner>).pid;
        }
        if (Date.now() >= deadline) throw lockedError(file, holder);
        yield { kind: 'wait' };
    }

    held.set(lock, mode);
    try {
        return yield* body();
    } finally {
        held.delete(lock);
        yield { kind: 'remove', file: lock };
    }
}

/** The caller's function under the lock of `name` (`storage.lock`). */
export function* lockAround(name: unknown, fn: () => unknown, timeout: number, mode: Mode): Op<unknown> {
    let file = fileOf(name, VALUE_EXTENSION);
    validateFunction(fn, 'fn');
    return yield* withLock(file, timeout, mode, function* () {
        return yield { kind: 'call', fn };
    });
}

// ── journals ───────────────────────────────────────────────────────────────────────────────────────────────────────

/** What a journal handle knows between calls: how many entries the file holds, as far as it has counted. */
export interface JournalState {
    count: number | undefined;
}

function encode(spec: JournalSpec, entry: unknown): string {
    if (spec.json) return serialize(entry, 0);
    validateString(entry, 'entry');
    if (/[\r\n]/.test(entry)) throw new ERR_INVALID_ARG_VALUE('entry', entry, 'must be one line');
    return entry + '\n';
}

function decode(spec: JournalSpec, text: string): unknown[] {
    let lines = text.split('\n');
    if (!spec.json) return lines.filter((line) => line !== '');
    let entries: unknown[] = [];
    for (let line of lines) {
        // A line cut short by a restart during an append is not valid JSON: it is left out.
        let value = line === '' ? INVALID : parse(line);
        if (value !== INVALID) entries.push(value);
    }
    return entries;
}

function newest<T>(entries: T[], limit: number | null): T[] {
    if (limit === null || entries.length <= limit) return entries;
    return limit === 0 ? [] : entries.slice(entries.length - limit);
}

function* readEntries(spec: JournalSpec): Op<unknown[]> {
    let text: string | undefined = yield { kind: 'read', file: spec.file };
    // Without the file, a cut that a restart interrupted before its rename.
    text ??= yield { kind: 'read', file: tempOf(spec.file) };
    return text === undefined ? [] : decode(spec, text);
}

/** The newest `limit` entries, oldest first. */
export function* readJournal(spec: JournalSpec): Op<unknown[]> {
    return newest(yield* readEntries(spec), spec.limit);
}

function* recover(spec: JournalSpec): Op<void> {
    let temp = tempOf(spec.file);
    let text: string | undefined = yield { kind: 'read', file: spec.file };
    if (text !== undefined) return;
    let left: string | undefined = yield { kind: 'read', file: temp };
    if (left !== undefined) yield { kind: 'rename', from: temp, to: spec.file };
}

function* writeEntries(spec: JournalSpec, state: JournalState, entries: unknown[]): Op<void> {
    let kept = newest(entries, spec.limit);
    yield* replace(spec.file, kept.map((entry) => encode(spec, entry)).join(''));
    state.count = kept.length;
}

/** Append entries under the lock; once the journal is 25 % over its limit, cut it back to the newest `limit`. */
export function* appendJournal(spec: JournalSpec, state: JournalState, entries: unknown[], mode: Mode): Op<void> {
    let text = entries.map((entry) => encode(spec, entry)).join('');
    if (text === '') return;
    yield* withLock(spec.file, DEFAULT_LOCK_TIMEOUT, mode, function* () {
        yield* recover(spec);
        yield { kind: 'append', file: spec.file, text };
        if (spec.limit === null) return;
        if (state.count === undefined) {
            state.count = (yield* readEntries(spec)).length;
        } else {
            state.count += entries.length;
        }
        if (state.count > spec.limit * JOURNAL_SLACK) yield* writeEntries(spec, state, yield* readEntries(spec));
    });
}

/** Replace the journal's entries (atomically, under the lock). */
export function* rewriteJournal(spec: JournalSpec, state: JournalState, entries: unknown, mode: Mode): Op<void> {
    if (!Array.isArray(entries)) throw new ERR_INVALID_ARG_TYPE('entries', 'an array', entries);
    let list = entries.slice();
    yield* withLock(spec.file, DEFAULT_LOCK_TIMEOUT, mode, function* () {
        yield* writeEntries(spec, state, list);
    });
}

export function* clearJournal(spec: JournalSpec, state: JournalState, mode: Mode): Op<void> {
    yield* withLock(spec.file, DEFAULT_LOCK_TIMEOUT, mode, function* () {
        yield* deleteValue(spec.file);
        state.count = 0;
    });
}
