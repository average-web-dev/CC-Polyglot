-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

-- geometry (20.L L6f): points and vectors, the twin of src/test/ts/stdio/geometry.ts in Lua's form.

local prelude = require("/prelude")
local eq, ok, throws = prelude.eq, prelude.ok, prelude.throws
local geometry = require("geometry")
local vector, point = geometry.vector, geometry.point

local v = vector(1, 2, 3)
eq({ v.x, v.y, v.z }, { 1, 2, 3 })
eq(tostring(v), "1,2,3")
eq(v:tostring(), "1,2,3")
ok(geometry.isVector(v) and not geometry.isPoint(v))
ok(vector({ x = 1, y = 2, z = 3 }) == v, "from a table with x, y, z")
ok(vector({ 1, 2, 3 }) == v, "from { x, y, z }")
ok(rawequal(vector(v), v), "a vector as it is")
throws(vector, "ERR_INVALID_ARG_TYPE", 1, "2", 3)
throws(vector, "ERR_INVALID_ARG_TYPE", { 1, 2 })

-- vector arithmetic: methods and operators
ok(v:add(vector(1, 1, 1)) == vector(2, 3, 4))
ok(v + vector(1, 1, 1) == vector(2, 3, 4))
ok(v - vector(1, 1, 1) == vector(0, 1, 2))
ok(v * 2 == vector(2, 4, 6) and 2 * v == vector(2, 4, 6))
ok(v / 2 == vector(0.5, 1, 1.5))
ok(-v == vector(-1, -2, -3) and v:unm() == -v)
eq(v:dot(vector(4, 5, 6)), 32)
ok(geometry.EAST:cross(geometry.UP) == geometry.SOUTH, "x × y is z")
eq(vector(3, 4, 0):length(), 5)
eq(vector(3, 4, 0):lengthSquared(), 25)
eq(vector(-1, 2, -3):manhattanLength(), 6)
ok(vector(0, 0, 5):normalize() == geometry.SOUTH)
ok(geometry.ZERO:normalize() == geometry.ZERO, "zero stays zero")
ok(vector(1.4, 1.6, -1.5):round() == vector(1, 2, -1))
ok(vector(1.24, 0, 0):round(0.5) == vector(1, 0, 0))
throws(function() v:round(0) end, "ERR_OUT_OF_RANGE")
ok(vector(1, 2, 3):equals(vector(1.05, 2, 3), 0.1))
ok(not vector(1, 2, 3):equals(vector(1.05, 2, 3)))
throws(function() v:add(point(1, 1, 1)) end, "ERR_INVALID_ARG_TYPE")
throws(function() return v * v end, "ERR_INVALID_ARG_TYPE")
eq(v.x, 1, "methods give new vectors")

-- directions: y up, north -z, east +x
ok(geometry.UP == vector(0, 1, 0) and geometry.DOWN == -geometry.UP)
ok(geometry.NORTH == vector(0, 0, -1) and geometry.SOUTH == -geometry.NORTH)
ok(geometry.EAST == vector(1, 0, 0) and geometry.WEST == -geometry.EAST)

-- points
local home = point(10, 64, -3)
eq(tostring(home), "10,64,-3")
ok(geometry.isPoint(home) and not geometry.isVector(home))
ok(home ~= vector(10, 64, -3), "a point is no vector")
ok(geometry.ORIGIN == point(0, 0, 0))
local door = home + geometry.NORTH * 5
ok(door == point(10, 64, -8))
ok(geometry.NORTH * 5 + home == door, "vector + point")
ok(door - geometry.NORTH * 5 == home)
ok(door - home == vector(0, 0, -5), "two points give a vector")
ok(home:vectorTo(door) == door - home)
ok(geometry.between(home, door) == vector(0, 0, -5))
ok(home:add(vector(1, 0, 0)) == point(11, 64, -3))
ok(home:sub(vector(1, 0, 0)) == point(9, 64, -3))
ok(home:relative(geometry.UP) == point(10, 65, -3))
ok(home:relative(geometry.EAST, 3) == point(13, 64, -3))
eq(home:distance(point(13, 68, -3)), 5)
eq(home:distanceSquared(point(13, 68, -3)), 25)
eq(home:manhattan(point(13, 68, -3)), 7)
ok(point(1.5, -0.5, 2):floor() == point(1, -1, 2))
ok(point(1.5, -0.4, 2.2):round() == point(2, 0, 2))
ok(point(1, 2, 3):equals(point(1, 2, 3.01), 0.1))
throws(function() return home + home end, "ERR_INVALID_ARG_TYPE")
throws(function() home:add(home) end, "ERR_INVALID_ARG_TYPE")
throws(function() home:vectorTo(vector(1, 2, 3)) end, "ERR_INVALID_ARG_TYPE")
ok(rawequal(point(home), home))
ok(point({ x = 1, y = 2, z = 3 }) == point(1, 2, 3))
