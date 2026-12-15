-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- util in Lua (20.L, L2c, L7): the subset of Node's util (Q21); values in Lua's syntax (the user's decision for L2b).
-- Lua has no console (JS-specific; it prints with print / io.write). Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local util = require("util")

eq(console, nil, "no console in Lua")

-- Values as Lua writes them.
eq(util.inspect({ 1, 2, 3 }), "{ 1, 2, 3 }")
eq(util.inspect({ a = 1, b = "x" }), '{ a = 1, b = "x" }')
eq(util.inspect({ 1, 2, n = 2 }), "{ 1, 2, n = 2 }")
eq(util.inspect({ ["a b"] = true, [5] = false, ["end"] = 1 }), '{ [5] = false, ["a b"] = true, ["end"] = 1 }')
eq(util.inspect({}), "{}")
eq(util.inspect("a\n\"b\""), '"a\\n\\"b\\""')
eq(util.inspect(print), "<function>")
eq(util.inspect(1.5), "1.5")
eq(util.inspect(3), "3")
eq(util.inspect(0 / 0), "nan")
local cyclic = { name = "c" }
cyclic.self = cyclic
eq(util.inspect(cyclic), '{ name = "c", self = <cycle> }')
eq(util.inspect({ a = { b = { c = { d = 1 } } } }), "{ a = { b = { c = {...} } } }")
-- Four levels of tables: compact (3, as Node's default) keeps the innermost three on one line.
eq(util.inspect({ a = { b = { c = { d = 1 } } } }, { depth = math.huge }), "{\n  a = { b = { c = { d = 1 } } }\n}")
eq(util.inspect(setmetatable({}, { __tostring = function() return "custom" end })), "custom")
local long = {}
for i = 1, 30 do long[i] = "item" .. i end
ok(string.find(util.inspect(long), "^{\n  \"item1\",\n"), "long tables break over lines")

eq(util.format, nil, "Lua formats with string.format (L7)")
eq(util.callbackify, nil, "no callbacks in Lua (L7)")
eq(util.deprecate, nil)
eq(util.debuglog, nil)
eq(util.stripVTControlCharacters("\27[31mred\27[0m"), "red")

-- A Console over captured streams.
local out, err = {}, {}
local function capture(into) return { write = function(_, text) into[#into + 1] = text end } end

-- The options of inspect: inspect.lua's and Node's extras
eq(util.inspect({ a = { b = 1 } }, { depth = 0 }), "{ a = {...} }")
eq(util.inspect(long, { newline = " ", indent = "" }), "{ " .. string.sub(util.inspect(long, { breakLength = math.huge }), 3),
    "newline and indent as inspect.lua's")
ok(string.find(util.inspect(long, { indent = "\t" }), "^{\n\t\"item1\",\n\t"), "indent")
local seenPaths = {}
eq(util.inspect({ keep = 1, drop = 2, inner = { secret = "x", n = 3 } }, { process = function(item, path)
    seenPaths[#seenPaths + 1] = table.concat(path, ".")
    if path[#path] == "drop" or path[#path] == "secret" then return nil end
    if type(item) == "number" then return item * 10 end
    return item
end }), "{ inner = { n = 30 }, keep = 10 }", "process changes and removes items")
ok(seenPaths[1] == "", "process sees the root first")
local untouched = { 1 }
util.inspect(untouched, { process = function(item) if type(item) == "number" then return 2 end return item end })
eq(untouched, { 1 }, "process works on a copy")
throws(util.inspect, "ERR_INVALID_ARG_TYPE", {}, { process = 5 })
throws(util.inspect, "ERR_INVALID_ARG_TYPE", {}, { newline = 5 })
eq(util.inspect({ 1, "x" }, { colors = true }), "{ \27[33m1\27[39m, \27[32m\"x\"\27[39m }")
eq(util.stripVTControlCharacters(util.inspect({ true, print }, { colors = true })), "{ true, <function> }")
eq(util.inspect({ 1, 2, 3 }, { maxArrayLength = 2 }), "{ 1, 2, ... 1 more item }")
eq(util.inspect("abcdef", { maxStringLength = 2 }), '"ab"... 4 more characters')
local nested = { a = { b = { c = { d = 1 } } } }
eq(util.inspect(nested, { depth = math.huge, compact = true }), "{ a = { b = { c = { d = 1 } } } }", "compact true")
eq(util.inspect({ x = 1 }, { compact = false }), "{\n  x = 1\n}", "compact false")
eq(util.inspect(nested, { depth = math.huge, compact = 1 }), "{\n  a = {\n    b = {\n      c = { d = 1 }\n    }\n  }\n}",
    "compact 1")
eq(util.inspect({ 1, 2 }, { compact = 1 }), "{ 1, 2 }", "a table of plain values is one level")
throws(util.inspect, "ERR_INVALID_ARG_TYPE", {}, { compact = "yes" })
local custom = setmetatable({ n = 1 }, { __tostring = function() return "custom" end })
eq(util.inspect(custom, { customInspect = false }), "{ n = 1 }", "customInspect false shows the entries")
eq(util.inspect({ custom }), "{ custom }")

-- styleText
eq(util.styleText("red", "error"), "\27[31merror\27[39m")
eq(util.styleText({ "bold", "green" }, "ok"), "\27[1m\27[32mok\27[39m\27[22m")
throws(util.styleText, "ERR_INVALID_ARG_VALUE", "nope", "x")
throws(util.styleText, "ERR_INVALID_ARG_TYPE", "red", 5)

-- isDeepStrictEqual
eq(util.isDeepStrictEqual({ 1, { a = 2 } }, { 1, { a = 2 } }), true)
eq(util.isDeepStrictEqual({ 1, 2 }, { 1, 2, 3 }), false)
eq(util.isDeepStrictEqual({ a = 1 }, { a = "1" }), false)
eq(util.isDeepStrictEqual(0 / 0, 0 / 0), true)
eq(util.isDeepStrictEqual(setmetatable({}, {}), {}), false)
local a, b = { n = 1 }, { n = 1 }
a.self, b.self = a, b
eq(util.isDeepStrictEqual(a, b), true, "cycles")

-- deepcopy (Lua's form of structuredClone, after vim.deepcopy)
do
    local json = require("json")
    local mt = { __index = { kind = "point" } }
    local shared = { 1, 2 }
    local original = setmetatable({ x = 1, list = shared, again = shared, nested = { deep = { "y" } },
        fn = print, null = json.null, empty = json.empty_array }, mt)
    original.self = original
    local key = { "key" }
    original[key] = "value"
    local copy = util.deepcopy(original)
    ok(copy ~= original and copy.nested ~= original.nested and copy.nested.deep ~= original.nested.deep, "tables copied")
    eq(util.isDeepStrictEqual(copy.nested, original.nested), true)
    eq(getmetatable(copy), mt, "metatable kept")
    eq(copy.kind, "point")
    eq(copy.self, copy, "cycle kept")
    ok(copy.list == copy.again and copy.list ~= shared, "a shared table is copied once")
    eq(copy.fn, print, "functions kept")
    eq(copy.null, json.null, "json.null stays itself")
    eq(copy.empty, json.empty_array)
    local copiedKey
    for k, v in pairs(copy) do if type(k) == "table" then copiedKey = k; eq(v, "value") end end
    ok(copiedKey ~= nil and copiedKey ~= key and copiedKey[1] == "key", "table keys copied")
    eq(util.deepcopy(5), 5)
    eq(util.deepcopy("s"), "s")
    eq(util.deepcopy(nil), nil)
end

-- parseEnv
eq(util.parseEnv('A=1\n# comment\nexport B = "two\\nlines" # c\nC=\'x y\'\nD=\nE=e # tail\nF="multi\nline"\n'),
    { A = "1", B = "two\nlines", C = "x y", D = "", E = "e", F = "multi\nline" })
eq(util.parseEnv("G='open\nH=2"), { G = "'open", H = "2" })

-- system errors
eq(util.getSystemErrorName(-2), "ENOENT")
eq(util.getSystemErrorMessage(-13), "permission denied")
eq(util.getSystemErrorMap()[-17], { "EEXIST", "file already exists" })
eq(util.getSystemErrorName(-9999), "Unknown system error -9999")
throws(util.getSystemErrorName, "ERR_OUT_OF_RANGE", 2)
throws(util.getSystemErrorName, "ERR_INVALID_ARG_TYPE", "x")

-- parseArgs (Node's examples)
local parsed = util.parseArgs({
    args = { "-f", "--bar", "b", "pos" },
    options = { foo = { type = "boolean", short = "f" }, bar = { type = "string" } },
    allowPositionals = true,
})
eq(parsed.values, { foo = true, bar = "b" })
eq(parsed.positionals, { "pos" })
parsed = util.parseArgs({
    args = { "-abfval", "-n", "1", "-n", "2", "--", "-x" },
    options = { a = { type = "boolean", short = "a" }, b = { type = "boolean", short = "b" },
        f = { type = "string", short = "f" }, n = { type = "string", short = "n", multiple = true },
        d = { type = "string", default = "dv" } },
    allowPositionals = true,
})
eq(parsed.values, { a = true, b = true, f = "val", n = { "1", "2" }, d = "dv" })
eq(parsed.positionals, { "-x" })
throws(util.parseArgs, "ERR_PARSE_ARGS_UNKNOWN_OPTION", { args = { "--nope" }, options = {} })
throws(util.parseArgs, "ERR_PARSE_ARGS_UNEXPECTED_POSITIONAL", { args = { "x" }, options = {} })
throws(util.parseArgs, "ERR_PARSE_ARGS_INVALID_OPTION_VALUE", { args = { "--s" }, options = { s = { type = "string" } } })
throws(util.parseArgs, "ERR_PARSE_ARGS_INVALID_OPTION_VALUE",
    { args = { "--b=1" }, options = { b = { type = "boolean" } } })
throws(util.parseArgs, "ERR_INVALID_ARG_VALUE", { args = {}, options = { x = { type = "number" } } })
eq(util.parseArgs({ args = { "--no-color" }, options = { color = { type = "boolean" } }, allowNegative = true }).values,
    { color = false })
eq(util.parseArgs({ args = { "--x=1", "-y" }, strict = false }).values, { x = "1", y = true })
eq(util.parseArgs({ args = { "-f", "v", "--", "p" }, options = { f = { type = "string", short = "f" } }, tokens = true,
    allowPositionals = true }).tokens, {
    { kind = "option", name = "f", rawName = "-f", index = 1, value = "v", inlineValue = false },
    { kind = "option-terminator", index = 3 },
    { kind = "positional", index = 4, value = "p" },
})
eq(util.parseArgs({ strict = false }).positionals, {}, "the program's own arguments by default")
ok(not pcall(util.parseArgs, 5))
