-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- color (20.L L6f): the twin of the color part of src/test/ts/stdio/color.ts, in Lua's form.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local color = require("color")

local sky = color.new(135, 206, 235)
eq({ sky.r, sky.g, sky.b, sky.a }, { 135, 206, 235, 1 })
eq(tostring(sky), "#87ceeb")
eq(sky:toHex(), "#87ceeb")
eq(sky:toNumber(), 0x87ceeb)
ok(color.isColor(sky))
ok(not color.isColor({ r = 1, g = 2, b = 3 }))
eq(tostring(color.new(255, 0, 0, 0.5)), "#ff000080", "alpha when not opaque")

-- from
ok(color.from("#87ceeb") == sky, "== compares the channels")
eq(tostring(color.from("#f80")), "#ff8800")
eq(color.from("#ff880080").a, 128 / 255)
eq(tostring(color.from("#f808")), "#ff880088")
eq(tostring(color.from(0x87ceeb)), "#87ceeb")
eq(tostring(color.from({ r = 1, g = 2, b = 3 })), "#010203")
eq(color.from({ 1, 2, 3, 0.25 }).a, 0.25)
ok(rawequal(color.from(sky), sky), "a colour as it is")
local none, err = color.from("#ff00f")
eq(none, nil)
eq(err.code, "ERR_INVALID_ARG_VALUE")
eq(select(2, color.from("red")).code, "ERR_INVALID_ARG_VALUE")
throws(color.from, "ERR_INVALID_ARG_TYPE", true)
throws(color.from, "ERR_OUT_OF_RANGE", 0x1000000)
throws(color.from, "ERR_OUT_OF_RANGE", { r = 256, g = 0, b = 0 })

-- new checks its channels
throws(color.new, "ERR_OUT_OF_RANGE", 256, 0, 0)
throws(color.new, "ERR_OUT_OF_RANGE", 1.5, 0, 0)
throws(color.new, "ERR_OUT_OF_RANGE", 0, 0, 0, 2)
throws(color.new, "ERR_INVALID_ARG_TYPE", "1", 0, 0)

-- methods
eq(tostring(sky:darken(0.5)), "#446776")
eq(tostring(sky:lighten(1)), "#ffffff")
eq(tostring(sky:darken(1)), "#000000")
eq(sky:withAlpha(0.5).a, 0.5)
eq(sky.a, 1, "methods give new colours")
throws(function() sky:lighten(2) end, "ERR_OUT_OF_RANGE")
eq(tostring(color.new(100, 0, 0) + color.new(0, 0, 200)), "#6400c8", "two opaque colours add up")
eq(tostring(color.new(200, 0, 0):add(color.new(200, 0, 0))), "#ff0000", "at most 255")
eq(tostring(sky + color.new(0, 0, 0, 0)), "#87ceeb", "a transparent colour changes nothing")
eq(tostring(color.new(0, 0, 0, 0) + color.new(0, 0, 0, 0)), "#00000000")
ok(sky:equals(color.from("#87ceeb")))
ok(not sky:equals(sky:withAlpha(0.5)))
throws(function() sky:equals({ r = 135, g = 206, b = 235 }) end, "ERR_INVALID_ARG_TYPE")

-- dyes
eq(color.dye.white, 0)
eq(color.dye.lightBlue, 3)
eq(color.dye.grey, color.dye.gray)
eq(color.dye.black, 15)
ok(not pcall(function() return color.dye.teal end), "an unknown dye is an error")
ok(not pcall(function() color.dye.white = 1 end), "read-only")
local count = 0
for _ in pairs(color.dye) do count = count + 1 end
eq(count, 18, "pairs lists the dyes, both spellings")
