-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta fs/async

---`fs` in a task (JS's `fs/promises`): the same functions with the same results (nil and an `FsError` for a failure a
---program must expect), each waiting in the calling task while the process's other tasks go on.
---@class FsAsyncModule
local fs = {}

---@param path string
---@param field? string
---@return FsAttributes|string|integer|nil
---@return FsError|nil err
function fs.attributes(path, field) end

---@param path string
---@param options? FsDirOptions
---@return fun(): string|nil, "file"|"directory"|"char device"|nil
function fs.dir(path, options) end

---@param path string
---@param options? FsMkdirOptions
---@return true|nil
---@return FsError|nil err
function fs.mkdir(path, options) end

---@param path string
---@return true|nil
---@return FsError|nil err
function fs.rmdir(path) end

---@param path string
---@param options? FsRemoveOptions
---@return true|nil
---@return FsError|nil err
function fs.remove(path, options) end

---@param oldPath string
---@param newPath string
---@return true|nil
---@return FsError|nil err
function fs.rename(oldPath, newPath) end

---@param src string
---@param dest string
---@param options? FsCopyOptions
---@return true|nil
---@return FsError|nil err
function fs.copy(src, dest, options) end

---@param path string
---@return true|nil
---@return FsError|nil err
function fs.touch(path) end

---@return string
function fs.currentdir() end

---@param path string
---@return true|nil
---@return FsError|nil err
function fs.chdir(path) end

---@param path string
---@return string|nil
---@return FsError|nil err
function fs.readFile(path) end

---@param path string
---@param data string
---@return true|nil
---@return FsError|nil err
function fs.writeFile(path, data) end

---@param path string
---@param data string
---@return true|nil
---@return FsError|nil err
function fs.appendFile(path, data) end

---@param path string
---@return boolean
function fs.exists(path) end

---@param path string
---@return boolean
function fs.isFile(path) end

---@param path string
---@return boolean
function fs.isDir(path) end

---@param path string
---@return string|nil
---@return FsError|nil err
function fs.realpath(path) end

---@param path string
---@return string|nil
function fs.getDrive(path) end

---@param path string
---@return integer|"unlimited"
function fs.getFreeSpace(path) end

---@param path string
---@return integer|nil
function fs.getCapacity(path) end

---@param path string
---@return boolean
function fs.isReadOnly(path) end

return fs
