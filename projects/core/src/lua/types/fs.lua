-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta fs

---Node's file system module. Every operation comes as `fooSync` (blocks the process, raises an `FsError`) and
---`foo(…, callback)` (Node's error-first callback, called later); `fs/async` has the forms that wait in a task. The CC
---extensions `getDrive`, `getCapacity`, `getFreeSpace` and `isReadOnly` are here too. File offsets count from 0.
---@class FsModule
---@field constants table<string, integer> Access modes (`F_OK`, `R_OK`, `W_OK`, `X_OK`) and copy flags (`COPYFILE_EXCL`).
---@field F_OK integer The path exists.
---@field R_OK integer The path can be read.
---@field W_OK integer The path can be written.
---@field X_OK integer The path can be executed.
local fs = {}

---The error of a failed operation (raised by the sync forms, passed to the callbacks).
---@class FsError
---@field name string "Error".
---@field code string The POSIX code: "ENOENT", "EEXIST", "EISDIR", "ENOTEMPTY", "EROFS", …
---@field errno integer Its Linux errno.
---@field syscall string The operation ("open", "mkdir", …).
---@field path string The path.
---@field dest string The destination of a copy or rename.
---@field message string "ENOENT: no such file or directory, open '/a'".
---@field traceback string Where it was raised.

---A path's stats (Node's `fs.Stats`); times are epoch milliseconds.
---@class FsStats
---@field dev integer
---@field ino integer
---@field mode integer The file type and permission bits.
---@field nlink integer
---@field uid integer
---@field gid integer
---@field rdev integer
---@field size integer The size in bytes.
---@field blksize integer
---@field blocks integer
---@field atimeMs number
---@field mtimeMs number
---@field ctimeMs number
---@field birthtimeMs number
---@field readOnly boolean CC extension: the path lives on a read-only mount.
local FsStats = {}

---A directory entry, as `readdir` with `withFileTypes` returns it.
---@class FsDirent
---@field name string
---@field parentPath string The absolute path of the directory containing it.
---@field path string Deprecated name of `parentPath`.
local FsDirent = {}

---A regular file.
---@return boolean
function FsStats:isFile() end

---A directory.
---@return boolean
function FsStats:isDirectory() end

---Always false.
---@return boolean
function FsStats:isSymbolicLink() end

---Always false.
---@return boolean
function FsStats:isBlockDevice() end

---A device (`/dev`).
---@return boolean
function FsStats:isCharacterDevice() end

---Always false.
---@return boolean
function FsStats:isFIFO() end

---Always false.
---@return boolean
function FsStats:isSocket() end

---A regular file.
---@return boolean
function FsDirent:isFile() end

---A directory.
---@return boolean
function FsDirent:isDirectory() end

---Always false.
---@return boolean
function FsDirent:isSymbolicLink() end

---Always false.
---@return boolean
function FsDirent:isBlockDevice() end

---A device (`/dev`).
---@return boolean
function FsDirent:isCharacterDevice() end

---Always false.
---@return boolean
function FsDirent:isFIFO() end

---Always false.
---@return boolean
function FsDirent:isSocket() end

---@class FsReadFileOptions
---@field encoding? string|nil "utf8", "latin1", "base64", "hex", …; nil: the bytes as they are.
---@field flag? string

---@class FsWriteFileOptions
---@field encoding? string|nil
---@field flag? string "w" or "a".
---@field mode? integer

---@class FsReaddirOptions
---@field encoding? string|nil
---@field withFileTypes? boolean `FsDirent`s instead of names.
---@field recursive? boolean The entries of the subdirectories too.

---@class FsMkdirOptions
---@field recursive? boolean Create the parents, no error if it exists.
---@field mode? integer

---@class FsRmOptions
---@field recursive? boolean
---@field force? boolean No error if it does not exist.

---@class FsRmdirOptions
---@field recursive? boolean

---@class FsCpOptions
---@field recursive? boolean
---@field force? boolean Overwrite what exists (default true).
---@field errorOnExist? boolean With `force = false`: fail if the destination exists.

---@class FsStatOptions
---@field throwIfNoEntry? boolean false: nil instead of an error for a missing path.

---Check that the path exists and allows `mode` (`F_OK`, `R_OK`, `W_OK`, `X_OK`); raises if not.
---@param path string
---@param mode? integer
function fs.accessSync(path, mode) end

---`accessSync` with a callback, called later.
---@param path string
---@param mode? integer
---@param callback fun(err: FsError|nil)
function fs.access(path, mode, callback) end

---Append to a file, creating it.
---@param path string
---@param data string
---@param options? FsWriteFileOptions|string
function fs.appendFileSync(path, data, options) end

---`appendFileSync` with a callback, called later.
---@param path string
---@param data string
---@param options? FsWriteFileOptions|string
---@param callback fun(err: FsError|nil)
function fs.appendFile(path, data, options, callback) end

---Copy a file (`mode` `constants.COPYFILE_EXCL`: fail if `dest` exists).
---@param src string
---@param dest string
---@param mode? integer
function fs.copyFileSync(src, dest, mode) end

---`copyFileSync` with a callback, called later.
---@param src string
---@param dest string
---@param mode? integer
---@param callback fun(err: FsError|nil)
function fs.copyFile(src, dest, mode, callback) end

---Copy a file or, with `recursive`, a directory.
---@param src string
---@param dest string
---@param options? FsCpOptions
function fs.cpSync(src, dest, options) end

---`cpSync` with a callback, called later.
---@param src string
---@param dest string
---@param options? FsCpOptions
---@param callback fun(err: FsError|nil)
function fs.cp(src, dest, options, callback) end

---The path's stats (there are no links: as `stat`).
---@param path string
---@param options? FsStatOptions
---@return FsStats|nil
function fs.lstatSync(path, options) end

---`lstatSync` with a callback, called later.
---@param path string
---@param options? FsStatOptions
---@param callback fun(err: FsError|nil, value: FsStats|nil)
function fs.lstat(path, options, callback) end

---Create a directory; with `recursive` its parents too (then: the first directory created, or nil).
---@param path string
---@param options? FsMkdirOptions
---@return string|nil
function fs.mkdirSync(path, options) end

---`mkdirSync` with a callback, called later.
---@param path string
---@param options? FsMkdirOptions
---@param callback fun(err: FsError|nil, value: string|nil)
function fs.mkdir(path, options, callback) end

---The names of a directory's entries, or with `withFileTypes` their `FsDirent`s.
---@param path string
---@param options? FsReaddirOptions|string
---@return string[]|FsDirent[]
function fs.readdirSync(path, options) end

---`readdirSync` with a callback, called later.
---@param path string
---@param options? FsReaddirOptions|string
---@param callback fun(err: FsError|nil, value: string[]|FsDirent[])
function fs.readdir(path, options, callback) end

---A file's contents: a string of its bytes, or decoded with `encoding` ("utf8", …).
---@param path string
---@param options? FsReadFileOptions|string
---@return string
function fs.readFileSync(path, options) end

---`readFileSync` with a callback, called later.
---@param path string
---@param options? FsReadFileOptions|string
---@param callback fun(err: FsError|nil, value: string)
function fs.readFile(path, options, callback) end

---The absolute, normalized path; raises if it does not exist.
---@param path string
---@param options? table|string
---@return string
function fs.realpathSync(path, options) end

---`realpathSync` with a callback, called later.
---@param path string
---@param options? table|string
---@param callback fun(err: FsError|nil, value: string)
function fs.realpath(path, options, callback) end

---Move a file or directory.
---@param oldPath string
---@param newPath string
function fs.renameSync(oldPath, newPath) end

---`renameSync` with a callback, called later.
---@param oldPath string
---@param newPath string
---@param callback fun(err: FsError|nil)
function fs.rename(oldPath, newPath, callback) end

---Remove a file or, with `recursive`, a directory.
---@param path string
---@param options? FsRmOptions
function fs.rmSync(path, options) end

---`rmSync` with a callback, called later.
---@param path string
---@param options? FsRmOptions
---@param callback fun(err: FsError|nil)
function fs.rm(path, options, callback) end

---Remove an empty directory.
---@param path string
---@param options? FsRmdirOptions
function fs.rmdirSync(path, options) end

---`rmdirSync` with a callback, called later.
---@param path string
---@param options? FsRmdirOptions
---@param callback fun(err: FsError|nil)
function fs.rmdir(path, options, callback) end

---The path's stats; nil with `throwIfNoEntry = false` if it does not exist.
---@param path string
---@param options? FsStatOptions
---@return FsStats|nil
function fs.statSync(path, options) end

---`statSync` with a callback, called later.
---@param path string
---@param options? FsStatOptions
---@param callback fun(err: FsError|nil, value: FsStats|nil)
function fs.stat(path, options, callback) end

---Remove a file.
---@param path string
function fs.unlinkSync(path) end

---`unlinkSync` with a callback, called later.
---@param path string
---@param callback fun(err: FsError|nil)
function fs.unlink(path, callback) end

---Write a file, replacing it.
---@param path string
---@param data string
---@param options? FsWriteFileOptions|string
function fs.writeFileSync(path, data, options) end

---`writeFileSync` with a callback, called later.
---@param path string
---@param data string
---@param options? FsWriteFileOptions|string
---@param callback fun(err: FsError|nil)
function fs.writeFile(path, data, options, callback) end

---Whether the path exists.
---@param path string
---@return boolean
function fs.existsSync(path) end

---`existsSync` with a callback, called later (no error argument, as in Node).
---@param path string
---@param callback fun(exists: boolean)
function fs.exists(path, callback) end

---The drive (mount) the path is on, or nil if it does not exist.
---@param path string
---@return string|nil
function fs.getDrive(path) end

---The free space of the path's mount in bytes, or "unlimited".
---@param path string
---@return integer|"unlimited"
function fs.getFreeSpace(path) end

---The capacity of the path's mount in bytes, or nil for a read-only mount.
---@param path string
---@return integer|nil
function fs.getCapacity(path) end

---Whether the path is on a read-only mount.
---@param path string
---@return boolean
function fs.isReadOnly(path) end

return fs
