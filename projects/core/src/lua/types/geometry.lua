-- SPDX-FileCopyrightText: 2026 average-web-dev
--
-- SPDX-License-Identifier: MPL-2.0

---@meta geometry

---Points and vectors in the world (after CC's `vector` with cpml's operators). A point is a place, a vector a
---displacement or direction; methods give new ones. Directions follow Minecraft: y is up, north is -z, east +x.
---@class GeometryModule
---@field ZERO Vector (0, 0, 0).
---@field UP Vector (0, 1, 0).
---@field DOWN Vector (0, -1, 0).
---@field NORTH Vector (0, 0, -1).
---@field SOUTH Vector (0, 0, 1).
---@field EAST Vector (1, 0, 0).
---@field WEST Vector (-1, 0, 0).
---@field ORIGIN Point (0, 0, 0).
local geometry = {}

---Anything with numeric `x`, `y` and `z`.
---@class Coordinates
---@field x number
---@field y number
---@field z number

---A displacement or direction: which way and how far.
---@class Vector
---@field x number
---@field y number
---@field z number
---@operator add(Vector): Vector
---@operator sub(Vector): Vector
---@operator mul(number): Vector
---@operator div(number): Vector
---@operator unm: Vector
local Vector = {}

---@param other Vector
---@return Vector
function Vector:add(other) end

---@param other Vector
---@return Vector
function Vector:sub(other) end

---Scaled by `factor` (`v * factor`, `factor * v`).
---@param factor number
---@return Vector
function Vector:mul(factor) end

---Divided by `divisor` (`v / divisor`).
---@param divisor number
---@return Vector
function Vector:div(divisor) end

---The opposite direction (CC's name; `-v` is the same).
---@return Vector
function Vector:unm() end

---@param other Vector
---@return number
function Vector:dot(other) end

---@param other Vector
---@return Vector
function Vector:cross(other) end

---@return number
function Vector:length() end

---@return number
function Vector:lengthSquared() end

---The length in single steps along the axes (`|x| + |y| + |z|`), as a turtle moves.
---@return number
function Vector:manhattanLength() end

---The same direction with length 1; the zero vector stays zero.
---@return Vector
function Vector:normalize() end

---Each component rounded to the nearest multiple of `tolerance` (default 1: whole numbers).
---@param tolerance? number
---@return Vector
function Vector:round(tolerance) end

---Whether `other` has the same components (each within `epsilon`, default exactly); `a == b` compares exactly.
---@param other Vector
---@param epsilon? number
---@return boolean
function Vector:equals(other, epsilon) end

---`"x,y,z"` (CC's name; `tostring(v)` is the same).
---@return string
function Vector:tostring() end

---A place in the world.
---@class Point
---@field x number
---@field y number
---@field z number
---@operator add(Vector): Point
---@operator sub(Point): Vector
---@operator sub(Vector): Point
local Point = {}

---This point moved by `vector` (`p + vector`).
---@param vector Vector
---@return Point
function Point:add(vector) end

---This point moved back by `vector` (`p - vector`).
---@param vector Vector
---@return Point
function Point:sub(vector) end

---The point `steps` (default 1) steps in `direction`.
---@param direction Vector
---@param steps? number
---@return Point
function Point:relative(direction, steps) end

---The vector from this point to `other` (`other - p`).
---@param other Point
---@return Vector
function Point:vectorTo(other) end

---@param other Point
---@return number
function Point:distance(other) end

---@param other Point
---@return number
function Point:distanceSquared(other) end

---The Manhattan (block) distance: how many single steps along the axes lead to `other`.
---@param other Point
---@return number
function Point:manhattan(other) end

---Each component rounded down: the block this point is in.
---@return Point
function Point:floor() end

---Each component rounded to the nearest multiple of `tolerance` (default 1: whole numbers).
---@param tolerance? number
---@return Point
function Point:round(tolerance) end

---Whether `other` is the same place (each component within `epsilon`, default exactly); `a == b` compares exactly.
---@param other Point
---@param epsilon? number
---@return boolean
function Point:equals(other, epsilon) end

---`"x,y,z"` (`tostring(p)` is the same).
---@return string
function Point:tostring() end

---A vector: `geometry.vector(x, y, z)`, or from a table with `x`, `y`, `z` or `{ x, y, z }` (a vector as it is).
---@param x number|Coordinates|number[]
---@param y? number
---@param z? number
---@return Vector
function geometry.vector(x, y, z) end

---A point: `geometry.point(x, y, z)`, or from a table with `x`, `y`, `z` or `{ x, y, z }` (a point as it is).
---@param x number|Coordinates|number[]
---@param y? number
---@param z? number
---@return Point
function geometry.point(x, y, z) end

---The vector from point `a` to point `b` (`b - a`): `a + geometry.between(a, b)` is `b`.
---@param a Point
---@param b Point
---@return Vector
function geometry.between(a, b) end

---Whether `value` is a vector.
---@param value any
---@return boolean
function geometry.isVector(value) end

---Whether `value` is a point.
---@param value any
---@return boolean
function geometry.isPoint(value) end

return geometry
