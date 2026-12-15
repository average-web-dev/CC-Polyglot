-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `inspect` in Lua (internal/util/inspect.ts in Lua's words, with inspect.lua's options since L7): values are shown as
--- Lua writes them, `{ 1, 2, 3 }`, `{ a = 1, b = "x" }`, `<function>`, `<cycle>` (the user's decision for 20.L, L2b).

local M = {}

local DEFAULT_DEPTH = 2
local DEFAULT_COMPACT = 3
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

--- A table as text, and its height when its entries are written out: how many levels of such tables it holds (0 for
--- none), which `compact` compares.
local function inspectTable(value, depth, options, seen, level)
    local meta = getmetatable(value)
    if options.customInspect and type(meta) == "table" and rawget(meta, "__tostring") ~= nil then
        local ok, text = pcall(tostring, value)
        if ok and type(text) == "string" then return text end
    end
    if seen[value] then return stylize(options, "<cycle>", "special") end
    if next(value) == nil then return "{}" end
    if options.depth ~= nil and depth > options.depth then return stylize(options, "{...}", "special") end

    seen[value] = true
    local parts = {}
    local height = 0
    local function add(prefix, item)
        local text, itemHeight = inspectValue(item, depth + 1, options, seen, level + 1)
        if itemHeight ~= nil then height = math.max(height, itemHeight + 1) end
        parts[#parts + 1] = prefix .. text
    end
    local n, isList = listLength(value)
    local shownItems = math.min(n, options.maxArrayLength)
    for i = 1, shownItems do add("", rawget(value, i)) end
    if shownItems < n then parts[#parts + 1] = "... " .. plural(n - shownItems, "item") end
    if not isList then
        local keys = {}
        for key in pairs(value) do
            if not (type(key) == "number" and key >= 1 and key <= n and key % 1 == 0) then keys[#keys + 1] = key end
        end
        table.sort(keys, keyOrder)
        for _, key in ipairs(keys) do
            local shown = isIdentifier(key) and key
                or "[" .. (inspectValue(key, depth + 1, options, seen, level + 1)) .. "]"
            add(shown .. " = ", rawget(value, key))
        end
    end
    seen[value] = nil

    -- compact as Node's: true = one line whenever it fits, false = never, n = only when it holds fewer than n levels
    -- of tables written out.
    local compact = options.compact
    if compact == true or (compact ~= false and height < compact) then
        local line = "{ " .. table.concat(parts, ", ") .. " }"
        local width = #(options.colors and M.stripVTControlCharacters(line) or line) + #options.indent * level
        if width <= options.breakLength and not string.find(line, "\n", 1, true) then return line, height end
    end
    local newline = options.newline
    local inner = newline .. string.rep(options.indent, level + 1)
    return "{" .. inner .. table.concat(parts, "," .. inner) .. newline .. string.rep(options.indent, level) .. "}",
        height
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

--- inspect.lua's `process`: `fn(item, path)` for every value (the root's path is `{}`), whose result is shown instead;
--- nil leaves a table entry out. Works on copies (metatables kept), so the value itself is unchanged.
local function applyProcess(value, fn, path, copies)
    value = fn(value, path)
    if type(value) ~= "table" then return value end
    if copies[value] ~= nil then return copies[value] end
    local copy = {}
    copies[value] = copy
    for key, item in pairs(value) do
        local childPath = { table.unpack(path, 1, #path) }
        childPath[#childPath + 1] = key
        local result = applyProcess(item, fn, childPath, copies)
        if result ~= nil then copy[key] = result end
    end
    return setmetatable(copy, getmetatable(value))
end

--- A value as Lua writes it. `options` (inspect.lua's, and Node's extras): `depth` (levels of nested tables shown,
--- default 2; `math.huge` for all), `newline` and `indent` (what a table written over several lines puts between its
--- entries, default "\n" and two spaces), `process(item, path)` (see applyProcess), `breakLength` (a table longer than
--- this is written over several lines, default 80), `compact` (as Node's: `true` writes a table on one line whenever it
--- fits, `false` never, a number only when it holds fewer than that many levels of tables written out; default 3),
--- `customInspect` (a table's `__tostring` is shown instead of its entries, default true), `colors` (ANSI colours as
--- Node's inspect.styles, default false), `maxArrayLength` (list entries shown, default 100), `maxStringLength`
--- (characters of a string shown, default 10000).
function M.inspect(value, options)
    local errors = require("internal/errors")
    if options ~= nil and type(options) ~= "table" then
        errors.raise(errors.invalidArgType("options", "table", options, 2))
    end
    options = options or {}
    local resolved = {
        depth = options.depth == nil and DEFAULT_DEPTH or options.depth,
        newline = options.newline or "\n",
        indent = options.indent or INDENT,
        breakLength = options.breakLength or BREAK_LENGTH,
        colors = options.colors == true,
        compact = options.compact == nil and DEFAULT_COMPACT or options.compact,
        customInspect = options.customInspect ~= false,
        maxArrayLength = math.max(0, options.maxArrayLength or MAX_ARRAY_LENGTH),
        maxStringLength = math.max(0, options.maxStringLength or MAX_STRING_LENGTH),
    }
    for _, key in ipairs({ "newline", "indent" }) do
        if type(resolved[key]) ~= "string" then
            errors.raise(errors.invalidArgType("options." .. key, "string", options[key], 2))
        end
    end
    if type(resolved.compact) ~= "boolean" and type(resolved.compact) ~= "number" then
        errors.raise(errors.invalidArgType("options.compact", "boolean or number", options.compact, 2))
    end
    if resolved.depth == math.huge then resolved.depth = nil end
    if options.process ~= nil then
        if type(options.process) ~= "function" then
            errors.raise(errors.invalidArgType("options.process", "function", options.process, 2))
        end
        value = applyProcess(value, options.process, {}, {})
    end
    return (inspectValue(value, 0, resolved, {}, 0))
end

--- The text without its escape sequences (CSI and OSC).
function M.stripVTControlCharacters(text)
    text = string.gsub(text, "\27%[[%d;?]*[ -/]*[@-~]", "")
    text = string.gsub(text, "\27%][^\7\27]*\7", "")
    text = string.gsub(text, "\27%][^\7\27]*\27\\", "")
    return text
end

return M
