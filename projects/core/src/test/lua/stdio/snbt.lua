-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- snbt (20.L L6g): the twin of src/test/ts/stdio/snbt.ts in Lua's form (decode / encode, after lua-cjson).

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local snbt = require("snbt")
local json = require("json")

local function decoded(text) return json.encode(snbt.decode(text)) end

-- numbers: the suffix is the type; every one comes back as a number
eq(snbt.decode("1b"), 1)
eq(snbt.decode("-3S"), -3, "suffixes in either case")
eq(snbt.decode("42"), 42)
eq(snbt.decode("+7"), 7)
eq(snbt.decode("9000000000L"), 9000000000)
eq(snbt.decode("1.5f"), 1.5)
eq(snbt.decode("0.1f"), 0.10000000149011612, "a float is rounded to 32 bits")
eq(snbt.decode("0.1"), 0.1, "a decimal point makes a double")
eq(snbt.decode("2d"), 2)
eq(snbt.decode("1.e2"), 100)
eq(snbt.decode(".5e-1D"), 0.05)
eq(snbt.decode("true"), 1, "true and false are bytes")
eq(snbt.decode("FALSE"), 0)
eq(snbt.decode("1e999d"), math.huge, "too large for a double")
eq(snbt.decode("128b"), "128b", "out of range: a string")
eq(snbt.decode("2147483648"), "2147483648")
eq(snbt.decode("007"), "007", "no leading zeros")
eq(snbt.decode("1e5"), "1e5", "an exponent needs a decimal point or a suffix")

-- strings
eq(snbt.decode('"a b"'), "a b")
eq(snbt.decode("'say \"hi\"'"), 'say "hi"')
eq(snbt.decode('"back\\\\slash \\"q\\""'), 'back\\slash "q"')
eq(snbt.decode('"größe"'), "größe", "UTF-8 as it is")

-- compounds, lists, arrays
local item = snbt.decode('{id:"minecraft:stone", Count: 3b, tag:{Damage:0}}')
eq(item.id, "minecraft:stone")
eq(item.Count, 3)
eq(item.tag.Damage, 0)
eq(decoded(' { "a key" : 1 , } '), '{"a key":1}', "quoted keys, whitespace and a trailing comma")
eq(decoded("{}"), "{}")
eq(decoded("[1, 2, 3]"), "[1,2,3]")
eq(decoded("[]"), "[]", "an empty list stays a list")
ok(getmetatable(snbt.decode("[1]")) == json.array_mt, "lists carry json.array_mt")
eq(decoded("[[1],[\"x\"]]"), '[[1],["x"]]')
eq(decoded("[B; 1b, -2b]"), "[1,-2]")
eq(decoded("[I;]"), "[]")
eq(decoded("[L; 1L, 2L]"), "[1,2]")

-- what Minecraft rejects: positions are bytes from 1
local err = throws(snbt.decode, "ERR_SNBT_SYNTAX", "[1, 2b]")
eq(err.message, "Can't insert byte into a list of int at position 5")
eq(err.position, 5)
eq(err.name, "SyntaxError")
eq(throws(snbt.decode, "ERR_SNBT_SYNTAX", "[B; 1, 2]").message, "Can't insert int into byte_array at position 5")
eq(throws(snbt.decode, "ERR_SNBT_SYNTAX", "[X; 1]").message, "Invalid array type 'X' at position 2")
eq(throws(snbt.decode, "ERR_SNBT_SYNTAX", "{a:1} x").message, "Unexpected trailing data at position 7")
eq(throws(snbt.decode, "ERR_SNBT_SYNTAX", '"\\n"').message, "Invalid escape sequence at position 3")
eq(throws(snbt.decode, "ERR_SNBT_SYNTAX", "").message, "Expected value at position 1")
eq(throws(snbt.decode, "ERR_SNBT_SYNTAX", '"ä" x').position, 6, "a byte offset, after the two bytes of ä")
throws(snbt.decode, "ERR_SNBT_SYNTAX", string.rep("[", 600))
throws(snbt.decode, "ERR_INVALID_ARG_TYPE", 42)

-- encode: what Minecraft reads back
eq(snbt.encode({ id = "minecraft:stone", Count = 3, tag = { ["display name"] = "x" } }),
    '{Count:3,id:"minecraft:stone",tag:{"display name":"x"}}', "keys sorted")
eq(snbt.encode('say "hi"'), "'say \"hi\"'", "the other quote when the text starts with a double quote")
eq(snbt.encode("it's"), '"it\'s"')
eq(snbt.encode("a\\b"), '"a\\\\b"')
eq(snbt.encode(true), "1b")
eq(snbt.encode(1.5), "1.5d")
eq(snbt.encode(0.1), "0.1d")
eq(snbt.encode(2 ^ 40), "1099511627776L")
eq(snbt.encode({ 1, 2.5 }), "[1d,2.5d]", "a list holds one number type")
eq(snbt.encode({ 1, 2 ^ 40 }), "[1L,1099511627776L]")
eq(snbt.encode({}), "{}", "an empty table is a compound")
eq(snbt.encode(json.empty_array), "[]")
eq(snbt.encode(setmetatable({}, json.array_mt)), "[]")
eq(snbt.encode(snbt.byteArray({ 1, 255 })), "[B;1b,-1b]")
eq(snbt.encode(snbt.intArray({ 7 })), "[I;7]")
eq(snbt.encode(snbt.longArray({ 3 })), "[L;3L]")
throws(snbt.byteArray, "ERR_OUT_OF_RANGE", { 256 })
throws(snbt.encode, "ERR_SNBT_ENCODE", nil)
throws(snbt.encode, "ERR_SNBT_ENCODE", json.null)
throws(snbt.encode, "ERR_SNBT_ENCODE", { "a", 1 })
throws(snbt.encode, "ERR_SNBT_ENCODE", 0 / 0)
throws(snbt.encode, "ERR_SNBT_ENCODE", { [1] = 1, [3] = 3 })
local cycle = {}
cycle.self = cycle
throws(snbt.encode, "ERR_SNBT_ENCODE", cycle)

-- round trips
for _, text in ipairs({ '{a:1,b:[1d,2.5d],c:"x y",d:{e:[1]}}', "[[1,2],[3]]", "{\"a b\":'q\"'}" }) do
    eq(snbt.encode(snbt.decode(text)), text, "round trip: " .. text)
end
