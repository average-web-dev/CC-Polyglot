-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `json`: JSON for Lua, with lua-cjson's API (JavaScript has its built-in `JSON`). Parsing and writing are Java's
--- (`internal/json`): strict RFC 8259, errors with the position, the output as JSON.stringify writes it, keys sorted.

local native = require("internal/json")
local errors = require("internal/errors")
local validators = require("internal/validators")

local json = {}

local function readOnly(name)
    return function() error(name .. " cannot be changed", 2) end
end

--- The metatable that marks a table as an array, also when empty; `decode` gives every array it.
json.array_mt = { __list = true }

--- JSON's null: what `decode` gives for it (never nil, so arrays keep their length) and `encode` writes as null.
json.null = setmetatable({}, {
    __tostring = function() return "json.null" end,
    __newindex = readOnly("json.null"),
    __metatable = "json.null",
})

--- An empty array, as `encode` writes `[]` (an empty table is `{}`).
json.empty_array = setmetatable({}, {
    __list = true,
    __tostring = function() return "json.empty_array" end,
    __newindex = readOnly("json.empty_array"),
    __metatable = "json.empty_array",
})

local function raise(kind, message, offset, line, column)
    if kind == "SYNTAX" then
        local position = offset + 1
        errors.raise(errors.new("SyntaxError", "ERR_JSON_PARSE",
            message .. " at position " .. position .. " (line " .. line .. " column " .. column .. ")", 3,
            { position = position, line = line, column = column }))
    end
    errors.raise(errors.new("TypeError", kind == "CYCLE" and "ERR_JSON_CYCLE" or "ERR_JSON_ENCODE", message, 3))
end

local function settled(ok, ...)
    if not ok then raise(...) end
    return (...)
end

--- Parse JSON text into Lua values: objects are tables, arrays tables with `json.array_mt`, null `json.null`.
function json.decode(text)
    validators.validateString(text, "text")
    return settled(native.decode(text, json.null, json.array_mt))
end

--- Write a value as JSON text. `options.indent`: spaces (a number, at most 10) or a string to indent with.
function json.encode(value, options)
    local indent
    if options ~= nil then
        validators.validateTable(options, "options")
        indent = options.indent
        if indent ~= nil and type(indent) ~= "number" and type(indent) ~= "string" then
            errors.raise(errors.invalidArgType("options.indent", { "number", "string" }, indent, 2))
        end
    end
    return settled(native.encode(value, indent, json.null, json.empty_array, json.array_mt))
end

return json
