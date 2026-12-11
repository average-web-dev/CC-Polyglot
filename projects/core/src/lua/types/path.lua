-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta path

---Node's POSIX path functions.
---@class PathModule
---@field sep "/" The path separator.
---@field delimiter ":" The separator of PATH-like lists.
---@field posix PathModule The POSIX flavour: this module itself.
local path = {}

---The parts of a path, as `parse` returns them and `format` takes them.
---@class PathParts
---@field root string `/` for an absolute path, else "".
---@field dir string The directory.
---@field base string The last segment.
---@field ext string Its extension, with the dot ("" if none).
---@field name string The last segment without the extension.

---The path with `.` and `..` resolved and repeated slashes merged.
---@param path string
---@return string
function path.normalize(path) end

---Whether the path starts with `/`.
---@param path string
---@return boolean
function path.isAbsolute(path) end

---The paths joined with `/`, then normalized.
---@param ... string
---@return string
function path.join(...) end

---An absolute path: the paths from right to left until one is absolute, else against `process.cwd()`.
---@param ... string
---@return string
function path.resolve(...) end

---The relative path from `from` to `to` (both resolved first).
---@param from string
---@param to string
---@return string
function path.relative(from, to) end

---The directory of a path.
---@param path string
---@return string
function path.dirname(path) end

---The last segment of a path, without `suffix` if it ends with it.
---@param path string
---@param suffix? string
---@return string
function path.basename(path, suffix) end

---The extension of the last segment, with the dot ("" if none).
---@param path string
---@return string
function path.extname(path) end

---The parts of a path.
---@param path string
---@return PathParts
function path.parse(path) end

---A path from its parts (`dir` or `root`, then `base` or `name` and `ext`).
---@param parts PathParts|table
---@return string
function path.format(parts) end

---Node's Windows helper; on POSIX the path unchanged.
---@param path string
---@return string
function path.toNamespacedPath(path) end

return path
