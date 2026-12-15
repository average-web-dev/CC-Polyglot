---
module: geometry
class: Point
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Point

A place in the world, given by x, y and z (east, up and south), as GPS gives it. Points and
[vectors](./Vector.md) cannot be changed: their methods give new ones. A point is where something is, a vector which
way and how far.

## Point {#Point}

Makes a point from x, y and z. A point can also be made from anything with x, y and z or a list of three numbers; the
origin (0, 0, 0) is at hand, and two points can be compared.

## ORIGIN {#Point.ORIGIN}

The point (0, 0, 0).

## from {#Point.from}

A point from anything with x, y and z, or a list of three numbers; a point is returned as it is.

## add {#Point.add}

The point moved by a vector.

## sub {#Point.sub}

The point moved back by a vector.

## relative {#Point.relative}

The point a number of steps (one by default) away in a direction.

## vectorTo {#Point.vectorTo}

The vector from this point to another.

## distance {#Point.distance}

The straight distance to another point.

## distanceSquared {#Point.distanceSquared}

The square of the distance to another point, quicker to compute for comparing distances.

## manhattan {#Point.manhattan}

The distance in blocks: how many single steps along the axes lead to another point, as a turtle moves.

## floor {#Point.floor}

Each coordinate rounded down: the block the point is in.

## round {#Point.round}

Each coordinate rounded to the nearest multiple of a step (1 by default: whole numbers).

## equals {#Point.equals}

Whether another point is the same place: each coordinate the same, or within a tolerance.

## toArray {#Point.toArray}

The coordinates as a list: x, y, z.

## toJSON {#Point.toJSON}

The point as an object with x, y and z, for JSON.

## toString {#Point.toString}

The point as text: `x,y,z`.

## x {#Point.x}

The x coordinate: east (+) or west (-).

## y {#Point.y}

The y coordinate: up (+) or down (-).

## z {#Point.z}

The z coordinate: south (+) or north (-).

## tostring {#Point.tostring}

The point as text `x,y,z`, in Lua; `tostring(p)` gives the same.
