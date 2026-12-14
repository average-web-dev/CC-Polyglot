-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- util in Lua (20.L, L2c): the subset of Node's util (Q21); values in Lua's syntax (the user's decision for L2b).
-- Lua has no console (JS-specific; it prints with print / io.write). Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local util = require("util")
local async = require("internal/async")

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
eq(util.inspect({ a = { b = { c = { d = 1 } } } }, { depth = math.huge }), "{ a = { b = { c = { d = 1 } } } }")
eq(util.inspect(setmetatable({}, { __tostring = function() return "custom" end })), "custom")
local long = {}
for i = 1, 30 do long[i] = "item" .. i end
ok(string.find(util.inspect(long), "^{\n  \"item1\",\n"), "long tables break over lines")

-- format: Node's placeholders, the rest appended.
eq(util.format("%s=%d", "a", 5), "a=5")
eq(util.format("%s", { a = { b = 1 } }), "{ a = {...} }")
eq(util.format("%i %f %d", 3.7, "2.5", "x"), "3 2.5 nan")
eq(util.format("%j", { a = { 1, 2 }, b = "x" }), '{"a":[1,2],"b":"x"}')
eq(util.format("%o and %O", { 1 }, { 2 }), "{ 1 } and { 2 }")
eq(util.format("100%% %c", "color: red"), "100% ")
eq(util.format("%s %s", "only"), "only %s")
eq(util.format("a", "b", 1, { 2 }), "a b 1 { 2 }")
eq(util.format(1, "b"), "1 b")
eq(util.format("%%"), "%%")
eq(util.stripVTControlCharacters("\27[31mred\27[0m"), "red")

-- A Console over captured streams.
local out, err = {}, {}
local function capture(into) return { write = function(_, text) into[#into + 1] = text end } end

-- formatWithOptions and the options of inspect
eq(util.format("%s and %j", { 1 }, { a = true }), '{ 1 } and {"a":true}')
eq(util.formatWithOptions({ depth = 0 }, "%O", { a = { b = 1 } }), "{ a = {...} }")
eq(util.inspect({ 1, "x" }, { colors = true }), "{ \27[33m1\27[39m, \27[32m\"x\"\27[39m }")
eq(util.stripVTControlCharacters(util.inspect({ true, print }, { colors = true })), "{ true, <function> }")
eq(util.inspect({ 1, 2, 3 }, { maxArrayLength = 2 }), "{ 1, 2, ... 1 more item }")
eq(util.inspect("abcdef", { maxStringLength = 2 }), '"ab"... 4 more characters')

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

-- callbackify: awaitable again through async.await
local doubled = util.callbackify(function(x)
    async.sleep(1)
    return x * 2, "more"
end)
local err, value, more = async.await(doubled, 4)
eq({ err, value, more }, { nil, 8, "more" })
err = async.await(util.callbackify(function() error({ code = "E_X" }, 0) end))
eq(err.code, "E_X")
err = async.await(util.callbackify(function() error(false, 0) end))
eq({ err.code, err.reason }, { "ERR_FALSY_VALUE_REJECTION", false })
throws(util.callbackify(function() end), "ERR_INVALID_ARG_TYPE", 1, 2)

-- deprecate / debuglog, written to stderr
local written = {}
local realWrite = process.stderr.write
process.stderr.write = function(_, text) written[#written + 1] = text end
local old = util.deprecate(function(n) return n * 2 end, "old() is deprecated", "DEP_X")
eq(old(2), 4)
eq(old(3), 6)
util.deprecate(function() return 1 end, "other", "DEP_X")()
process.env.NODE_DEBUG = "cmd*"
local log = util.debuglog("cmdtest")
eq(log.enabled, true)
log("value %d", 5)
eq(util.debuglog("other").enabled, false)
eq(util.debug, util.debuglog)
process.stderr.write = realWrite
process.env.NODE_DEBUG = nil
eq(written, { "[DEP_X] DeprecationWarning: old() is deprecated\n", "CMDTEST " .. process.pid .. ": value 5\n" })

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
