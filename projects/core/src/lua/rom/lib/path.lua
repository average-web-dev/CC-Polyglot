-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `path`: Node's POSIX path functions (path.ts in Lua).

local validators = require("internal/validators")
local validateString = validators.validateString

local path = { sep = "/", delimiter = ":" }
path.posix = path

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

function path.normalize(p)
    validateString(p, "path")
    if p == "" then return "." end
    local absolute = startsWith(p, "/")
    local trailing = endsWith(p, "/")
    local result = normalizeSegments(p, absolute)
    if result == "" then return absolute and "/" or trailing and "./" or "." end
    if trailing then result = result .. "/" end
    return absolute and "/" .. result or result
end

function path.isAbsolute(p)
    validateString(p, "path")
    return startsWith(p, "/")
end

function path.join(...)
    local parts = {}
    for i = 1, select("#", ...) do
        local p = select(i, ...)
        validateString(p, "path")
        if p ~= "" then parts[#parts + 1] = p end
    end
    if #parts == 0 then return "." end
    return path.normalize(table.concat(parts, "/"))
end

--- An absolute path: the paths from right to left until one is absolute, else against process.cwd().
function path.resolve(...)
    local n = select("#", ...)
    local resolved, absolute = "", false
    local i = n
    while i >= 0 and not absolute do
        local p
        if i >= 1 then
            p = select(i, ...)
            validateString(p, "paths[" .. i .. "]")
        else
            p = process.cwd()
        end
        if p ~= "" then
            resolved = resolved == "" and p or p .. "/" .. resolved
            absolute = startsWith(p, "/")
        end
        i = i - 1
    end
    return "/" .. normalizeSegments(resolved, true)
end

function path.relative(from, to)
    validateString(from, "from")
    validateString(to, "to")
    local fromParts, toParts = split(path.resolve(from)), split(path.resolve(to))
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

function path.basename(p, suffix)
    validateString(p, "path")
    if suffix ~= nil then validateString(suffix, "suffix") end
    local finish = trimEnd(p, 0)
    local base = string.sub(p, lastSlash(p, finish) + 1, finish)
    if suffix ~= nil and suffix ~= base and endsWith(base, suffix) then base = string.sub(base, 1, #base - #suffix) end
    return base
end

function path.extname(p)
    validateString(p, "path")
    local base = path.basename(p)
    local dot = 0
    for i = #base, 1, -1 do
        if string.sub(base, i, i) == "." then dot = i break end
    end
    return dot <= 1 and "" or string.sub(base, dot)
end

--- `{ root, dir, base, ext, name }` of a path.
function path.parse(p)
    validateString(p, "path")
    local root = startsWith(p, "/") and "/" or ""
    local base, ext = path.basename(p), path.extname(p)
    local dir = p == "" and "" or path.dirname(p)
    if dir == "." and not startsWith(p, ".") then dir = "" end
    return { root = root, dir = dir, base = base, ext = ext, name = ext ~= "" and string.sub(base, 1, #base - #ext) or base }
end

function path.format(parts)
    validators.validateTable(parts, "pathObject")
    local function text(value) return value ~= nil and value ~= "" and value or nil end
    local dir = text(parts.dir) or text(parts.root) or ""
    local ext = text(parts.ext) or ""
    if ext ~= "" and not startsWith(ext, ".") then ext = "." .. ext end
    local base = text(parts.base) or (text(parts.name) or "") .. ext
    if dir == "" then return base end
    return dir == parts.root and dir .. base or dir .. "/" .. base
end

--- Node's Windows helper; on POSIX the path unchanged.
function path.toNamespacedPath(p)
    return p
end

return path
