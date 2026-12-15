-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta fs

---The file system in LuaFileSystem's form (`attributes`, `dir`, `mkdir`, `rmdir`, `touch`, `currentdir`, `chdir`) with
---Penlight's helpers (`readFile`, `writeFile`, `appendFile`, `exists`, `isFile`, `isDir`) and the CC extensions
---(`getDrive`, `getCapacity`, `getFreeSpace`, `isReadOnly`). Every function blocks the process (`fs/async` has the
---same ones waiting in a task). A failure a program must expect gives nil and an `FsError`; a misuse raises. Paths are
---absolute or relative to the working directory. Files are opened with Lua's `io.open`.
---@class FsModule
local fs = {}

---The error of a failed operation, the second result of a function that gives nil.
---@class FsError
---@field name string "Error".
---@field code string The POSIX code: "ENOENT", "EEXIST", "EISDIR", "ENOTEMPTY", "EROFS", …
---@field errno integer Its Linux errno.
---@field syscall string The operation ("open", "mkdir", …).
---@field path string The path.
---@field dest string The destination of a copy or rename.
---@field message string "ENOENT: no such file or directory, open '/a'".
---@field traceback string Where it was made.

---A path's attributes, as LuaFileSystem's; times are seconds since the epoch, as `os.time`.
---@class FsAttributes
---@field dev integer
---@field ino integer
---@field mode "file"|"directory"|"char device" What the path is (devices in /dev are char devices).
---@field nlink integer
---@field uid integer
---@field gid integer
---@field rdev integer
---@field access integer When it was last read.
---@field modification integer When it was last written.
---@field change integer When its contents or attributes last changed.
---@field size integer The size in bytes.
---@field permissions string "rw-r--r--", without the write bits on a read-only mount.
---@field blocks integer
---@field blksize integer

---@class FsDirOptions
---@field recursive? boolean Also the contents of the subdirectories, named by their paths from the listed directory.

---@class FsMkdirOptions
---@field recursive? boolean Create the missing parents too; an existing directory is no failure.

---@class FsRemoveOptions
---@field recursive? boolean Remove a directory with its contents.
---@field force? boolean A missing path is no failure.

---@class FsCopyOptions
---@field recursive? boolean Copy a directory with its contents.
---@field force? boolean Overwrite what exists at the destination (true by default).
---@field errorOnExist? boolean Without `force`, fail with `EEXIST` when the destination exists.

---The attributes of a path, or only its `field`; nil and an error (`ENOENT`) when it does not exist.
---@param path string
---@param field? "dev"|"ino"|"mode"|"nlink"|"uid"|"gid"|"rdev"|"access"|"modification"|"change"|"size"|"permissions"|"blocks"|"blksize"
---@return FsAttributes|string|integer|nil
---@return FsError|nil err
function fs.attributes(path, field) end

---An iterator over a directory's entries: each name and its mode ("file", "directory", "char device"). Raises when
---the directory cannot be listed, as LuaFileSystem's.
---@param path string
---@param options? FsDirOptions
---@return fun(): string|nil, "file"|"directory"|"char device"|nil
function fs.dir(path, options) end

---Create a directory: true, or nil and an error (`EEXIST`, `ENOENT` for a missing parent without `recursive`).
---@param path string
---@param options? FsMkdirOptions
---@return true|nil
---@return FsError|nil err
function fs.mkdir(path, options) end

---Remove an empty directory: true, or nil and an error (`ENOTEMPTY`, `ENOENT`, `ENOTDIR`).
---@param path string
---@return true|nil
---@return FsError|nil err
function fs.rmdir(path) end

---Remove a file or an empty directory (as `os.remove`), or with `recursive` a directory and its contents: true, or nil
---and an error.
---@param path string
---@param options? FsRemoveOptions
---@return true|nil
---@return FsError|nil err
function fs.remove(path, options) end

---Rename or move a file or directory: true, or nil and an error.
---@param oldPath string
---@param newPath string
---@return true|nil
---@return FsError|nil err
function fs.rename(oldPath, newPath) end

---Copy a file, or with `recursive` a directory: true, or nil and an error (`EISDIR` for a directory without it).
---@param src string
---@param dest string
---@param options? FsCopyOptions
---@return true|nil
---@return FsError|nil err
function fs.copy(src, dest, options) end

---Create an empty file, or move an existing file's modification time to now: true, or nil and an error.
---@param path string
---@return true|nil
---@return FsError|nil err
function fs.touch(path) end

---The process's working directory (`process.cwd()`).
---@return string
function fs.currentdir() end

---Change the process's working directory: true, or nil and an error (`ENOENT`, `ENOTDIR`).
---@param path string
---@return true|nil
---@return FsError|nil err
function fs.chdir(path) end

---A file's contents (bytes, as Lua strings are), or nil and an error (`ENOENT`, `EISDIR`).
---@param path string
---@return string|nil
---@return FsError|nil err
function fs.readFile(path) end

---Replace a file's contents, creating it: true, or nil and an error (`EISDIR`, `EROFS`, `ENOSPC`).
---@param path string
---@param data string
---@return true|nil
---@return FsError|nil err
function fs.writeFile(path, data) end

---Append to a file, creating it: true, or nil and an error.
---@param path string
---@param data string
---@return true|nil
---@return FsError|nil err
function fs.appendFile(path, data) end

---Whether the path exists.
---@param path string
---@return boolean
function fs.exists(path) end

---Whether the path is a file (not a directory).
---@param path string
---@return boolean
function fs.isFile(path) end

---Whether the path is a directory.
---@param path string
---@return boolean
function fs.isDir(path) end

---The canonical absolute path (without `.`, `..` and doubled separators), or nil and an error (`ENOENT`).
---@param path string
---@return string|nil
---@return FsError|nil err
function fs.realpath(path) end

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
