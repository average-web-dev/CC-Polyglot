-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta path

---POSIX path functions with Penlight's names (`pl.path`).
---@class PathModule
---@field sep "/" The path separator.
---@field dirsep ":" The separator of PATH-like lists.
local path = {}

---The path with `.` and `..` resolved and repeated slashes merged.
---@param path string
---@return string
function path.normpath(path) end

---Whether the path starts with `/`.
---@param path string
---@return boolean
function path.isabs(path) end

---The paths joined with `/` and normalized; an absolute path starts again from there.
---@param ... string
---@return string
function path.join(...) end

---The absolute form of the path, against `pwd` (default: the working directory).
---@param path string
---@param pwd? string
---@return string
function path.abspath(path, pwd) end

---The path relative to `start` (default: the working directory).
---@param path string
---@param start? string
---@return string
function path.relpath(path, start) end

---The directory part of the path.
---@param path string
---@return string
function path.dirname(path) end

---The last segment of the path.
---@param path string
---@return string
function path.basename(path) end

---The extension of the last segment, with the dot ("" if none).
---@param path string
---@return string
function path.extension(path) end

---The path without its extension, and the extension.
---@param path string
---@return string root
---@return string ext
function path.splitext(path) end

---The directory part and the last segment.
---@param path string
---@return string dir
---@return string base
function path.splitpath(path) end

return path
