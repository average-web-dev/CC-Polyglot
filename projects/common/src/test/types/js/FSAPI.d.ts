interface FSAPI {
    /** Read the entire contents of a file. */
    readFile(path: string, options?: { encoding?: null; flag?: string } | null): Uint8Array;
    readFile(path: string, options: FsEncoding | FsReadFileOptions & { encoding: FsEncoding }): string;
    readFile(path: string, options?: FsEncoding | FsReadFileOptions | null): string | Uint8Array;
    /** Write data to a file, replacing it if it already exists. */
    writeFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): void;
    /** Append data to a file, creating it if it does not exist. */
    appendFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): void;
    /** List the entries of a directory. */
    readdir(path: string, options: FsReaddirOptions & { withFileTypes: true }): FsDirent[];
    readdir(path: string, options?: FsEncoding | FsReaddirOptions | null): string[];
    /** Create a directory. */
    mkdir(path: string, options?: number | FsMkdirOptions | null): string | undefined;
    /** Remove an empty directory. */
    rmdir(path: string, options?: FsRmdirOptions | null): void;
    /** Delete a file or directory. */
    rm(path: string, options?: FsRmOptions | null): void;
    /** Delete a file. */
    unlink(path: string): void;
    /** Rename (move) a file or directory. */
    rename(oldPath: string, newPath: string): void;
    /** Copy a single file. */
    copyFile(src: string, dest: string, mode?: number): void;
    /** Copy a file or directory tree. */
    cp(src: string, dest: string, options?: FsCpOptions | null): void;
    /** Returns true if the path exists. */
    exists(path: string): boolean;
    /** Check that a path is accessible. */
    access(path: string, mode?: number): void;
    /** Returns a Node-style Stats object for a path. */
    stat(path: string, options: FsStatOptions & { throwIfNoEntry: false }): FsStats | undefined;
    stat(path: string, options?: FsStatOptions | null): FsStats;
    /** Returns a Node-style Stats object for a path. */
    lstat(path: string, options: FsStatOptions & { throwIfNoEntry: false }): FsStats | undefined;
    lstat(path: string, options?: FsStatOptions | null): FsStats;
    /** Resolve a path to its canonical absolute form (removing ., .. and duplicate separators). */
    realpath(path: string, options?: FsEncoding | { encoding?: FsEncoding | null } | null): string;
    /** CC extension: the name of the mount a path lives on, or null if the path does not exist. */
    getDrive(path: string): string | null;
    /** CC extension: the free space on the mount a path lives on, in bytes, or "unlimited". */
    getFreeSpace(path: string): number | "unlimited";
    /** CC extension: the total capacity of the mount a path lives on, in bytes, or null for read-only mounts (such as the ROM). */
    getCapacity(path: string): number | null;
    /** CC extension: whether the path lives on a read-only mount. */
    isReadOnly(path: string): boolean;
}
/** Meant for ROM library code (`/rom/lib`); programs use the public module around it. */
declare function require(id: "internal/fs"): FSAPI;
declare module "internal/fs" { const fs: FSAPI; export = fs; }
