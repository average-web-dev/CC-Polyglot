---
module: fs
group: Files and settings
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# fs

Files and directories on the computer, its disks and the ROM. The module follows Node.js's `fs`: the same
operations, options and error codes, plus a few for the computer's drives.

### Forms of an operation
Most operations come in three forms that do the same work and differ in how the program waits for it:

- **blocking**: the call returns the result once the work is done;
- **with a callback**: the call returns at once, and a function the program passes is called with the error or the
  result later;
- **returning a promise**: from the module's promise flavour, resolved with the result or rejected with the error.

### Paths and errors
Paths are absolute, or relative to the program's working directory. A file system on a computer has no links and no
permissions: every existing path can be read, and it can be written unless it lies on a read-only mount (the ROM, a
read-only disk).

An operation that fails throws (or passes, or rejects with) an error with Node's code (`ENOENT` for a missing path,
`EEXIST`, `ENOTDIR`, `EISDIR`, `ENOTEMPTY`, `EROFS`, …), the name of the operation and the path concerned. Paths in
errors and results are absolute.

### Text and bytes
Reading gives the file's bytes, unless an encoding is given: then it gives text. The encodings are `utf8`, `latin1`
(also `binary` and `ascii`: one character per byte), `base64` and `hex`. Writing takes text (encoded as UTF-8 unless
another encoding is given), binary data or a list of byte values.

### In Lua
Lua's `fs` follows LuaFileSystem (`attributes`, `dir`, `mkdir`, `rmdir`, `touch`, `currentdir`, `chdir`) with
Penlight's helpers (`readFile`, `writeFile`, `appendFile`, `exists`, `isFile`, `isDir`) and `remove`, `rename` and
`copy`; the computer's drives are the same. Every function blocks, and `fs/async` has the same ones waiting in a task.
A failure the program must expect gives nil and the error, as Lua's `io.open` does; a misuse (a path that is no
string) raises. Strings are bytes, so there are no encodings. Files are read and written piece by piece with Lua's own
`io.open` and `io.lines`, which hold a file's contents while it is open and write them back when it is flushed or
closed, or when the program ends (what was only added at the end is appended, so a growing log is not written anew).
Opening a file for writing on a read-only mount fails at once. `os.remove` and `os.rename` work too.

## access {#access}

Checks that a path exists and can be used in the given way: exists (the default), read, write or execute (the access
modes in `constants`). Fails with `ENOENT` for a missing path and `EROFS` when asking to write to a read-only mount.

## appendFile {#appendFile}

Adds data to the end of a file, creating the file if it does not exist. Takes the same arguments as `writeFile`.

## copyFile {#copyFile}

Copies one file. An existing file at the destination is replaced, unless the copy flag `COPYFILE_EXCL` is given: then
it fails with `EEXIST`. The destination's directory must exist; copying a directory fails with `EISDIR`.

## cp {#cp}

Copies a file or a whole directory tree, creating the missing parents of the destination. A directory is only copied
when the copy is recursive (`EISDIR` otherwise); its contents are merged into an existing directory. Existing files are
overwritten, unless overwriting is turned off: then they are skipped, or reported as `EEXIST` if asked to.

## exists {#exists}

Whether a path exists.

## lstat {#lstat}

The same as `stat`: a computer's file system has no links.

## mkdir {#mkdir}

Creates a directory. Its parent must exist (`ENOENT`) and the path must not (`EEXIST`). Created recursively, missing
parents are created too, an existing directory is no error, and the result is the first directory that was created
(nothing, if none was).

## readdir {#readdir}

Lists the names in a directory. It can list entries that also say whether each is a file or a directory, and it can
include the contents of the subdirectories, as paths relative to the listed directory. Fails with `ENOENT` for a
missing path and `ENOTDIR` for a file.

## readFile {#readFile}

Reads the whole content of a file: its bytes, or text when an encoding is given. Fails with `ENOENT` for a missing
file and `EISDIR` for a directory.

## realpath {#realpath}

The absolute, canonical form of a path, without `.`, `..` and repeated separators. The path must exist (`ENOENT`).

## rename {#rename}

Moves a file or directory to a new path. An existing file at the new path is replaced, as is an existing empty
directory when a directory is moved. The new path's directory must exist.

## rm {#rm}

Deletes a file or directory. A directory is only deleted, with all its contents, when the removal is recursive
(`EISDIR` otherwise). Forced, a path that does not exist is no error; other errors still are.

## rmdir {#rmdir}

Deletes an empty directory. Fails with `ENOTDIR` for a file and `ENOTEMPTY` for a directory that has entries.

## stat {#stat}

Information about a path: its size, whether it is a file or a directory, whether it is read-only, and when it was
created, changed and last read (in milliseconds since the epoch). Fails with `ENOENT` for a missing path, unless asked
to give nothing instead.

## unlink {#unlink}

Deletes a file. Fails with `EISDIR` for a directory (`rm` and `rmdir` delete those).

## writeFile {#writeFile}

Writes data to a file, replacing its content if it exists and creating it if not. The file's directory must exist.
It can also add to the end of the file instead, or fail with `EEXIST` if the file already exists.

## getDrive {#getDrive}

The name of the mount a path lies on: `hdd` for the computer's own storage, `rom` for the ROM, or the mount of a
disk. Nothing if the path does not exist.

## getFreeSpace {#getFreeSpace}

The free space, in bytes, on the mount a path lies on, or `unlimited` for a mount without a limit.

## getCapacity {#getCapacity}

The total size, in bytes, of the mount a path lies on. Nothing for a read-only mount such as the ROM.

## isReadOnly {#isReadOnly}

Whether a path lies on a read-only mount.

## attributes {#attributes}

A path's attributes, as LuaFileSystem gives them: what it is (`file`, `directory` or `char device`), its size, its
permissions as text, and when it was last read and written, in seconds since the epoch. With the name of one
attribute, only that one. Nil and `ENOENT` for a missing path.

## dir {#dir}

Goes through a directory's entries in a loop: each name with what it is (`file`, `directory`, `char device`).
Recursive, it also goes through the subdirectories, naming their entries by their paths from the listed directory.
Unlike the other functions, it raises when the directory cannot be listed (`ENOENT`, `ENOTDIR`), as LuaFileSystem's
does, since a loop cannot take nil.

## remove {#remove}

Deletes a file or an empty directory, as `os.remove` does. Recursive, it deletes a directory with all its contents;
forced, a path that does not exist is no error.

## copy {#copy}

Copies a file, or with `recursive` a directory with its contents, creating the missing parents of the destination.
Existing files are overwritten, unless overwriting is turned off: then they are skipped, or reported as `EEXIST` if
asked to. Copying a directory without `recursive` fails with `EISDIR`.

## touch {#touch}

Creates an empty file, or moves an existing file's modification time to now (by writing its content again, as there is
no other way). A directory is left as it is.

## currentdir {#currentdir}

The program's working directory, the same as `process.cwd()`.

## chdir {#chdir}

Changes the program's working directory, the same as `process.chdir`, but gives nil and the error (`ENOENT`, `ENOTDIR`)
instead of raising.

## isFile {#isFile}

Whether a path exists and is a file (a device file under `/dev` included).

## isDir {#isDir}

Whether a path exists and is a directory.

## constants {#constants}

The named numbers of the module: the access modes for `access` (`F_OK`, `R_OK`, `W_OK`, `X_OK`) and the copy flags
for `copyFile` (`COPYFILE_EXCL` and others).

## F_OK {#F_OK}

The access mode "exists", the same as `constants.F_OK`.

## R_OK {#R_OK}

The access mode "can be read", the same as `constants.R_OK`.

## W_OK {#W_OK}

The access mode "can be written", the same as `constants.W_OK`.

## X_OK {#X_OK}

The access mode "can be executed", the same as `constants.X_OK`.

## FsWriteFileOptions {#FsWriteFileOptions}

How `writeFile` and `appendFile` write.

- `encoding` (string, optional): how text is turned into bytes (see [Text and bytes](#text-and-bytes)); UTF-8 if not
  given.
- `flag` (string, optional): `w` to replace the content (the default of `writeFile`) or `a` to add to its end (the
  default of `appendFile`); with `x`, writing fails with `EEXIST` if the file exists. A `+` is accepted and changes
  nothing.
- `mode` (number, optional): accepted and ignored, as files have no permissions.

## FsCpOptions {#FsCpOptions}

How `cp` copies.

- `recursive` (boolean, optional): copy a directory with everything in it; without it, copying a directory fails.
- `force` (boolean, optional): overwrite existing files; on by default.
- `errorOnExist` (boolean, optional): when not overwriting, fail with `EEXIST` at an existing file instead of skipping
  it.

## FsStatOptions {#FsStatOptions}

How `stat` and `lstat` treat a missing path.

- `throwIfNoEntry` (boolean, optional): `false` gives nothing for a missing path instead of failing with `ENOENT`.

## FsMkdirOptions {#FsMkdirOptions}

How `mkdir` creates a directory.

- `recursive` (boolean, optional): create the missing parents too, and accept a directory that already exists.
- `mode` (number, optional): accepted and ignored, as files have no permissions.

## FsReaddirOptions {#FsReaddirOptions}

What `readdir` lists.

- `encoding` (string, optional): accepted and ignored; names are always strings.
- `withFileTypes` (boolean, optional): list entries that also say whether each is a file or a directory, instead of
  names.
- `recursive` (boolean, optional): include the contents of the subdirectories, as paths relative to the listed
  directory.

## FsReadFileOptions {#FsReadFileOptions}

How `readFile` reads.

- `encoding` (string, optional): the encoding to decode the content with (see [Text and bytes](#text-and-bytes));
  without it, the result is bytes.
- `flag` (string, optional): accepted for compatibility; reading always opens the file for reading.

## FsRmOptions {#FsRmOptions}

How `rm` deletes.

- `recursive` (boolean, optional): delete a directory with everything in it; without it, deleting a directory fails.
- `force` (boolean, optional): a path that does not exist is no error.

## FsRmdirOptions {#FsRmdirOptions}

How `rmdir` deletes.

- `recursive` (boolean, optional): delete the directory with everything in it, as `rm` does when recursive. Node
  deprecated this.

## FsError {#FsError}

The error of a failed operation (see [Paths and errors](#paths-and-errors)).

- `code` (string): what went wrong, as Node names it: `ENOENT`, `EEXIST`, `ENOTDIR`, `EISDIR`, `ENOTEMPTY`, `EROFS`, ….
- `errno` (number, optional): the number of the error, negative as in Node.
- `syscall` (string, optional): the operation that failed, such as `open` or `mkdir`.
- `path` (string, optional): the path concerned, absolute.
- `dest` (string, optional): for a copy or a move, the destination.
- `name` (string): the name of the error's kind.
- `message` (string): a message for people, with the code, the operation and the path.
- `stack` (string, optional): where the error was made (JavaScript's name).
- `traceback` (string): where the error was raised, as a stack traceback (Lua's name).
- `cause` (any, optional): the error that caused this one, if any.

## FsStats {#FsStats}

Information about a path, as `stat` gives it, in the form of Node's. Times are in milliseconds since the epoch. A
computer's file system has no devices, links, owners or permissions of its own, so several fields have fixed values.

- `dev` (number): always 0.
- `ino` (number): always 0.
- `mode` (number): the kind and permissions as on Linux: a directory, a device or a file, readable by all and
  writable unless read-only.
- `nlink` (number): always 1.
- `uid` (number): always 0.
- `gid` (number): always 0.
- `rdev` (number): always 0.
- `size` (number): the size in bytes; 0 for a directory.
- `blksize` (number): always 4096.
- `blocks` (number): the size in blocks of 512 bytes, rounded up.
- `atimeMs` (number): when it was last read.
- `mtimeMs` (number): when it was last changed.
- `ctimeMs` (number): the same as `mtimeMs`.
- `birthtimeMs` (number): when it was created.
- `readOnly` (boolean): whether it lies on a read-only mount. Not part of Node.
- `isFile()` (boolean): whether it is a file.
- `isDirectory()` (boolean): whether it is a directory.
- `isSymbolicLink()` (boolean): always false.
- `isBlockDevice()` (boolean): always false.
- `isCharacterDevice()` (boolean): whether it is a device file under `/dev`.
- `isFIFO()` (boolean): always false.
- `isSocket()` (boolean): always false.

## FsDirent {#FsDirent}

An entry of a directory, as `readdir` lists it when asked for entries, in the form of Node's.

- `name` (string): its name.
- `parentPath` (string): the absolute path of the directory it is in.
- `path` (string): the same as `parentPath`; Node deprecated this name.
- `isFile()` (boolean): whether it is a file.
- `isDirectory()` (boolean): whether it is a directory.
- `isSymbolicLink()` (boolean): always false.
- `isBlockDevice()` (boolean): always false.
- `isCharacterDevice()` (boolean): whether it is a device file under `/dev`.
- `isFIFO()` (boolean): always false.
- `isSocket()` (boolean): always false.

## FsAttributes {#FsAttributes}

A path's attributes, as `attributes` gives them, in LuaFileSystem's form. Times are in seconds since the epoch, as
`os.time` counts. As in `FsStats`, several fields have fixed values.

- `mode` (string): `file`, `directory` or `char device` (a device file under `/dev`).
- `size` (number): the size in bytes; 0 for a directory.
- `permissions` (string): as `ls -l` shows them, `rw-r--r--` for a file, without the `w`s on a read-only mount.
- `access` (number): when it was last read.
- `modification` (number): when it was last changed.
- `change` (number): the same as `modification`.
- `dev` (number): always 0.
- `ino` (number): always 0.
- `nlink` (number): always 1.
- `uid` (number): always 0.
- `gid` (number): always 0.
- `rdev` (number): always 0.
- `blocks` (number): the size in blocks of 512 bytes, rounded up.
- `blksize` (number): always 4096.

## FsDirOptions {#FsDirOptions}

What `dir` goes through.

- `recursive` (boolean, optional): also the contents of the subdirectories, named by their paths from the listed
  directory.

## FsRemoveOptions {#FsRemoveOptions}

How `remove` deletes.

- `recursive` (boolean, optional): delete a directory with everything in it; without it, only an empty one.
- `force` (boolean, optional): a path that does not exist is no error.

## FsCopyOptions {#FsCopyOptions}

How `copy` copies.

- `recursive` (boolean, optional): copy a directory with everything in it; without it, copying a directory fails.
- `force` (boolean, optional): overwrite existing files; on by default.
- `errorOnExist` (boolean, optional): when not overwriting, fail with `EEXIST` at an existing file instead of skipping
  it.
