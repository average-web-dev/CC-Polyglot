// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Shapes used by the `fs` module (Node `fs`-compatible). The native functions are generated from FSAPI.java
// (common/build/tsTypes/FSAPI.d.ts); this file adds the data types, the non-function properties and the module's
// `fooSync` / callback forms.

/** Text encodings understood by `fs` (without one, reads return a `Uint8Array`). `latin1`/`binary`/`ascii` give one char per byte. */
type FsEncoding = "utf8" | "utf-8" | "latin1" | "binary" | "ascii" | "base64" | "hex";

/** A Node-style fs error: `code` is e.g. `"ENOENT"`, `"EEXIST"`, `"ENOTDIR"`, `"EISDIR"`, `"ENOTEMPTY"`, `"EROFS"`. */
interface FsError extends Error {
    code: string;
    errno?: number;
    syscall?: string;
    path?: string;
    dest?: string;
}

interface FsReadFileOptions {
    encoding?: FsEncoding | null;
    /** Accepted for compatibility; reads always use `"r"`. */
    flag?: string;
}

interface FsWriteFileOptions {
    encoding?: FsEncoding | null;
    /** `"w"` (default for writeFile) or `"a"` (default for appendFile), optionally with `"x"` and/or `"+"`. */
    flag?: string;
    /** Ignored: CC has no permissions. */
    mode?: number;
}

interface FsReaddirOptions {
    /** Ignored: names are always strings. */
    encoding?: FsEncoding | null;
    /** Return `FsDirent` objects instead of names. */
    withFileTypes?: boolean;
    /** Include the contents of subdirectories (as paths relative to the listed directory). */
    recursive?: boolean;
}

interface FsMkdirOptions {
    recursive?: boolean;
    /** Ignored: CC has no permissions. */
    mode?: number;
}

interface FsRmOptions {
    recursive?: boolean;
    force?: boolean;
}

interface FsRmdirOptions {
    /** Deprecated in Node: behaves like `rm` with `recursive`. */
    recursive?: boolean;
}

interface FsCpOptions {
    recursive?: boolean;
    /** Overwrite existing files (default `true`). */
    force?: boolean;
    /** With `force: false`, fail with `EEXIST` instead of skipping existing files. */
    errorOnExist?: boolean;
}

interface FsStatOptions {
    /** `false` makes `statSync` return `undefined` for a missing path instead of throwing `ENOENT`. */
    throwIfNoEntry?: boolean;
}

/** Node-style `fs.Stats`. Times are epoch milliseconds (there are no `Date` fields). */
interface FsStats {
    dev: number;
    ino: number;
    mode: number;
    nlink: number;
    uid: number;
    gid: number;
    rdev: number;
    size: number;
    blksize: number;
    blocks: number;
    atimeMs: number;
    mtimeMs: number;
    ctimeMs: number;
    birthtimeMs: number;
    /** CC extension: the path lives on a read-only mount. */
    readOnly: boolean;
    isFile(): boolean;
    isDirectory(): boolean;
    isSymbolicLink(): boolean;
    isBlockDevice(): boolean;
    isCharacterDevice(): boolean;
    isFIFO(): boolean;
    isSocket(): boolean;
}

/** Node-style `fs.Dirent`, returned by `readdir` with `withFileTypes`. */
interface FsDirent {
    name: string;
    /** Absolute path of the directory containing the entry. */
    parentPath: string;
    /** Deprecated alias of `parentPath`. */
    path: string;
    isFile(): boolean;
    isDirectory(): boolean;
    isSymbolicLink(): boolean;
    isBlockDevice(): boolean;
    isCharacterDevice(): boolean;
    isFIFO(): boolean;
    isSocket(): boolean;
}

interface FsConstants {
    readonly F_OK: number;
    readonly R_OK: number;
    readonly W_OK: number;
    readonly X_OK: number;
    readonly COPYFILE_EXCL: number;
    readonly COPYFILE_FICLONE: number;
    readonly COPYFILE_FICLONE_FORCE: number;
}

// Merges with the generated `interface FSAPI` (the native `internal/fs`).
interface FSAPI {
    /** Access modes and copy flags (`fs.constants.F_OK`, `fs.constants.COPYFILE_EXCL`, …). */
    readonly constants: FsConstants;
    readonly F_OK: number;
    readonly R_OK: number;
    readonly W_OK: number;
    readonly X_OK: number;
}

interface FSAPIPromises {
    readonly constants: FsConstants;
}

/** Node's operations of `fs`: the native `internal/fs` has each once (blocking); `fs` as `fooSync` and callback `foo`. */
type FsOperation =
    | "access" | "appendFile" | "copyFile" | "cp" | "exists" | "lstat" | "mkdir" | "readdir" | "readFile" | "realpath"
    | "rename" | "rm" | "rmdir" | "stat" | "unlink" | "writeFile";

/** The blocking forms of `fs`: `readFileSync` is the native `readFile`, and so on. */
type FsSyncForms = { [K in FsOperation as `${K}Sync`]: FSAPI[K] };

/** The callback forms of `fs`, which call `callback` once the operation is done (`exists` with a boolean only). */
interface FsCallbackForms {
    /** Check that a path is accessible, calling callback(err) when done. */
    access(path: string, callback: (err: FsError | null) => void): void;
    access(path: string, mode: number | undefined, callback: (err: FsError | null) => void): void;
    /** Append data to a file, calling callback(err) when done. */
    appendFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], callback: (err: FsError | null) => void): void;
    appendFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options: FsEncoding | FsWriteFileOptions | null | undefined, callback: (err: FsError | null) => void): void;
    /** Copy a single file, calling callback(err) when done. */
    copyFile(src: string, dest: string, callback: (err: FsError | null) => void): void;
    copyFile(src: string, dest: string, mode: number | undefined, callback: (err: FsError | null) => void): void;
    /** Copy a file or directory tree, calling callback(err) when done. */
    cp(src: string, dest: string, callback: (err: FsError | null) => void): void;
    cp(src: string, dest: string, options: FsCpOptions | null | undefined, callback: (err: FsError | null) => void): void;
    /** Check whether a path exists, calling callback(exists) when done (deprecated in Node: the callback takes no error). */
    exists(path: string, callback: (exists: boolean) => void): void;
    /** Stat a path, calling callback(err, stats) when done (CC has no symlinks: the same as stat). */
    lstat(path: string, callback: (err: FsError | null, stats: FsStats) => void): void;
    lstat(path: string, options: FsStatOptions | null | undefined, callback: (err: FsError | null, stats: FsStats) => void): void;
    /** Create a directory, calling callback(err, path) when done. */
    mkdir(path: string, callback: (err: FsError | null, path?: string) => void): void;
    mkdir(path: string, options: number | FsMkdirOptions | null | undefined, callback: (err: FsError | null, path?: string) => void): void;
    /** List a directory, calling callback(err, entries) when done. */
    readdir(path: string, options: FsReaddirOptions & { withFileTypes: true }, callback: (err: FsError | null, entries: FsDirent[]) => void): void;
    readdir(path: string, callback: (err: FsError | null, entries: string[]) => void): void;
    readdir(path: string, options: FsEncoding | FsReaddirOptions | null | undefined, callback: (err: FsError | null, entries: string[]) => void): void;
    /** Read the entire contents of a file, calling callback(err, data) when done. */
    readFile(path: string, callback: (err: FsError | null, data: Uint8Array) => void): void;
    readFile(path: string, options: { encoding?: null; flag?: string } | null | undefined, callback: (err: FsError | null, data: Uint8Array) => void): void;
    readFile(path: string, options: FsEncoding | FsReadFileOptions & { encoding: FsEncoding }, callback: (err: FsError | null, data: string) => void): void;
    readFile(path: string, options: FsEncoding | FsReadFileOptions | null | undefined, callback: (err: FsError | null, data: string | Uint8Array) => void): void;
    /** Resolve a path, calling callback(err, resolved) when done. */
    realpath(path: string, callback: (err: FsError | null, resolved: string) => void): void;
    realpath(path: string, options: FsEncoding | { encoding?: FsEncoding | null } | null | undefined, callback: (err: FsError | null, resolved: string) => void): void;
    /** Rename (move) a file or directory, calling callback(err) when done. */
    rename(oldPath: string, newPath: string, callback: (err: FsError | null) => void): void;
    /** Delete a file or directory, calling callback(err) when done. */
    rm(path: string, callback: (err: FsError | null) => void): void;
    rm(path: string, options: FsRmOptions | null | undefined, callback: (err: FsError | null) => void): void;
    /** Remove an empty directory, calling callback(err) when done. */
    rmdir(path: string, callback: (err: FsError | null) => void): void;
    rmdir(path: string, options: FsRmdirOptions | null | undefined, callback: (err: FsError | null) => void): void;
    /** Stat a path, calling callback(err, stats) when done. */
    stat(path: string, callback: (err: FsError | null, stats: FsStats) => void): void;
    stat(path: string, options: FsStatOptions | null | undefined, callback: (err: FsError | null, stats: FsStats) => void): void;
    /** Delete a file, calling callback(err) when done. */
    unlink(path: string, callback: (err: FsError | null) => void): void;
    /** Write data to a file, calling callback(err) when done. */
    writeFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], callback: (err: FsError | null) => void): void;
    writeFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options: FsEncoding | FsWriteFileOptions | null | undefined, callback: (err: FsError | null) => void): void;
}

/** The `fs` module (ROM module /rom/lang/js/lib/fs around the native `internal/fs`). */
interface FsModule extends FsSyncForms, FsCallbackForms, Omit<FSAPI, FsOperation> {}
/** The `fs/promises` module. */
interface FsModulePromises extends FSAPIPromises {}

declare function require(id: "fs"): FsModule;
declare function require(id: "node:fs"): FsModule;
declare function require(id: "fs/promises"): FsModulePromises;
declare function require(id: "node:fs/promises"): FsModulePromises;
declare module "fs" { const fs: FsModule; export = fs; }
declare module "node:fs" { const fs: FsModule; export = fs; }
declare module "fs/promises" { const fsPromises: FsModulePromises; export = fsPromises; }
declare module "node:fs/promises" { const fsPromises: FsModulePromises; export = fsPromises; }
