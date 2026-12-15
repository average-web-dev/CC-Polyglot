-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

--- `geometry`: points and vectors in the world (20.L L6f), Lua's form of JS's `Point` / `Vector` after CC's `vector`
--- with cpml's operators. A point is a place, a vector a displacement or direction; both are tables with `x`, `y`, `z`
--- whose methods give new ones. A point moves by a vector (`p + v`, `p - v`), two points give a vector (`b - a`),
--- vectors add, subtract, scale (`v * 2`, `2 * v`, `v / 2`) and negate (`-v`); `==` and `tostring` work on both.
--- Directions follow Minecraft: y is up, north is -z, east +x.
---
--- ```lua
--- local home = geometry.point(10, 64, -3)
--- local door = home + geometry.NORTH * 5
--- print(door, home:manhattan(door))        --> 10,64,-8  5
--- ```

local errors = require("internal/errors")
local validators = require("internal/validators")

local geometry = {}

local Vector = { __name = "Vector" }
Vector.__index = Vector
local Point = { __name = "Point" }
Point.__index = Point

local function newVector(x, y, z) return setmetatable({ x = x, y = y, z = z }, Vector) end
local function newPoint(x, y, z) return setmetatable({ x = x, y = y, z = z }, Point) end

local function vectorArg(value, name, level)
    if getmetatable(value) ~= Vector then errors.raise(errors.invalidArgType(name, "Vector", value, (level or 2) + 1)) end
    return value
end

local function pointArg(value, name, level)
    if getmetatable(value) ~= Point then errors.raise(errors.invalidArgType(name, "Point", value, (level or 2) + 1)) end
    return value
end

--- `x, y, z` of `geometry.point` / `geometry.vector`'s arguments: three numbers, or one table with `x`, `y`, `z` or
--- `{ x, y, z }`.
local function components(x, y, z, kind)
    if type(x) == "table" and y == nil and z == nil then
        local t = x
        if t.x ~= nil or t.y ~= nil or t.z ~= nil then x, y, z = t.x, t.y, t.z
        elseif #t == 3 then x, y, z = t[1], t[2], t[3]
        else errors.raise(errors.invalidArgType("value", { kind, "table with x, y and z", "{ x, y, z }" }, t, 4)) end
    end
    validators.validateNumber(x, "x")
    validators.validateNumber(y, "y")
    validators.validateNumber(z, "z")
    return x, y, z
end

local function equalWithin(a, b, epsilon)
    if epsilon == nil then epsilon = 0 else validators.validateNumber(epsilon, "epsilon") end
    return math.abs(a.x - b.x) <= epsilon and math.abs(a.y - b.y) <= epsilon and math.abs(a.z - b.z) <= epsilon
end

local function roundTo(n, tolerance) return math.floor(n / tolerance + 0.5) * tolerance end

local function checkTolerance(tolerance)
    if tolerance == nil then return 1 end
    validators.validateNumber(tolerance, "tolerance")
    if not (tolerance > 0) then errors.raise(errors.outOfRange("tolerance", "> 0", tolerance, 3)) end
    return tolerance
end

local function text(c) return string.format("%s,%s,%s", c.x, c.y, c.z) end

--- A vector: `geometry.vector(x, y, z)`, or from a table with `x`, `y`, `z` or `{ x, y, z }` (a vector as it is).
function geometry.vector(x, y, z)
    if getmetatable(x) == Vector and y == nil then return x end
    return newVector(components(x, y, z, "Vector"))
end

--- A point: `geometry.point(x, y, z)`, or from a table with `x`, `y`, `z` or `{ x, y, z }` (a point as it is).
function geometry.point(x, y, z)
    if getmetatable(x) == Point and y == nil then return x end
    return newPoint(components(x, y, z, "Point"))
end

--- The vector from point `a` to point `b` (`b - a`): `a + geometry.between(a, b)` is `b`.
function geometry.between(a, b)
    local from, to = pointArg(a, "a"), pointArg(b, "b")
    return newVector(to.x - from.x, to.y - from.y, to.z - from.z)
end

function geometry.isVector(value) return getmetatable(value) == Vector end
function geometry.isPoint(value) return getmetatable(value) == Point end

geometry.ZERO = newVector(0, 0, 0)
geometry.UP = newVector(0, 1, 0)
geometry.DOWN = newVector(0, -1, 0)
geometry.NORTH = newVector(0, 0, -1)
geometry.SOUTH = newVector(0, 0, 1)
geometry.EAST = newVector(1, 0, 0)
geometry.WEST = newVector(-1, 0, 0)
geometry.ORIGIN = newPoint(0, 0, 0)

-- ── Vector ───────────────────────────────────────────────────────────────────────

function Vector:add(other)
    local o = vectorArg(other, "other")
    return newVector(self.x + o.x, self.y + o.y, self.z + o.z)
end

function Vector:sub(other)
    local o = vectorArg(other, "other")
    return newVector(self.x - o.x, self.y - o.y, self.z - o.z)
end

function Vector:mul(factor)
    validators.validateNumber(factor, "factor")
    return newVector(self.x * factor, self.y * factor, self.z * factor)
end

function Vector:div(divisor)
    validators.validateNumber(divisor, "divisor")
    return newVector(self.x / divisor, self.y / divisor, self.z / divisor)
end

--- The opposite direction (CC's name; `-v` is the same).
function Vector:unm() return newVector(-self.x, -self.y, -self.z) end

function Vector:dot(other)
    local o = vectorArg(other, "other")
    return self.x * o.x + self.y * o.y + self.z * o.z
end

function Vector:cross(other)
    local o = vectorArg(other, "other")
    return newVector(self.y * o.z - self.z * o.y, self.z * o.x - self.x * o.z, self.x * o.y - self.y * o.x)
end

function Vector:lengthSquared() return self.x * self.x + self.y * self.y + self.z * self.z end
function Vector:length() return math.sqrt(self:lengthSquared()) end

--- The length in single steps along the axes (`|x| + |y| + |z|`), as a turtle moves.
function Vector:manhattanLength() return math.abs(self.x) + math.abs(self.y) + math.abs(self.z) end

--- The same direction with length 1; the zero vector stays zero.
function Vector:normalize()
    local length = self:length()
    if length == 0 then return geometry.ZERO end
    return self:div(length)
end

--- Each component rounded to the nearest multiple of `tolerance` (default 1: whole numbers).
function Vector:round(tolerance)
    tolerance = checkTolerance(tolerance)
    return newVector(roundTo(self.x, tolerance), roundTo(self.y, tolerance), roundTo(self.z, tolerance))
end

--- Whether `other` has the same components (each within `epsilon`, default exactly); `a == b` compares exactly.
function Vector:equals(other, epsilon) return equalWithin(self, vectorArg(other, "other"), epsilon) end

--- `"x,y,z"` (CC's name; `tostring(v)` is the same).
function Vector:tostring() return text(self) end

Vector.__add = function(a, b)
    if getmetatable(b) == Point then return b:add(a) end
    return a:add(b)
end
Vector.__sub = Vector.sub
Vector.__mul = function(a, b)
    if type(a) == "number" then return b:mul(a) end
    return a:mul(b)
end
Vector.__div = Vector.div
Vector.__unm = Vector.unm
Vector.__eq = function(a, b) return equalWithin(a, b) end
Vector.__tostring = text

-- ── Point ────────────────────────────────────────────────────────────────────────

--- This point moved by `vector`.
function Point:add(vector)
    local v = vectorArg(vector, "vector")
    return newPoint(self.x + v.x, self.y + v.y, self.z + v.z)
end

--- This point moved back by `vector`.
function Point:sub(vector)
    local v = vectorArg(vector, "vector")
    return newPoint(self.x - v.x, self.y - v.y, self.z - v.z)
end

--- The point `steps` (default 1) steps in `direction`.
function Point:relative(direction, steps)
    local d = vectorArg(direction, "direction")
    if steps == nil then steps = 1 else validators.validateNumber(steps, "steps") end
    return newPoint(self.x + d.x * steps, self.y + d.y * steps, self.z + d.z * steps)
end

--- The vector from this point to `other` (`other - self`).
function Point:vectorTo(other) return geometry.between(self, pointArg(other, "other")) end

function Point:distanceSquared(other) return self:vectorTo(other):lengthSquared() end
function Point:distance(other) return math.sqrt(self:distanceSquared(other)) end

--- The Manhattan (block) distance: how many single steps along the axes lead to `other`.
function Point:manhattan(other) return self:vectorTo(other):manhattanLength() end

--- Each component rounded down: the block this point is in.
function Point:floor() return newPoint(math.floor(self.x), math.floor(self.y), math.floor(self.z)) end

--- Each component rounded to the nearest multiple of `tolerance` (default 1: whole numbers).
function Point:round(tolerance)
    tolerance = checkTolerance(tolerance)
    return newPoint(roundTo(self.x, tolerance), roundTo(self.y, tolerance), roundTo(self.z, tolerance))
end

--- Whether `other` is the same place (each component within `epsilon`, default exactly); `a == b` compares exactly.
function Point:equals(other, epsilon) return equalWithin(self, pointArg(other, "other"), epsilon) end

--- `"x,y,z"` (`tostring(p)` is the same).
function Point:tostring() return text(self) end

Point.__add = function(a, b)
    if getmetatable(a) ~= Point then a, b = b, a end
    return a:add(b)
end
Point.__sub = function(a, b)
    pointArg(a, "a", 1)
    if getmetatable(b) == Point then return geometry.between(b, a) end
    return a:sub(b)
end
Point.__eq = function(a, b) return equalWithin(a, b) end
Point.__tostring = text

return geometry
