-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- console in Lua (20.L, L2b): Console over captured streams, format with Node's placeholders, values in Lua's
-- syntax. Run by StdioLuaLibraryTest.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local inspect = require("internal/inspect")

eq(require("console"), console, "the global is the module")
eq(type(console.Console), "table")

-- Values as Lua writes them.
eq(inspect.inspect({ 1, 2, 3 }), "{ 1, 2, 3 }")
eq(inspect.inspect({ a = 1, b = "x" }), '{ a = 1, b = "x" }')
eq(inspect.inspect({ 1, 2, n = 2 }), "{ 1, 2, n = 2 }")
eq(inspect.inspect({ ["a b"] = true, [5] = false, ["end"] = 1 }), '{ [5] = false, ["a b"] = true, ["end"] = 1 }')
eq(inspect.inspect({}), "{}")
eq(inspect.inspect("a\n\"b\""), '"a\\n\\"b\\""')
eq(inspect.inspect(print), "<function>")
eq(inspect.inspect(1.5), "1.5")
eq(inspect.inspect(3), "3")
eq(inspect.inspect(0 / 0), "nan")
local cyclic = { name = "c" }
cyclic.self = cyclic
eq(inspect.inspect(cyclic), '{ name = "c", self = <cycle> }')
eq(inspect.inspect({ a = { b = { c = { d = 1 } } } }), "{ a = { b = { c = {...} } } }")
eq(inspect.inspect({ a = { b = { c = { d = 1 } } } }, { depth = math.huge }), "{ a = { b = { c = { d = 1 } } } }")
eq(inspect.inspect(setmetatable({}, { __tostring = function() return "custom" end })), "custom")
local long = {}
for i = 1, 30 do long[i] = "item" .. i end
ok(string.find(inspect.inspect(long), "^{\n  \"item1\",\n"), "long tables break over lines")

-- format: Node's placeholders, the rest appended.
eq(inspect.format("%s=%d", "a", 5), "a=5")
eq(inspect.format("%s", { a = { b = 1 } }), "{ a = {...} }")
eq(inspect.format("%i %f %d", 3.7, "2.5", "x"), "3 2.5 nan")
eq(inspect.format("%j", { a = { 1, 2 }, b = "x" }), '{"a":[1,2],"b":"x"}')
eq(inspect.format("%o and %O", { 1 }, { 2 }), "{ 1 } and { 2 }")
eq(inspect.format("100%% %c", "color: red"), "100% ")
eq(inspect.format("%s %s", "only"), "only %s")
eq(inspect.format("a", "b", 1, { 2 }), "a b 1 { 2 }")
eq(inspect.format(1, "b"), "1 b")
eq(inspect.format("%%"), "%%")
eq(inspect.stripVTControlCharacters("\27[31mred\27[0m"), "red")

-- A Console over captured streams.
local out, err = {}, {}
local function capture(into) return { write = function(_, text) into[#into + 1] = text end } end
local c = console.Console.new(capture(out), capture(err))
c.log("hello %s", "world")
c:log("with colon")
c.info({ 1, 2 })
c.error("bad", 1)
c.warn("careful")
eq(out, { "hello world\n", "with colon\n", "{ 1, 2 }\n" })
eq(err, { "bad 1\n", "careful\n" })

local function reset() for i = #out, 1, -1 do out[i] = nil end end
reset()
c = console.Console.new({ stdout = capture(out), groupIndentation = 4 })
c.group("Group")
c.log("inner\nlines")
c.groupEnd()
c.log("outer")
c.count()
c.count()
c.count("x")
c.countReset()
c.count()
c.assert(true, "never")
c.assert(false, "failed %s", "here")
c.dir({ a = { b = { c = { d = 1 } } } }, { depth = 0 })
eq(table.concat(out), "Group\n    inner\n    lines\nouter\ndefault: 1\ndefault: 2\nx: 1\ndefault: 1\n"
    .. "Assertion failed: failed here\n{ a = {...} }\n")

reset()
c.table({ { a = 1, b = "x" }, { a = 2, c = true } })
eq(table.concat(out), table.concat({
    "+---------+---+-----+------+",
    "| (index) | a |  b  |  c   |",
    "+---------+---+-----+------+",
    "|    1    | 1 | \"x\" |      |",
    "|    2    | 2 |     | true |",
    "+---------+---+-----+------+",
}, "\n") .. "\n")
reset()
c.table({ x = 1, y = 2 })
ok(string.find(out[1], "| (index) | Values |", 1, true), out[1])
reset()
c.table(5)
eq(out, { "5\n" })

reset()
c.time("t")
c.timeLog("t", "extra")
c.timeEnd("t")
ok(string.find(out[1], "^t: [%d.]+m?s extra\n$"), out[1])
ok(string.find(out[2], "^t: [%d.]+m?s\n$"), out[2])

reset()
c.trace("here %d", 1)
ok(string.find(out[1], "^Trace: here 1\n    /test.lua:%d+:"), out[1])
ok(not string.find(out[1], "console.lua", 1, true), "the console's own frames are left out")

throws(console.Console.new, "ERR_CONSOLE_WRITABLE_STREAM", 5)
throws(console.Console.new, "ERR_INVALID_ARG_VALUE", { stdout = capture({}), colorMode = "x" })

-- The global console writes to the process's streams.
console.log("to stdout %d", 1)
