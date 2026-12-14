---
module: geometry
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# geometry

Places and directions in the world: a [`Point`](geometry/Point.md) is where something is, a
[`Vector`](geometry/Vector.md) which way and how far. As in Minecraft, y is up, north is -z and east is +x.

## Coordinates {#Coordinates}

Anything with x, y and z, such as a position a device reported: what `Point.from` and `Vector.from` take.

- `x` (number): east (+) or west (-).
- `y` (number): up.
- `z` (number): south (+) or north (-).

## vector {#vector}

A vector in Lua: from three numbers, or from a table with x, y and z or a list `{ x, y, z }` (a vector is returned as
it is). Lua's form of `new Vector` and `Vector.from`. Besides the methods, vectors add (`a + b`), subtract, scale
(`v * 2`, `2 * v`, `v / 2`), negate (`-v`), compare (`==`) and turn into text (`tostring`) as operators.

## point {#point}

A point in Lua: from three numbers, or from a table with x, y and z or a list `{ x, y, z }` (a point is returned as
it is). Lua's form of `new Point` and `Point.from`. A point moves by a vector (`p + v`, `p - v`), and two points give
the vector between them (`b - a`).

## between {#between}

The vector from one point to another, in Lua (JavaScript's `Vector.between`): the first point plus it is the second.

## isVector {#isVector}

Whether a value is a vector, in Lua (where JavaScript has `instanceof Vector`).

## isPoint {#isPoint}

Whether a value is a point, in Lua (where JavaScript has `instanceof Point`).

## ZERO {#ZERO}

The zero vector (0, 0, 0), in Lua (JavaScript's `Vector.ZERO`).

## UP {#UP}

One block up, (0, 1, 0), in Lua (JavaScript's `Vector.UP`).

## DOWN {#DOWN}

One block down, (0, -1, 0), in Lua.

## NORTH {#NORTH}

One block north, (0, 0, -1), in Lua.

## SOUTH {#SOUTH}

One block south, (0, 0, 1), in Lua.

## EAST {#EAST}

One block east, (1, 0, 0), in Lua.

## WEST {#WEST}

One block west, (-1, 0, 0), in Lua.

## ORIGIN {#ORIGIN}

The point (0, 0, 0), in Lua (JavaScript's `Point.ORIGIN`).
