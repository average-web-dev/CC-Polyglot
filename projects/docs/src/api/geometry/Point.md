---
module: geometry
class: Point
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Point

<!-- seed -->
A place in the world.

## Point {#Point}

<!-- seed -->


## add {#Point.add}

<!-- seed -->
This point moved by `vector`.

## sub {#Point.sub}

<!-- seed -->
This point moved back by `vector`.

## relative {#Point.relative}

<!-- seed -->
The point `steps` (default 1) steps in `direction`.

## vectorTo {#Point.vectorTo}

<!-- seed -->
The vector from this point to `other` (Vector.between(this, other)).

## distance {#Point.distance}

<!-- seed -->


## distanceSquared {#Point.distanceSquared}

<!-- seed -->


## manhattan {#Point.manhattan}

<!-- seed -->
The Manhattan (block) distance: how many single steps along the axes lead to `other`.

## floor {#Point.floor}

<!-- seed -->
Each component rounded down: the block this point is in.

## round {#Point.round}

<!-- seed -->
Each component rounded to the nearest multiple of `tolerance` (default 1: whole numbers).

## equals {#Point.equals}

<!-- seed -->
Whether `other` is the same place (each component within `epsilon`, default exactly).

## toArray {#Point.toArray}

<!-- seed -->


## toJSON {#Point.toJSON}

<!-- seed -->
`{ x, y, z }`.

## toString {#Point.toString}

<!-- seed -->
`"x,y,z"`.

## x {#Point.x}

<!-- seed -->


## y {#Point.y}

<!-- seed -->


## z {#Point.z}

<!-- seed -->

