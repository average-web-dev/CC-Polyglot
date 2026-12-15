-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- Lua's files (`io.open`, `io.lines(name)`, `io.close`, `io.type`) over the native `internal/fs`, the natives of
--- `fs` (mounts, read-only drives). A file holds its contents while it is open and writes them back when it is
--- flushed or closed, and when the process ends (as C's buffered files do). What was only added at the end is appended
--- (the natives' append), so a growing file is not written anew; a file opened with "a" only collects what is
--- appended. Opening checks that the file can be written in a writing mode. Failures a program must expect give
--- `nil, err` with the error object of `fs` (`err.code`; its `tostring` is the message).

local native = require("internal/fs")
local loop = require("internal/loop")
local errors = require("internal/errors")
local validators = require("internal/validators")
local core = require("internal/fs_core")

local M = {}

local pack, unpack, concat = table.pack, table.unpack, table.concat

local File = { __name = "FILE*" }
File.__index = File

--- The files not closed yet: their contents are written when the process ends.
local open = {}
local hooked = false

local function flushAll()
    for file in pairs(open) do file:flush() end
end

local function systemError(code, description, syscall, path)
    return errors.new("Error", code, code .. ": " .. description .. ", " .. syscall .. " '" .. path .. "'", 3,
        { syscall = syscall, path = path })
end

--- Call the native `fn(…)`: true and its results, or false and the system error (a misuse is raised).
local function call(fn, ...)
    local result = pack(pcall(fn, ...))
    if result[1] or errors.isSystemError(result[2]) then return unpack(result, 1, result.n) end
    errors.raise(result[2])
end

local function check(file)
    if file._closed then error("attempt to use a closed file", 3) end
end

--- The whole contents, with what was appended since.
local function contents(file)
    if #file._tail > 0 then
        file._data = file._data .. concat(file._tail)
        file._tail = {}
    end
    return file._data
end

local function size(file)
    if file._data == nil then return file._size end
    local length = #file._data
    for _, part in ipairs(file._tail) do length = length + #part end
    return length
end

-- ── Reading ─────────────────────────────────────────────────────────────────────────────────────────────────────────

local function readLine(file, keepNewline)
    local data, pos = contents(file), file._pos
    if pos >= #data then return nil end
    local newline = data:find("\n", pos + 1, true)
    local stop = newline or #data
    file._pos = stop
    if newline ~= nil and not keepNewline then stop = stop - 1 end
    return data:sub(pos + 1, stop)
end

local function readNumber(file)
    local data = contents(file)
    local start = data:find("[^%s]", file._pos + 1) or #data + 1
    local numeral = data:match("^[%+%-]?0[xX]%x*%.?%x*", start)
        or data:match("^[%+%-]?%d*%.?%d*", start)
    local exponent = numeral ~= "" and data:match("^[eE][%+%-]?%d+", start + #numeral) or nil
    if exponent ~= nil then numeral = numeral .. exponent end
    file._pos = start - 1 + #numeral
    return tonumber(numeral)
end

local function readFormat(file, format, i)
    if type(format) == "number" then
        local data, pos = contents(file), file._pos
        if pos >= #data then return nil end
        local count = math.max(0, math.floor(format))
        file._pos = math.min(#data, pos + count)
        return data:sub(pos + 1, pos + count)
    end
    if type(format) ~= "string" then error("bad argument #" .. i .. " to 'read' (invalid format)", 3) end
    local kind = format:gsub("^%*", ""):sub(1, 1)
    if kind == "l" then return readLine(file, false) end
    if kind == "L" then return readLine(file, true) end
    if kind == "n" then return readNumber(file) end
    if kind == "a" then
        local data = contents(file)
        local rest = data:sub(file._pos + 1)
        file._pos = #data
        return rest
    end
    error("bad argument #" .. i .. " to 'read' (invalid format)", 3)
end

--- Read in the formats ("l" a line, "L" with its newline, "n" a number, "a" the rest, a count of bytes; "l" by
--- default): nil for the first one that finds nothing, and none after it.
function File:read(...)
    check(self)
    if not self._readable then return nil, systemError("EBADF", "bad file descriptor", "read", self._path) end
    local count = select("#", ...)
    if count == 0 then return readLine(self, false) end
    local results = {}
    for i = 1, count do
        local value = readFormat(self, (select(i, ...)), i)
        results[i] = value
        if value == nil then return unpack(results, 1, i) end
    end
    return unpack(results, 1, count)
end

--- An iterator reading in the formats ("l" by default) until the first nil.
function File:lines(...)
    check(self)
    local formats = pack(...)
    return function()
        if self._closed then error("file is already closed", 2) end
        return self:read(unpack(formats, 1, formats.n))
    end
end

-- ── Writing ─────────────────────────────────────────────────────────────────────────────────────────────────────────

local function writeOut(file)
    if not file._dirty then return true end
    local ok, err
    if file._data == nil then
        ok, err = call(native.appendFile, file._path, concat(file._tail))
        if ok then file._tail = {} end
    else
        local data = contents(file)
        if file._changedFrom >= file._written then
            ok, err = call(native.appendFile, file._path, data:sub(file._written + 1))
        else
            ok, err = call(native.writeFile, file._path, data)
        end
        if ok then file._written = #data end
    end
    if not ok then return nil, err end
    file._dirty, file._changedFrom = false, math.huge
    return true
end

local function put(file, text)
    local length = size(file)
    if file._append or file._pos == length then
        file._tail[#file._tail + 1] = text
        file._changedFrom = math.min(file._changedFrom, length)
        file._pos = length + #text
    else
        local data, pos = contents(file), file._pos
        file._data = data:sub(1, pos) .. text .. data:sub(pos + #text + 1)
        file._changedFrom = math.min(file._changedFrom, pos)
        file._pos = pos + #text
    end
    file._dirty = true
end

--- Write strings and numbers; the file, for more calls.
function File:write(...)
    check(self)
    if not self._writable then return nil, systemError("EBADF", "bad file descriptor", "write", self._path) end
    local newline = false
    for i = 1, select("#", ...) do
        local value = select(i, ...)
        if type(value) == "number" then
            value = string.format(value % 1 == 0 and "%d" or "%.14g", value)
        elseif type(value) ~= "string" then
            error("bad argument #" .. i .. " to 'write' (string expected, got " .. type(value) .. ")", 2)
        end
        put(self, value)
        newline = newline or value:find("\n", 1, true) ~= nil
    end
    if self._buffering == "no" or (self._buffering == "line" and newline) then
        local ok, err = writeOut(self)
        if not ok then return nil, err end
    end
    return self
end

--- Write what is buffered to the file.
function File:flush()
    check(self)
    return writeOut(self)
end

--- How much is buffered before it is written: "no" (each write), "full" (until flush or close, the default) or "line"
--- (each line).
function File:setvbuf(mode)
    check(self)
    validators.validateOneOf(mode, "mode", { "no", "full", "line" })
    self._buffering = mode
    return true
end

--- The position (bytes from the start) after moving `offset` from `whence` ("set", "cur" by default, "end").
function File:seek(whence, offset)
    check(self)
    whence = whence or "cur"
    validators.validateOneOf(whence, "whence", { "set", "cur", "end" })
    offset = offset or 0
    validators.validateInteger(offset, "offset")
    local base = whence == "set" and 0 or whence == "cur" and self._pos or size(self)
    if base + offset < 0 then return nil, systemError("EINVAL", "invalid argument", "seek", self._path) end
    self._pos = base + offset
    return self._pos
end

--- Write what is buffered and close the file; closed also when the write fails.
function File:close()
    check(self)
    local ok, err = writeOut(self)
    self._closed = true
    open[self] = nil
    if not ok then return nil, err end
    return true
end

function File:__tostring()
    return self._closed and "file (closed)" or "file (" .. self._path .. ")"
end

-- ── io ──────────────────────────────────────────────────────────────────────────────────────────────────────────────

--- Open `path` in `mode` ("r" by default, "w", "a", "r+", "w+", "a+"; a "b" is ignored, as strings are bytes): the
--- file, or `nil, err`.
function M.open(path, mode)
    if type(path) ~= "string" then
        error("bad argument #1 to 'open' (string expected, got " .. type(path) .. ")", 2)
    end
    mode = mode or "r"
    if type(mode) ~= "string" or not mode:match("^[rwa]%+?b*$") then
        error("bad argument #2 to 'open' (invalid mode)", 2)
    end
    local kind, plus = mode:sub(1, 1), mode:sub(2, 2) == "+"
    path = core.absolute(path)
    local file = setmetatable({
        _path = path, _readable = kind == "r" or plus, _writable = kind ~= "r" or plus, _append = kind == "a",
        _data = "", _tail = {}, _pos = 0, _dirty = false, _closed = false, _buffering = "full",
        -- How much of the contents the file on the drive has, and where the first change since is.
        _written = 0, _changedFrom = math.huge,
    }, File)
    local ok, err, data
    if kind == "w" then
        ok, err = call(native.writeFile, path, "")
    elseif kind == "a" then
        ok, err = call(native.appendFile, path, "")
    end
    if ok == false then return nil, err end
    if kind == "a" and not plus then
        local found
        ok, found = call(native.stat, path)
        if not ok then return nil, found end
        file._data, file._size, file._pos = nil, found.size, found.size
    elseif kind ~= "w" then
        ok, data = call(native.readFile, path)
        if not ok then return nil, data end
        if plus and kind == "r" then
            -- "r+" writes only later: its file must be writable now, not only when it is flushed.
            local writable, err = call(native.access, path, native.W_OK)
            if not writable then return nil, err end
        end
        file._data, file._written = data, #data
        if kind == "a" then file._pos = #data end
    end
    if not hooked then
        hooked = true
        loop.atExit(flushAll)
    end
    open[file] = true
    return file
end

--- An iterator over the file `path` in the formats ("l" by default), closing it at the end; raises when the file
--- cannot be opened.
function M.lines(path, ...)
    local file, err = M.open(path, "r")
    if file == nil then error(err, 2) end
    local formats = pack(...)
    return function()
        if file._closed then error("file is already closed", 2) end
        local results = pack(file:read(unpack(formats, 1, formats.n)))
        if results[1] == nil then file:close() end
        return unpack(results, 1, results.n)
    end
end

function M.close(file)
    if getmetatable(file) ~= File then
        error("bad argument #1 to 'close' (FILE* expected, got " .. type(file) .. ")", 2)
    end
    return file:close()
end

--- "file", "closed file", or nil for anything that is not a file.
function M.type(value)
    if getmetatable(value) ~= File then return nil end
    return value._closed and "closed file" or "file"
end

return M
