// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// `storage` — program state that survives restarts (ROM module /rom/lib/storage, #95): JSON values replaced
// atomically, append-only journals with a size limit, and the lock both take. `storage/promises` has the same shapes
// with promises.

/** A failure of `storage`: a damaged value with nothing to fall back to, or a lock not released in time. */
interface StorageError extends Error {
    readonly code: "ERR_STORAGE_INVALID" | "ERR_STORAGE_LOCKED";
    /** The file concerned. */
    readonly path: string;
}

interface StoreOptions {
    /** Indent the JSON by this many spaces (a file people may read or edit by hand); 0 (default) writes it on one line. */
    indent?: number;
}

interface LockOptions {
    /** How long to wait for the lock, in milliseconds (default 10 000; 0: try once), before failing with `ERR_STORAGE_LOCKED`. */
    timeout?: number;
}

interface JournalOptions {
    /**
     * Keep only the newest `limit` entries: `read()` returns at most that many, and once the file holds 25 % more an
     * append cuts it back (atomically). Default: no limit.
     */
    limit?: number;
    /** Entries are JSON values, one per line, instead of lines of text. */
    json?: boolean;
}

/** One value kept in a file (storage.open). */
interface StoredValue<T> {
    /** The file. */
    readonly path: string;
    /**
     * The value, or undefined when there is none. Falls back to a complete replacement that a restart left before it
     * was renamed; a damaged file with nothing to fall back to throws `ERR_STORAGE_INVALID`.
     */
    get(): T | undefined;
    /**
     * Replace the value: the new JSON is written to a temporary file next to it and renamed over the file, so a restart
     * at any moment leaves the old or the new value. Takes no lock: of two processes writing, the last one wins.
     */
    set(value: T): void;
    /**
     * Read, change and write the value under the lock (`storage.lock`), so that two processes updating it at once lose
     * neither change. `fn` gets the current value (undefined: none) and returns the new one; undefined deletes it.
     * Returns the new value.
     */
    update(fn: (value: T | undefined) => T | undefined, options?: LockOptions): T | undefined;
    /** Delete the value (and a replacement left by a restart). */
    delete(): void;
}

interface StoredValuePromises<T> {
    readonly path: string;
    get(): Promise<T | undefined>;
    set(value: T): Promise<void>;
    /** Like StoredValue.update; `fn` may return a promise. */
    update(fn: (value: T | undefined) => T | undefined | Promise<T | undefined>, options?: LockOptions): Promise<T | undefined>;
    delete(): Promise<void>;
}

/** An append-only log kept in a file, one entry per line, oldest first (storage.journal). */
interface StoredJournal<E> {
    /** The file. */
    readonly path: string;
    /** The most entries it keeps, or null. */
    readonly limit: number | null;
    /** Append entries (a text entry must be one line), under the lock; cuts the file back once it is 25 % over the limit. */
    append(...entries: E[]): void;
    /** The newest `limit` entries, oldest first. */
    read(): E[];
    /** Replace every entry (atomically, under the lock). */
    rewrite(entries: readonly E[]): void;
    /** Delete every entry. */
    clear(): void;
}

interface StoredJournalPromises<E> {
    readonly path: string;
    readonly limit: number | null;
    append(...entries: E[]): Promise<void>;
    read(): Promise<E[]>;
    rewrite(entries: readonly E[]): Promise<void>;
    clear(): Promise<void>;
}

interface StorageModule {
    /** Where relative names go (`/var/lib`). */
    readonly DIR: string;
    readonly StorageError: new (code: StorageError["code"], message: string, path: string) => StorageError;
    /**
     * The value `name`: a relative name is a file under /var/lib (`stripmine/state` → `/var/lib/stripmine/state.json`),
     * an absolute path is used as it is. Nothing is read until `get()`.
     */
    open<T = unknown>(name: string, options?: StoreOptions): StoredValue<T>;
    /** The journal `name`: a relative name is `/var/lib/<name>.log`, an absolute path is used as it is. */
    journal(name: string, options?: JournalOptions & { json?: false }): StoredJournal<string>;
    journal<E = unknown>(name: string, options: JournalOptions & { json: true }): StoredJournal<E>;
    /**
     * Run `fn` holding the lock of `name` (named like `open`; pass a journal's `path` for a journal), and return its
     * result. The lock is a file `.<base>.lock` next to the value naming the holding process; one whose process has
     * ended counts as free. A process that holds the lock may take it again (`update()` inside `fn`).
     */
    lock<R>(name: string, fn: () => R, options?: LockOptions): R;
}

interface StoragePromisesModule {
    readonly DIR: string;
    readonly StorageError: StorageModule["StorageError"];
    open<T = unknown>(name: string, options?: StoreOptions): StoredValuePromises<T>;
    journal(name: string, options?: JournalOptions & { json?: false }): StoredJournalPromises<string>;
    journal<E = unknown>(name: string, options: JournalOptions & { json: true }): StoredJournalPromises<E>;
    /**
     * Like StorageModule.lock; `fn` may return a promise and the lock is held until it settles. Promise work of the
     * same process waits for the lock too, so `fn` must not `update()` the same value (it would wait for itself).
     */
    lock<R>(name: string, fn: () => R | Promise<R>, options?: LockOptions): Promise<R>;
}

/** What one try for a lock found (`internal/storage`). */
interface NativeLockAttempt {
    /**
     * `acquired` (unlock it when done), `entered` (held by the caller's own blocking work: go on, do not unlock),
     * `busy` (wait and try again) or `blocked` (held by the caller's own promise work: a blocking caller fails at once).
     */
    state: "acquired" | "entered" | "busy" | "blocked";
    /** The process holding it, when known. */
    holder?: number;
}

/**
 * `internal/storage` (Java's `StorageAPI`): the files of `storage`, shared by every language's wrapper. Values and
 * entries are JSON text (the value model has no null and no empty list); `lock` tries once, the wrappers wait.
 */
interface NativeStorageAPI {
    readonly DIR: string;
    readonly DEFAULT_LOCK_TIMEOUT: number;
    /** The file of a value: an absolute path normalised, a relative name `/var/lib/<name>.json`. */
    valueFile(name: string): string;
    /** The file of a journal: as `valueFile`, with `.log`. */
    journalFile(name: string): string;
    /** The value's JSON text (the file's, else a complete replacement), or undefined; `ERR_STORAGE_INVALID`. */
    get(file: string): string | undefined;
    /** Replace the value atomically with this JSON text. */
    set(file: string, text: string): void;
    /** Remove the file and a left-over replacement. */
    delete(file: string): void;
    /** Try once to take the lock of `file` for the calling process. */
    lock(file: string, async: boolean): NativeLockAttempt;
    unlock(file: string): void;
    /** The newest `limit` entries, oldest first (with `json`, lines that are not JSON left out). */
    readJournal(file: string, limit: number | null, json: boolean): string[];
    /** Append entries (one line each), cutting back once 25 % over `limit`; the caller holds the lock. */
    appendJournal(file: string, entries: readonly string[], limit: number | null, json: boolean): void;
    /** Replace the entries atomically, keeping the newest `limit`; the caller holds the lock. */
    rewriteJournal(file: string, entries: readonly string[], limit: number | null): void;
}

/** Meant for ROM library code (`/rom/lib`). */
declare module "internal/storage" { const storage: NativeStorageAPI; export = storage; }

declare function require(id: "storage"): StorageModule;
declare function require(id: "storage/promises"): StoragePromisesModule;
declare module "storage" { const storage: StorageModule; export = storage; }
declare module "storage/promises" { const storage: StoragePromisesModule; export = storage; }
