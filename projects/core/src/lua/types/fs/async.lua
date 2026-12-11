-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta fs/async

---`fs` in a task (JS's `fs/promises`): each operation waits for its callback form and returns its value or raises its
---`FsError`; other tasks run meanwhile.
---@class FsAsyncModule
---@field constants table<string, integer> As `fs.constants`.
local fs = {}

---Check that the path exists and allows `mode` (`F_OK`, `R_OK`, `W_OK`, `X_OK`); raises if not.
---@param path string
---@param mode? integer
function fs.access(path, mode) end

---Append to a file, creating it.
---@param path string
---@param data string
---@param options? FsWriteFileOptions|string
function fs.appendFile(path, data, options) end

---Copy a file (`mode` `constants.COPYFILE_EXCL`: fail if `dest` exists).
---@param src string
---@param dest string
---@param mode? integer
function fs.copyFile(src, dest, mode) end

---Copy a file or, with `recursive`, a directory.
---@param src string
---@param dest string
---@param options? FsCpOptions
function fs.cp(src, dest, options) end

---The path's stats (there are no links: as `stat`).
---@param path string
---@param options? FsStatOptions
---@return FsStats|nil
function fs.lstat(path, options) end

---Create a directory; with `recursive` its parents too (then: the first directory created, or nil).
---@param path string
---@param options? FsMkdirOptions
---@return string|nil
function fs.mkdir(path, options) end

---The names of a directory's entries, or with `withFileTypes` their `FsDirent`s.
---@param path string
---@param options? FsReaddirOptions|string
---@return string[]|FsDirent[]
function fs.readdir(path, options) end

---A file's contents: a string of its bytes, or decoded with `encoding` ("utf8", …).
---@param path string
---@param options? FsReadFileOptions|string
---@return string
function fs.readFile(path, options) end

---The absolute, normalized path; raises if it does not exist.
---@param path string
---@param options? table|string
---@return string
function fs.realpath(path, options) end

---Move a file or directory.
---@param oldPath string
---@param newPath string
function fs.rename(oldPath, newPath) end

---Remove a file or, with `recursive`, a directory.
---@param path string
---@param options? FsRmOptions
function fs.rm(path, options) end

---Remove an empty directory.
---@param path string
---@param options? FsRmdirOptions
function fs.rmdir(path, options) end

---The path's stats; nil with `throwIfNoEntry = false` if it does not exist.
---@param path string
---@param options? FsStatOptions
---@return FsStats|nil
function fs.stat(path, options) end

---Remove a file.
---@param path string
function fs.unlink(path) end

---Write a file, replacing it.
---@param path string
---@param data string
---@param options? FsWriteFileOptions|string
function fs.writeFile(path, data, options) end

---Whether the path exists.
---@param path string
---@return boolean
function fs.exists(path) end

---As `fs.getDrive`.
---@param path string
---@return string|nil
function fs.getDrive(path) end

---As `fs.getFreeSpace`.
---@param path string
---@return integer|"unlimited"
function fs.getFreeSpace(path) end

---As `fs.getCapacity`.
---@param path string
---@return integer|nil
function fs.getCapacity(path) end

---As `fs.isReadOnly`.
---@param path string
---@return boolean
function fs.isReadOnly(path) end

return fs
