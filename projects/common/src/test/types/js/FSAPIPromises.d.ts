/** The `internal/fs/promises` module: `internal/fs` with every function returning a promise instead of blocking. */
interface FSAPIPromises {
    /** Read the entire contents of a file. */
    readFile(path: string, options?: { encoding?: null; flag?: string } | null): Promise<Uint8Array>;
    readFile(path: string, options: FsEncoding | FsReadFileOptions & { encoding: FsEncoding }): Promise<string>;
    readFile(path: string, options?: FsEncoding | FsReadFileOptions | null): Promise<string | Uint8Array>;
    /** Write data to a file, replacing it if it already exists. */
    writeFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): Promise<void>;
    /** Append data to a file, creating it if it does not exist. */
    appendFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): Promise<void>;
    /** List the entries of a directory. */
    readdir(path: string, options: FsReaddirOptions & { withFileTypes: true }): Promise<FsDirent[]>;
    readdir(path: string, options?: FsEncoding | FsReaddirOptions | null): Promise<string[]>;
    /** Create a directory. */
    mkdir(path: string, options?: number | FsMkdirOptions | null): Promise<string | undefined>;
    /** Remove an empty directory. */
    rmdir(path: string, options?: FsRmdirOptions | null): Promise<void>;
    /** Delete a file or directory. */
    rm(path: string, options?: FsRmOptions | null): Promise<void>;
    /** Delete a file. */
    unlink(path: string): Promise<void>;
    /** Rename (move) a file or directory. */
    rename(oldPath: string, newPath: string): Promise<void>;
    /** Copy a single file. */
    copyFile(src: string, dest: string, mode?: number): Promise<void>;
    /** Copy a file or directory tree. */
    cp(src: string, dest: string, options?: FsCpOptions | null): Promise<void>;
    /** Returns true if the path exists. */
    exists(path: string): Promise<boolean>;
    /** Check that a path is accessible. */
    access(path: string, mode?: number): Promise<void>;
    /** Returns a Node-style Stats object for a path. */
    stat(path: string, options: FsStatOptions & { throwIfNoEntry: false }): Promise<FsStats | undefined>;
    stat(path: string, options?: FsStatOptions | null): Promise<FsStats>;
    /** Returns a Node-style Stats object for a path. */
    lstat(path: string, options: FsStatOptions & { throwIfNoEntry: false }): Promise<FsStats | undefined>;
    lstat(path: string, options?: FsStatOptions | null): Promise<FsStats>;
    /** Resolve a path to its canonical absolute form (removing ., .. and duplicate separators). */
    realpath(path: string, options?: FsEncoding | { encoding?: FsEncoding | null } | null): Promise<string>;
    /** CC extension: the name of the mount a path lives on, or null if the path does not exist. */
    getDrive(path: string): Promise<string | null>;
    /** CC extension: the free space on the mount a path lives on, in bytes, or "unlimited". */
    getFreeSpace(path: string): Promise<number | "unlimited">;
    /** CC extension: the total capacity of the mount a path lives on, in bytes, or null for read-only mounts (such as the ROM). */
    getCapacity(path: string): Promise<number | null>;
    /** CC extension: whether the path lives on a read-only mount. */
    isReadOnly(path: string): Promise<boolean>;
}
declare function require(id: "internal/fs/promises"): FSAPIPromises;
declare module "internal/fs/promises" { const fsPromises: FSAPIPromises; export = fsPromises; }
