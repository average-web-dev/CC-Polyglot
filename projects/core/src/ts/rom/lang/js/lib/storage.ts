// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/storage.ts — `storage`: program state that survives restarts (#95). A value is a JSON file replaced
// atomically (`open`), a journal an append-only file of lines with a size limit (`journal`); both take a lock file
// against other processes (`lock`). `storage/promises` has the same shapes with promises; the logic is shared in
// internal/storage.

import * as core from '/rom/lang/js/lib/internal/storage';

export const DIR = core.DIR;
export const StorageError = core.StorageError;

export function open<T = unknown>(name: string, options?: StoreOptions): StoredValue<T> {
    let file = core.fileOf(name, core.VALUE_EXTENSION);
    let indent = core.indentOf(options);
    return {
        path: file,
        get: () => core.runSync(core.getValue(file)) as T | undefined,
        set: (value) => core.runSync(core.setValue(file, value, indent)),
        update: (fn, lockOptions) => core.runSync(core.updateValue(
            file, fn as (value: unknown) => unknown, indent, core.timeoutOf(lockOptions), 'sync',
        )) as T | undefined,
        delete: () => core.runSync(core.deleteValue(file)),
    };
}

export function journal(name: string, options?: JournalOptions): StoredJournal<any> {
    let spec = core.journalSpec(name, options);
    let state: core.JournalState = { count: undefined };
    return {
        path: spec.file,
        limit: spec.limit,
        append: (...entries) => core.runSync(core.appendJournal(spec, state, entries, 'sync')),
        read: () => core.runSync(core.readJournal(spec)),
        rewrite: (entries) => core.runSync(core.rewriteJournal(spec, state, entries, 'sync')),
        clear: () => core.runSync(core.clearJournal(spec, state, 'sync')),
    };
}

export function lock<R>(name: string, fn: () => R, options?: LockOptions): R {
    return core.runSync(core.lockAround(name, fn, core.timeoutOf(options), 'sync')) as R;
}

// The exports implement the module's public type (types/storage.d.ts).
type Exports<T extends StorageModule> = T;
type _Exports = Exports<typeof import('/rom/lang/js/lib/storage')>;
