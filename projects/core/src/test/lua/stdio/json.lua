-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- Lua's json: the mapping between JSON and tables (the grammar is JsonTest's).

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local json = require("json")

-- Decoding: objects are tables, arrays tables with array_mt, null json.null.
local value = json.decode('{"name":"chest","slots":[1,2.5,-3e2],"open":false,"lid":null,"tags":[]}')
eq(value.name, "chest")
eq(value.slots[1], 1)
eq(value.slots[2], 2.5)
eq(value.slots[3], -300)
eq(#value.slots, 3)
eq(value.open, false)
ok(rawequal(value.lid, json.null), "null is json.null, never nil")
eq(getmetatable(value.slots), json.array_mt)
eq(getmetatable(value.tags), json.array_mt)
eq(getmetatable(value), nil, "objects are plain tables")
local nulls = json.decode("[null, 1, null]")
eq(#nulls, 3, "nulls keep an array's length")
ok(rawequal(nulls[3], json.null))
eq(json.decode('"caf\\u00e9 \\ud83d\\ude00"'), "café 😀", "escapes become UTF-8")
eq(json.decode(" 42 "), 42)
eq(json.decode('{"1":"a"}')["1"], "a", "keys stay strings")
eq(json.decode('{"a":1,"a":2}').a, 2, "the last duplicate wins")
eq(tostring(json.null), "json.null")

-- Encoding: keys sorted, numbers as JavaScript writes them.
eq(json.encode({ b = 1, a = { 1, 2, 3 }, c = "x" }), '{"a":[1,2,3],"b":1,"c":"x"}')
eq(json.encode({ 1.5, 1e21, 0.1, -0.0, 2 ^ 53 }), "[1.5,1e+21,0.1,0,9007199254740992]")
eq(json.encode({}), "{}", "an empty table is an object")
eq(json.encode(json.empty_array), "[]")
eq(json.encode(setmetatable({}, json.array_mt)), "[]")
eq(json.encode({ a = json.null, b = json.empty_array }), '{"a":null,"b":[]}')
eq(json.encode({ [1] = "a", [3] = "c", x = true }), '{"1":"a","3":"c","x":true}', "number keys become strings")
eq(json.encode('say "hi"\n\1'), '"say \\"hi\\"\\n\\u0001"')
eq(json.encode("café"), '"café"', "UTF-8 is written as it is")
eq(json.encode(true), "true")
eq(json.encode(nil), "null")

-- Round trips keep arrays, empty ones included.
local text = '{"a":[],"b":{},"c":[null,{"d":[[]]}]}'
eq(json.encode(json.decode(text)), text)

-- Indent: JSON.stringify's space.
eq(json.encode({ a = { 1, 2 }, b = {} }, { indent = 2 }), '{\n  "a": [\n    1,\n    2\n  ],\n  "b": {}\n}')
eq(json.encode({ 1 }, { indent = "\t" }), "[\n\t1\n]")
eq(json.encode({ 1 }, { indent = 0 }), "[1]")

-- Errors: SyntaxError with the position from 1; the encoder's as TypeErrors.
local bad = throws(json.decode, "ERR_JSON_PARSE", '{"a": 1,}')
eq(bad.name, "SyntaxError")
eq(bad.position, 9)
eq(bad.line, 1)
eq(bad.column, 9)
ok(bad.message:find("at position 9", 1, true), bad.message)
local lines = throws(json.decode, "ERR_JSON_PARSE", '[\n  1,\n  x]')
eq({ lines.position, lines.line, lines.column }, { 10, 3, 3 })
throws(json.decode, "ERR_JSON_PARSE", "")
throws(json.decode, "ERR_JSON_PARSE", "[1] 2")
throws(json.decode, "ERR_JSON_PARSE", "// no comments\n1")
throws(json.decode, "ERR_JSON_PARSE", '"\255"')
throws(json.decode, "ERR_INVALID_ARG_TYPE", 1)

local cycle = {}
cycle.self = cycle
local circular = throws(json.encode, "ERR_JSON_CYCLE", cycle)
eq(circular.name, "TypeError")
local shared = { 1 }
eq(json.encode({ shared, shared }), "[[1],[1]]", "a table twice is no cycle")
throws(json.encode, "ERR_JSON_ENCODE", { 1, nil, 3 })
throws(json.encode, "ERR_JSON_ENCODE", 0 / 0)
throws(json.encode, "ERR_JSON_ENCODE", math.huge)
throws(json.encode, "ERR_JSON_ENCODE", print)
throws(json.encode, "ERR_JSON_ENCODE", { [true] = 1 })
throws(json.encode, "ERR_JSON_ENCODE", "\255")
local deep = {}
for _ = 1, 200 do deep = { deep } end
throws(json.encode, "ERR_JSON_ENCODE", deep)
throws(json.encode, "ERR_INVALID_ARG_TYPE", {}, { indent = true })

-- The sentinels cannot change.
throws(function() json.null.x = 1 end)
throws(function() json.empty_array[1] = 1 end)
