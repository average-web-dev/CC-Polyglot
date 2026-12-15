-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- The ROM's errors (Q26 of 20.L): objects with `name`, `code`, `message` and the `traceback` where they were made,
--- `name: message` as text, with the codes and messages of JS's (internal/errors.ts), said in Lua's types. Not a
--- public module: programs check their own arguments.

local errors = {}

local meta = { __tostring = function(e) return e.name .. ": " .. e.message end }

--- A new error object. `level`: of the function the error is about, as for `error` (1: the caller of `new`).
function errors.new(name, code, message, level, fields)
    local e = { name = name, code = code, message = message }
    if fields ~= nil then for k, v in pairs(fields) do e[k] = v end end
    e.traceback = debug.traceback(nil, (level or 1) + 1)
    return setmetatable(e, meta)
end

--- Raise `e` without a position prefix (the object carries its traceback).
function errors.raise(e)
    error(e, 0)
end

--- Whether `e` is a system error (`ENOENT`, `EACCES`, …): a failure a program must expect, not a misuse.
function errors.isSystemError(e)
    return type(e) == "table" and type(e.code) == "string" and e.code:match("^E%u+$") ~= nil
end

local function describeName(name)
    if string.find(name, ".", 1, true) then return '"' .. name .. '" property' end
    return '"' .. name .. '" argument'
end

--- What a value is, as Node's messages say it: `type number (5)`, `nil`, `type table`.
local function describeValue(value)
    local kind = type(value)
    if kind == "nil" then return "nil" end
    if kind == "number" or kind == "boolean" then return "type " .. kind .. " (" .. tostring(value) .. ")" end
    if kind == "string" then
        local shown = #value > 25 and string.sub(value, 1, 25) .. "..." or value
        return "type string ('" .. shown .. "')"
    end
    return "type " .. kind
end
errors.describeValue = describeValue

--- `ERR_INVALID_ARG_TYPE`: `expected` a Lua type name or a list of them.
function errors.invalidArgType(name, expected, actual, level)
    if type(expected) ~= "table" then expected = { expected } end
    local what = #expected == 1 and "of type " .. expected[1]
        or "one of type " .. table.concat(expected, ", ", 1, #expected - 1) .. " or " .. expected[#expected]
    return errors.new("TypeError", "ERR_INVALID_ARG_TYPE",
        "The " .. describeName(name) .. " must be " .. what .. ". Received " .. describeValue(actual), (level or 1) + 1)
end

--- `ERR_INVALID_ARG_VALUE`: the right type, a value that is not allowed (`reason`, default "is invalid").
function errors.invalidArgValue(name, value, reason, level)
    local what = string.find(name, ".", 1, true) and "property" or "argument"
    return errors.new("TypeError", "ERR_INVALID_ARG_VALUE",
        "The " .. what .. " '" .. name .. "' " .. (reason or "is invalid") .. ". Received " .. describeValue(value),
        (level or 1) + 1)
end

--- `ERR_OUT_OF_RANGE`: `range` completes "It must be …" (`>= 0 && <= 10`, `an integer`).
function errors.outOfRange(name, range, received, level)
    return errors.new("RangeError", "ERR_OUT_OF_RANGE",
        'The value of "' .. name .. '" is out of range. It must be ' .. range .. ". Received " .. tostring(received),
        (level or 1) + 1)
end

return errors
