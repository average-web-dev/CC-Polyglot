-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `inspect` and `format` in Lua (internal/util/inspect.ts in Lua's words): values are shown as Lua writes them,
--- `{ 1, 2, 3 }`, `{ a = 1, b = "x" }`, `<function>`, `<cycle>` (the user's decision for 20.L, L2b); `format` reads
--- Node's placeholders. What `util` prints (Lua has no console: it prints with print / io.write).

local M = {}

local DEFAULT_DEPTH = 2
local BREAK_LENGTH = 80
local MAX_ARRAY_LENGTH = 100
local MAX_STRING_LENGTH = 10000
local INDENT = "  "

local KEYWORDS = {}
for word in string.gmatch("and break do else elseif end false for function goto if in local nil not or repeat return "
    .. "then true until while", "%S+") do
    KEYWORDS[word] = true
end

local ESCAPES = { ["\n"] = "\\n", ["\r"] = "\\r", ["\t"] = "\\t", ["\\"] = "\\\\", ['"'] = '\\"', ["\0"] = "\\0" }

--- A string as a Lua literal in double quotes.
local function quote(text)
    return '"' .. string.gsub(text, '[%c"\\]', function(c)
        return ESCAPES[c] or string.format("\\%d", string.byte(c))
    end) .. '"'
end
M.quote = quote

local function number(value)
    if value ~= value then return "nan" end
    if value == math.huge then return "inf" end
    if value == -math.huge then return "-inf" end
    if value % 1 == 0 and math.abs(value) < 2 ^ 53 then return string.format("%d", value) end
    return tostring(value)
end

local function isIdentifier(key)
    return type(key) == "string" and string.find(key, "^[%a_][%w_]*$") ~= nil and not KEYWORDS[key]
end

--- The number of entries 1..n of a table (its list part), and whether that is all of it.
local function listLength(value)
    local n = 0
    while rawget(value, n + 1) ~= nil do n = n + 1 end
    for key in pairs(value) do
        if type(key) ~= "number" or key < 1 or key > n or key % 1 ~= 0 then return n, false end
    end
    return n, true
end

local TYPE_ORDER = { number = 1, string = 2, boolean = 3 }

local function keyOrder(a, b)
    local ta, tb = type(a), type(b)
    if ta ~= tb then return (TYPE_ORDER[ta] or 4) < (TYPE_ORDER[tb] or 4) end
    if ta == "number" or ta == "string" then return a < b end
    return tostring(a) < tostring(b)
end

--- Node's default styles (inspect.styles), by what a Lua value is.
local STYLES = { special = { 36, 39 }, number = { 33, 39 }, boolean = { 33, 39 }, ["nil"] = { 90, 39 },
    string = { 32, 39 } }

local function stylize(options, text, style)
    if not options.colors then return text end
    local codes = STYLES[style]
    return "\27[" .. codes[1] .. "m" .. text .. "\27[" .. codes[2] .. "m"
end

local function plural(n, word)
    return n .. " more " .. word .. (n == 1 and "" or "s")
end

local inspectValue

local function inspectTable(value, depth, options, seen, level)
    local meta = getmetatable(value)
    if type(meta) == "table" and rawget(meta, "__tostring") ~= nil then
        local ok, text = pcall(tostring, value)
        if ok and type(text) == "string" then return text end
    end
    if seen[value] then return stylize(options, "<cycle>", "special") end
    if next(value) == nil then return "{}" end
    if options.depth ~= nil and depth > options.depth then return stylize(options, "{...}", "special") end

    seen[value] = true
    local parts = {}
    local n, isList = listLength(value)
    local shownItems = math.min(n, options.maxArrayLength)
    for i = 1, shownItems do
        parts[#parts + 1] = inspectValue(rawget(value, i), depth + 1, options, seen, level + 1)
    end
    if shownItems < n then parts[#parts + 1] = "... " .. plural(n - shownItems, "item") end
    if not isList then
        local keys = {}
        for key in pairs(value) do
            if not (type(key) == "number" and key >= 1 and key <= n and key % 1 == 0) then keys[#keys + 1] = key end
        end
        table.sort(keys, keyOrder)
        for _, key in ipairs(keys) do
            local shown = isIdentifier(key) and key
                or "[" .. inspectValue(key, depth + 1, options, seen, level + 1) .. "]"
            parts[#parts + 1] = shown .. " = " .. inspectValue(rawget(value, key), depth + 1, options, seen, level + 1)
        end
    end
    seen[value] = nil

    local line = "{ " .. table.concat(parts, ", ") .. " }"
    local width = #(options.colors and M.stripVTControlCharacters(line) or line) + #INDENT * level
    if width <= options.breakLength and not string.find(line, "\n", 1, true) then return line end
    local inner = string.rep(INDENT, level + 1)
    return "{\n" .. inner .. table.concat(parts, ",\n" .. inner) .. "\n" .. string.rep(INDENT, level) .. "}"
end

inspectValue = function(value, depth, options, seen, level)
    local kind = type(value)
    if kind == "string" then
        if #value > options.maxStringLength then
            return stylize(options, quote(string.sub(value, 1, options.maxStringLength)), "string") .. "... "
                .. plural(#value - options.maxStringLength, "character")
        end
        return stylize(options, quote(value), "string")
    end
    if kind == "number" then return stylize(options, number(value), "number") end
    if kind == "table" then return inspectTable(value, depth, options, seen, level) end
    if kind == "nil" or kind == "boolean" then return stylize(options, tostring(value), kind) end
    return stylize(options, "<" .. kind .. ">", "special")
end

--- A value as Lua writes it. `options`: `depth` (levels of nested tables shown, default 2; `math.huge` for all),
--- `breakLength` (a table longer than this is written over several lines, default 80), `colors` (ANSI colours as
--- Node's inspect.styles, default false), `maxArrayLength` (list entries shown, default 100), `maxStringLength`
--- (characters of a string shown, default 10000).
function M.inspect(value, options)
    if options ~= nil and type(options) ~= "table" then
        local errors = require("internal/errors")
        errors.raise(errors.invalidArgType("options", "table", options, 2))
    end
    options = options or {}
    local resolved = {
        depth = options.depth == nil and DEFAULT_DEPTH or options.depth,
        breakLength = options.breakLength or BREAK_LENGTH,
        colors = options.colors == true,
        maxArrayLength = math.max(0, options.maxArrayLength or MAX_ARRAY_LENGTH),
        maxStringLength = math.max(0, options.maxStringLength or MAX_STRING_LENGTH),
    }
    if resolved.depth == math.huge then resolved.depth = nil end
    return inspectValue(value, 0, resolved, {}, 0)
end

-- ── JSON for %j ──────────────────────────────────────────────────────────────────

local function json(value, seen)
    local kind = type(value)
    if kind == "nil" then return "null" end
    if kind == "boolean" then return tostring(value) end
    if kind == "number" then
        if value ~= value or value == math.huge or value == -math.huge then return "null" end
        return number(value)
    end
    if kind == "string" then
        return '"' .. string.gsub(value, '[%c"\\]', function(c)
            local short = ({ ["\n"] = "\\n", ["\r"] = "\\r", ["\t"] = "\\t", ['"'] = '\\"', ["\\"] = "\\\\" })[c]
            return short or string.format("\\u%04x", string.byte(c))
        end) .. '"'
    end
    if kind ~= "table" then return nil end
    if seen[value] then error("cycle", 0) end
    seen[value] = true
    local parts = {}
    local n, isList = listLength(value)
    if isList and n > 0 then
        for i = 1, n do parts[i] = json(value[i], seen) or "null" end
        seen[value] = nil
        return "[" .. table.concat(parts, ",") .. "]"
    end
    local keys = {}
    for key in pairs(value) do keys[#keys + 1] = key end
    table.sort(keys, keyOrder)
    for _, key in ipairs(keys) do
        local item = json(value[key], seen)
        if item ~= nil then parts[#parts + 1] = json(tostring(key), seen) .. ":" .. item end
    end
    seen[value] = nil
    return "{" .. table.concat(parts, ",") .. "}"
end

-- ── format ──────────────────────────────────────────────────────────────────────

local function plain(value, options)
    if type(value) == "string" then return value end
    return M.inspect(value, options)
end

--- A value for %s: strings and numbers as they are, tables inspected one level deep.
local function asString(value, options)
    local kind = type(value)
    if kind == "string" then return value end
    if kind == "number" then return number(value) end
    if kind == "table" then
        local meta = getmetatable(value)
        if type(meta) == "table" and rawget(meta, "__tostring") ~= nil then return tostring(value) end
        return M.inspect(value, { depth = 0, breakLength = options.breakLength })
    end
    return M.inspect(value, options)
end

local function toInteger(value)
    local n = tonumber(value)
    if n == nil or n ~= n then return "nan" end
    if n == math.huge or n == -math.huge then return number(n) end
    return number(n >= 0 and math.floor(n) or math.ceil(n))
end

--- Node's util.format with inspect options: `%s` (text), `%d` (a number), `%i` (an integer), `%f` (a float), `%j`
--- (JSON), `%o` / `%O` (inspected), `%c` (CSS, dropped), `%%`. The arguments left over are appended, separated by
--- spaces: strings as they are, everything else inspected.
function M.formatWithOptions(options, ...)
    options = options or {}
    local args = table.pack(...)
    local first = args[1]
    local out, used = {}, 1
    if type(first) == "string" and args.n > 1 then
        local text = string.gsub(first, "%%([%%sdifjoOc])", function(spec)
            if spec == "%" then return "%" end
            if used >= args.n then return "%" .. spec end
            used = used + 1
            local value = args[used]
            if spec == "s" then return asString(value, options) end
            if spec == "d" then
                local n = tonumber(value)
                return n == nil and "nan" or number(n)
            end
            if spec == "i" then return toInteger(value) end
            if spec == "f" then
                local n = tonumber(value)
                return n == nil and "nan" or number(n)
            end
            if spec == "j" then
                local ok, text = pcall(json, value, {})
                if not ok then return "[Circular]" end
                return text or "undefined"
            end
            if spec == "o" then return M.inspect(value, { depth = 4, breakLength = options.breakLength }) end
            if spec == "O" then return M.inspect(value, options) end
            return ""
        end)
        out[1] = text
    elseif args.n >= 1 then
        out[1] = plain(first, options)
    end
    for i = used + 1, args.n do out[#out + 1] = plain(args[i], options) end
    return table.concat(out, " ")
end

--- Node's util.format.
function M.format(...)
    return M.formatWithOptions(nil, ...)
end

--- The text without its escape sequences (CSI and OSC).
function M.stripVTControlCharacters(text)
    text = string.gsub(text, "\27%[[%d;?]*[ -/]*[@-~]", "")
    text = string.gsub(text, "\27%][^\7\27]*\7", "")
    text = string.gsub(text, "\27%][^\7\27]*\27\\", "")
    return text
end

return M
