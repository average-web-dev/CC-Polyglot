-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `snbt`: Minecraft's stringified NBT (20.L L6g), what `data get` prints and what `/give` and `/summon` take. Lua's
--- form after lua-cjson, as `json`: `snbt.decode(text)` and `snbt.encode(value)`. The parser is Java's (Minecraft
--- 1.21.1's rules), shared with JavaScript's `snbt.parse`; the values are those of `json.decode`: compounds tables,
--- lists and arrays tables with `json.array_mt`, every number a number, `true` / `false` the bytes 1 / 0.
---
--- ```lua
--- local item = snbt.decode('{id:"minecraft:stone",Count:3b}')
--- print(item.id, item.Count)                       --> minecraft:stone  3
--- print(snbt.encode({ Count = 3, id = "minecraft:stone" }))   --> {Count:3,id:"minecraft:stone"}
--- ```

local errors = require("internal/errors")
local validators = require("internal/validators")
local json = require("json")
local native = require("internal/snbt")

local snbt = {}

--- Read SNBT text: a compound, list, array, string or number. Text Minecraft would reject raises a SyntaxError
--- (`ERR_SNBT_SYNTAX`) with the `position` in the text (a byte, from 1).
function snbt.decode(text)
    validators.validateString(text, "text")
    local ok, result = pcall(native.parse, text)
    if not ok then
        if type(result) == "table" and result.code == "ERR_SNBT_SYNTAX" then
            local position = result.bytePosition + 1
            errors.raise(errors.new("SyntaxError", "ERR_SNBT_SYNTAX", result.message .. " at position " .. position, 2,
                { position = position }))
        end
        errors.raise(result)
    end
    return json.decode(result)
end

-- ── encode ───────────────────────────────────────────────────────────────────────

local SnbtArray = { __name = "SnbtArray" }
SnbtArray.__index = SnbtArray

local INT_MIN, INT_MAX = -2147483648, 2147483647
local SAFE = 2 ^ 53
local ARRAYS = {
    byte = { prefix = "B", suffix = "b", min = -128, max = 255, kind = "byte array" },
    int = { prefix = "I", suffix = "", min = INT_MIN, max = INT_MAX, kind = "int array" },
    long = { prefix = "L", suffix = "L", min = -SAFE, max = SAFE, kind = "long array" },
}

local function makeArray(kind, values, name)
    validators.validateTable(values, name)
    local spec = ARRAYS[kind]
    local copy = {}
    for i = 1, #values do
        validators.validateInteger(values[i], name .. "[" .. i .. "]", spec.min, spec.max)
        copy[i] = values[i]
    end
    return setmetatable({ kind = kind, values = copy }, SnbtArray)
end

--- A byte array for `encode` (`[B;…]`): whole numbers from -128 to 255 (128 to 255 are written as their signed byte).
function snbt.byteArray(values) return makeArray("byte", values, "values") end

--- An int array for `encode` (`[I;…]`): whole numbers in an int's range.
function snbt.intArray(values) return makeArray("int", values, "values") end

--- A long array for `encode` (`[L;…]`): whole numbers (exact up to 2^53, as Lua's numbers are).
function snbt.longArray(values) return makeArray("long", values, "values") end

local SIMPLE_KEY = "^[%w_%-%.%+]+$"

--- A string in quotes, as Minecraft writes one: double quotes, unless the text's first quote is a double quote.
local function quote(text)
    local quoteChar
    local body = text:gsub("[\\\"']", function(c)
        if c == "\\" then return "\\\\" end
        if quoteChar == nil then quoteChar = c == '"' and "'" or '"' end
        if c == quoteChar then return "\\" .. c end
        return c
    end)
    quoteChar = quoteChar or '"'
    return quoteChar .. body .. quoteChar
end

local function encodeError(name, message, fields)
    return errors.new(name, "ERR_SNBT_ENCODE", message, 4, fields)
end

local function isInteger(n) return n % 1 == 0 end

--- The shortest text that reads back as `n`.
local function shortest(n)
    for digits = 1, 17 do
        local text = string.format("%." .. digits .. "g", n)
        if tonumber(text) == n then return text end
    end
    return string.format("%.17g", n)
end

local function checkFinite(n)
    if n ~= n or n == math.huge or n == -math.huge then
        errors.raise(encodeError("RangeError", "SNBT has no " .. tostring(n)))
    end
end

--- How a list writes its numbers: one kind for all of them, as SNBT lists hold one type.
local function numberWriter(numbers)
    local ints, longs = true, true
    for _, n in ipairs(numbers) do
        checkFinite(n)
        if not isInteger(n) or n < INT_MIN or n > INT_MAX then ints = false end
        if not isInteger(n) or math.abs(n) > SAFE then longs = false end
    end
    if ints then return function(n) return string.format("%d", n) end end
    if longs then return function(n) return string.format("%dL", n) end end
    return function(n) return shortest(n) .. "d" end
end

--- Whether a table is a list: `json.array_mt` / `json.empty_array`, or keys 1..n.
local function isList(t)
    if getmetatable(t) == json.array_mt or t == json.empty_array then return true end
    local n = #t
    if n == 0 then return false end
    local count = 0
    for _ in pairs(t) do count = count + 1 end
    return count == n
end

local function kindOf(value)
    local kind = type(value)
    if kind ~= "table" then return kind end
    if getmetatable(value) == SnbtArray then return ARRAYS[value.kind].kind end
    if value == json.null then return "json.null" end
    return isList(value) and "list" or "compound"
end

local write

local function writeList(t, seen)
    local n = t == json.empty_array and 0 or #t
    local kinds, kindList = {}, {}
    for i = 1, n do
        local kind = kindOf(t[i])
        if not kinds[kind] then
            kinds[kind] = true
            kindList[#kindList + 1] = kind
        end
    end
    if #kindList > 1 then
        errors.raise(encodeError("TypeError", "An SNBT list holds one type, not " .. table.concat(kindList, " and ")))
    end
    local out = {}
    if kindList[1] == "number" then
        local numbers = {}
        for i = 1, n do numbers[i] = t[i] end
        local writeNumber = numberWriter(numbers)
        for i = 1, n do out[i] = writeNumber(t[i]) end
    else
        for i = 1, n do out[i] = write(t[i], seen) end
    end
    return "[" .. table.concat(out, ",") .. "]"
end

local function writeCompound(t, seen)
    local keys = {}
    for key in pairs(t) do
        if type(key) ~= "string" then
            errors.raise(encodeError("TypeError", "An SNBT compound's keys are strings, not " .. type(key)))
        end
        keys[#keys + 1] = key
    end
    table.sort(keys)
    local out = {}
    for i, key in ipairs(keys) do
        out[i] = (key:find(SIMPLE_KEY) and key or quote(key)) .. ":" .. write(t[key], seen)
    end
    return "{" .. table.concat(out, ",") .. "}"
end

local function writeArray(array)
    local spec = ARRAYS[array.kind]
    local out = {}
    for i, n in ipairs(array.values) do
        if array.kind == "byte" and n > 127 then n = n - 256 end
        out[i] = string.format("%d", n) .. spec.suffix
    end
    return "[" .. spec.prefix .. ";" .. table.concat(out, ",") .. "]"
end

write = function(value, seen)
    local kind = type(value)
    if kind == "string" then return quote(value) end
    if kind == "boolean" then return value and "1b" or "0b" end
    if kind == "number" then return numberWriter({ value })(value) end
    if kind == "table" and value ~= json.null then
        if getmetatable(value) == SnbtArray then return writeArray(value) end
        if seen[value] then errors.raise(encodeError("TypeError", "Converting a circular structure to SNBT")) end
        seen[value] = true
        local text = isList(value) and writeList(value, seen) or writeCompound(value, seen)
        seen[value] = nil
        return text
    end
    errors.raise(encodeError("TypeError", "SNBT cannot hold " .. (value == json.null and "json.null" or kind)))
end

--- Write a value as SNBT that Minecraft reads back: tables with keys 1..n (or `json.array_mt`, `json.empty_array`)
--- as lists of one type (numbers all as ints, longs or doubles), other tables as compounds (keys sorted), strings
--- quoted, booleans as bytes, `snbt.byteArray` / `intArray` / `longArray` as arrays. nil, `json.null`, functions,
--- cycles and lists of mixed types raise a TypeError, NaN and the infinities a RangeError (`ERR_SNBT_ENCODE`).
function snbt.encode(value)
    return write(value, {})
end

return snbt
