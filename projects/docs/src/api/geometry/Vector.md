---
module: geometry
class: Vector
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Vector

A displacement or a direction: which way and how far, in x, y and z (east, up and south). Vectors cannot be changed:
their methods give new ones. [Points](./Point.md) are moved by vectors.

## Vector {#Vector}

Makes a vector from x, y and z. A vector can also be made from anything with x, y and z or a list of three numbers, or
as the vector between two points. The zero vector and the six directions (up, down, north, south, east, west) are at
hand.

## ZERO {#Vector.ZERO}

The zero vector: no displacement.

## UP {#Vector.UP}

One block up (+y).

## DOWN {#Vector.DOWN}

One block down (-y).

## NORTH {#Vector.NORTH}

One block north (-z).

## SOUTH {#Vector.SOUTH}

One block south (+z).

## EAST {#Vector.EAST}

One block east (+x).

## WEST {#Vector.WEST}

One block west (-x).

## from {#Vector.from}

A vector from anything with x, y and z, or a list of three numbers; a vector is returned as it is.

## between {#Vector.between}

The vector from one point to another: the first point moved by it is the second.

## add {#Vector.add}

The sum of two vectors.

## sub {#Vector.sub}

The difference of two vectors.

## mul {#Vector.mul}

The vector scaled by a factor.

## div {#Vector.div}

The vector divided by a number.

## negate {#Vector.negate}

The opposite direction.

## dot {#Vector.dot}

The dot product with another vector.

## cross {#Vector.cross}

The cross product with another vector: a vector at right angles to both.

## length {#Vector.length}

The length.

## lengthSquared {#Vector.lengthSquared}

The square of the length, quicker to compute for comparing lengths.

## manhattanLength {#Vector.manhattanLength}

The length in single steps along the axes (the sum of the coordinates without their signs), as a turtle moves.

## normalize {#Vector.normalize}

The same direction with length 1; the zero vector stays the zero vector.

## round {#Vector.round}

Each coordinate rounded to the nearest multiple of a step (1 by default: whole numbers).

## equals {#Vector.equals}

Whether another vector has the same coordinates, exactly or within a tolerance.

## toArray {#Vector.toArray}

The coordinates as a list: x, y, z.

## toJSON {#Vector.toJSON}

The vector as an object with x, y and z, for JSON.

## toString {#Vector.toString}

The vector as text: `x,y,z`.

## x {#Vector.x}

The x part: east (+) or west (-).

## y {#Vector.y}

The y part: up (+) or down (-).

## z {#Vector.z}

The z part: south (+) or north (-).

## unm {#Vector.unm}

The opposite direction, in Lua under CC's name (JavaScript's `negate`); `-v` gives the same.

## tostring {#Vector.tostring}

The vector as text `x,y,z`, in Lua under CC's name; `tostring(v)` gives the same.
