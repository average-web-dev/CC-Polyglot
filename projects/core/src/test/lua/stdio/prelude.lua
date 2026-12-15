-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Helpers of the Lua library tests (the twins of src/test/ts/stdio, Q31 of 20.L), run by StdioLuaLibraryTest as
-- /test.lua next to /prelude.lua. A failed check raises; the test fails when /test.lua ends with another code than 0.

local prelude = {}

local function show(value)
    if type(value) == "string" then return string.format("%q", value) end
    return tostring(value)
end

--- Deep equality of plain values and tables.
local function same(a, b)
    if a == b then return true end
    if type(a) ~= "table" or type(b) ~= "table" then return false end
    for k, v in pairs(a) do if not same(v, b[k]) then return false end end
    for k in pairs(b) do if a[k] == nil then return false end end
    return true
end
prelude.same = same

local function dump(value)
    if type(value) ~= "table" then return show(value) end
    local parts = {}
    for k, v in pairs(value) do parts[#parts + 1] = "[" .. show(k) .. "] = " .. dump(v) end
    table.sort(parts)
    return "{ " .. table.concat(parts, ", ") .. " }"
end
prelude.dump = dump

function prelude.eq(actual, expected, message)
    if not same(actual, expected) then
        error((message and message .. ": " or "") .. "expected " .. dump(expected) .. ", got " .. dump(actual), 2)
    end
end

function prelude.ok(value, message)
    if not value then error(message or "expected a true value", 2) end
end

--- `fn(…)` must raise an error object with `code`; returns it.
function prelude.throws(fn, code, ...)
    local ok, err = pcall(fn, ...)
    if ok then error("expected an error " .. tostring(code), 2) end
    if code ~= nil and (type(err) ~= "table" or err.code ~= code) then
        error("expected an error " .. code .. ", got " .. tostring(err), 2)
    end
    return err
end

--- A writable terminal-like sink: what is written collects in `out`; with `columns` it is a TTY of that width.
function prelude.sink(columns)
    local s = { out = "", isTTY = columns ~= nil, columns = columns }
    function s:write(chunk) self.out = self.out .. chunk return true end
    function s:on() return self end
    function s:off() return self end
    return s
end

--- A readable terminal-like source: `feed(text)` decodes it into "keydown" / "paste" / … events, as a TTY's input in
--- event mode does; `queue(text)` keeps text for a blocking read (`_readRaw`, which gives nil, the end of input, once
--- the queue is empty; `read`, a non-terminal interface's, takes from the same queue).
function prelude.source()
    local keys = require("internal/keys")
    local e = require("events").EventEmitter.new()
    e.isTTY, e.isRaw = true, false
    local queued = {}
    function e:setRawMode(mode) self.isRaw = mode return self end
    function e:feed(text)
        for _, input in ipairs(keys.decodeInput(text)) do self:emit(input.type, input) end
        return self
    end
    function e:queue(text) queued[#queued + 1] = text return self end
    function e:_readRaw() return table.remove(queued, 1) end
    function e:read() return table.remove(queued, 1) end
    return e
end

return prelude
