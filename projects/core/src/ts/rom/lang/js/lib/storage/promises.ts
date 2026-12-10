// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/storage/promises.ts — `storage/promises`: `storage` with promises (on `fs/promises`).

import * as core from '/rom/lang/js/lib/internal/storage';

export const DIR = core.DIR;
export const StorageError = core.StorageError;

/** Run an operation, turning an invalid argument into a rejection as well. */
function run<R>(make: () => core.Op<R>): Promise<R> {
    try {
        return core.runAsync(make());
    } catch (error) {
        return Promise.reject(error);
    }
}

export function open<T = unknown>(name: string, options?: StoreOptions): StoredValuePromises<T> {
    let file = core.fileOf(name, core.VALUE_EXTENSION);
    let indent = core.indentOf(options);
    return {
        path: file,
        get: () => run(() => core.getValue(file)) as Promise<T | undefined>,
        set: (value) => run(() => core.setValue(file, value, indent)),
        update: (fn, lockOptions) => run(() => core.updateValue(
            file, fn as (value: unknown) => unknown, indent, core.timeoutOf(lockOptions), 'async',
        )) as Promise<T | undefined>,
        delete: () => run(() => core.deleteValue(file)),
    };
}

export function journal(name: string, options?: JournalOptions): StoredJournalPromises<any> {
    let spec = core.journalSpec(name, options);
    let state: core.JournalState = { count: undefined };
    return {
        path: spec.file,
        limit: spec.limit,
        append: (...entries) => run(() => core.appendJournal(spec, state, entries, 'async')),
        read: () => run(() => core.readJournal(spec)),
        rewrite: (entries) => run(() => core.rewriteJournal(spec, state, entries, 'async')),
        clear: () => run(() => core.clearJournal(spec, state, 'async')),
    };
}

export function lock<R>(name: string, fn: () => R | Promise<R>, options?: LockOptions): Promise<R> {
    return run(() => core.lockAround(name, fn, core.timeoutOf(options), 'async')) as Promise<R>;
}

// The exports implement the module's public type (types/storage.d.ts).
type Exports<T extends StoragePromisesModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/storage/promises')>;
