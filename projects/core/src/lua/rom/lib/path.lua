-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `path`: POSIX path functions with Penlight's names (`pl.path`; path.ts in Lua, L7): `join`, `normpath`,
--- `abspath`, `relpath`, `isabs`, `dirname`, `basename`, `extension`, `splitext`, `splitpath`. Whether a path exists
--- is `fs`'s business.
---
--- ```lua
--- path.join("/rom", "lib", "../bin")      -- /rom/bin
--- path.splitext("notes/todo.txt")         -- "notes/todo", ".txt"
--- path.relpath("/a/d", "/a/b/c")          -- ../../d
--- ```

local validators = require("internal/validators")
local validateString = validators.validateString

local path = { sep = "/", dirsep = ":" }

local function split(text)
    local out = {}
    for segment in string.gmatch(text, "[^/]+") do out[#out + 1] = segment end
    return out
end

local function startsWith(text, prefix) return string.sub(text, 1, #prefix) == prefix end
local function endsWith(text, suffix) return suffix == "" or string.sub(text, -#suffix) == suffix end

--- Resolve `.` and `..` segments (leading `..` are kept unless the path is absolute).
local function normalizeSegments(text, absolute)
    local out = {}
    for _, segment in ipairs(split(text)) do
        if segment == ".." then
            if #out > 0 and out[#out] ~= ".." then
                out[#out] = nil
            elseif not absolute then
                out[#out + 1] = ".."
            end
        elseif segment ~= "." then
            out[#out + 1] = segment
        end
    end
    return table.concat(out, "/")
end

--- `p` with `.` and `..` segments and doubled slashes resolved (leading `..` are kept unless the path is absolute).
function path.normpath(p)
    validateString(p, "path")
    if p == "" then return "." end
    local absolute = startsWith(p, "/")
    local trailing = endsWith(p, "/")
    local result = normalizeSegments(p, absolute)
    if result == "" then return absolute and "/" or trailing and "./" or "." end
    if trailing then result = result .. "/" end
    return absolute and "/" .. result or result
end

function path.isabs(p)
    validateString(p, "path")
    return startsWith(p, "/")
end

--- The paths joined with `/`, normalized; an absolute path starts again from there, as Penlight's.
function path.join(...)
    local parts = {}
    for i = 1, select("#", ...) do
        local p = select(i, ...)
        validateString(p, "path")
        if startsWith(p, "/") then parts = {} end
        if p ~= "" then parts[#parts + 1] = p end
    end
    if #parts == 0 then return "." end
    return path.normpath(table.concat(parts, "/"))
end

--- The absolute form of `p`, against `pwd` (default: process.cwd()).
function path.abspath(p, pwd)
    validateString(p, "path")
    if pwd ~= nil then validateString(pwd, "pwd") end
    if not startsWith(p, "/") then
        pwd = pwd or process.cwd()
        p = (startsWith(pwd, "/") and pwd or process.cwd() .. "/" .. pwd) .. "/" .. p
    end
    return "/" .. normalizeSegments(p, true)
end

--- `p` relative to `start` (default: process.cwd()).
function path.relpath(p, start)
    validateString(p, "path")
    if start ~= nil then validateString(start, "start") end
    local fromParts, toParts = split(path.abspath(start or process.cwd())), split(path.abspath(p))
    local common = 0
    while common < #fromParts and common < #toParts and fromParts[common + 1] == toParts[common + 1] do
        common = common + 1
    end
    local out = {}
    for _ = common + 1, #fromParts do out[#out + 1] = ".." end
    for i = common + 1, #toParts do out[#out + 1] = toParts[i] end
    return table.concat(out, "/")
end

--- The end of `p` without trailing slashes (at least 1).
local function trimEnd(p, keep)
    local finish = #p
    while finish > keep and string.sub(p, finish, finish) == "/" do finish = finish - 1 end
    return finish
end

--- The position of the last `/` at or before `finish`, or 0.
local function lastSlash(p, finish)
    for i = finish, 1, -1 do
        if string.sub(p, i, i) == "/" then return i end
    end
    return 0
end

function path.dirname(p)
    validateString(p, "path")
    if p == "" then return "." end
    local finish = trimEnd(p, 1)
    local slash = lastSlash(p, finish)
    if slash == 0 then return "." end
    if slash == 1 then return "/" end
    local dir = string.sub(p, 1, slash - 1)
    while #dir > 1 and endsWith(dir, "/") do dir = string.sub(dir, 1, -2) end
    return dir
end

--- The last segment of `p` (trailing slashes ignored).
function path.basename(p)
    validateString(p, "path")
    local finish = trimEnd(p, 0)
    return string.sub(p, lastSlash(p, finish) + 1, finish)
end

--- The extension of `p` with its dot (`.gz` of `a.tar.gz`), or "" (a leading dot starts no extension).
function path.extension(p)
    validateString(p, "path")
    local base = path.basename(p)
    local dot = 0
    for i = #base, 1, -1 do
        if string.sub(base, i, i) == "." then dot = i break end
    end
    return dot <= 1 and "" or string.sub(base, dot)
end

--- `p` without its extension, and the extension: `splitext("a/b.txt")` is `"a/b", ".txt"`.
function path.splitext(p)
    local ext = path.extension(p)
    local finish = trimEnd(p, 0)
    return string.sub(p, 1, finish - #ext), ext
end

--- The directory and the last segment: `splitpath("/a/b.txt")` is `"/a", "b.txt"`.
function path.splitpath(p)
    return path.dirname(p), path.basename(p)
end

return path
