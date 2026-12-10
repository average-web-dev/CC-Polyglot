## Functions

Generated from the declarations of the native module `internal/fs`.

- `readFile(path: string, options?: { encoding?: null; flag?: string } | null): Uint8Array`, `readFile(path: string, options: FsEncoding | FsReadFileOptions & { encoding: FsEncoding }): string`, `readFile(path: string, options?: FsEncoding | FsReadFileOptions | null): string | Uint8Array`: Read the entire contents of a file.
- `writeFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): void`: Write data to a file, replacing it if it already exists.
- `appendFile(path: string, data: string | ArrayBufferView | ArrayBuffer | number[], options?: FsEncoding | FsWriteFileOptions | null): void`: Append data to a file, creating it if it does not exist.
- `readdir(path: string, options: FsReaddirOptions & { withFileTypes: true }): FsDirent[]`, `readdir(path: string, options?: FsEncoding | FsReaddirOptions | null): string[]`: List the entries of a directory.
- `mkdir(path: string, options?: number | FsMkdirOptions | null): string | undefined`: Create a directory.
- `rmdir(path: string, options?: FsRmdirOptions | null): void`: Remove an empty directory.
- `rm(path: string, options?: FsRmOptions | null): void`: Delete a file or directory.
- `unlink(path: string): void`: Delete a file.
- `rename(oldPath: string, newPath: string): void`: Rename (move) a file or directory.
- `copyFile(src: string, dest: string, mode?: number): void`: Copy a single file.
- `cp(src: string, dest: string, options?: FsCpOptions | null): void`: Copy a file or directory tree.
- `exists(path: string): boolean`: Returns true if the path exists.
- `access(path: string, mode?: number): void`: Check that a path is accessible.
- `stat(path: string, options: FsStatOptions & { throwIfNoEntry: false }): FsStats | undefined`, `stat(path: string, options?: FsStatOptions | null): FsStats`: Returns a Node-style Stats object for a path.
- `lstat(path: string, options: FsStatOptions & { throwIfNoEntry: false }): FsStats | undefined`, `lstat(path: string, options?: FsStatOptions | null): FsStats`: Returns a Node-style Stats object for a path.
- `realpath(path: string, options?: FsEncoding | { encoding?: FsEncoding | null } | null): string`: Resolve a path to its canonical absolute form (removing ., .. and duplicate separators).
- `getDrive(path: string): string | null`: CC extension: the name of the mount a path lives on, or null if the path does not exist.
- `getFreeSpace(path: string): number | "unlimited"`: CC extension: the free space on the mount a path lives on, in bytes, or "unlimited".
- `getCapacity(path: string): number | null`: CC extension: the total capacity of the mount a path lives on, in bytes, or null for read-only mounts (such as the ROM).
- `isReadOnly(path: string): boolean`: CC extension: whether the path lives on a read-only mount.
