<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# geometry

## vector {#vector}

```lua
local geometry = require('geometry')

local v = geometry.vector(1, 2, 3)
local w = geometry.vector({ x = 1, y = 0, z = 0 })
print(v + w, v * 2, -v)   -- 2,2,3  2,4,6  -1,-2,-3
```

## point {#point}

```lua
local geometry = require('geometry')

local home = geometry.point(10, 64, -3)
local door = home + geometry.NORTH * 5
print(door, door - home)   -- 10,64,-8  0,0,-5
```

## between {#between}

```lua
local geometry = require('geometry')

print(geometry.between(geometry.point(0, 64, 0), geometry.point(3, 64, 4)))   -- 3,0,4
```

## isVector {#isVector}

```lua
local geometry = require('geometry')

print(geometry.isVector(geometry.UP), geometry.isVector({ x = 0, y = 1, z = 0 }))   -- true false
```

## isPoint {#isPoint}

```lua
local geometry = require('geometry')

print(geometry.isPoint(geometry.ORIGIN), geometry.isPoint(geometry.ZERO))   -- true false
```

## ZERO {#ZERO}

```lua
local geometry = require('geometry')

print(geometry.ZERO:length())   -- 0
```

## UP {#UP}

```lua
local geometry = require('geometry')

local p = geometry.point(0, 64, 0)
print(p + geometry.UP)   -- 0,65,0
```

## DOWN {#DOWN}

```lua
local geometry = require('geometry')

print(geometry.DOWN == -geometry.UP)   -- true
```

## NORTH {#NORTH}

```lua
local geometry = require('geometry')

print(geometry.point(0, 64, 0):relative(geometry.NORTH, 3))   -- 0,64,-3
```

## SOUTH {#SOUTH}

```lua
local geometry = require('geometry')

print(geometry.SOUTH)   -- 0,0,1
```

## EAST {#EAST}

```lua
local geometry = require('geometry')

print(geometry.EAST:cross(geometry.UP))   -- 0,0,1 (south)
```

## WEST {#WEST}

```lua
local geometry = require('geometry')

print(geometry.WEST * 2)   -- -2,0,0
```

## ORIGIN {#ORIGIN}

```lua
local geometry = require('geometry')

print(geometry.point(3, 4, 0):distance(geometry.ORIGIN))   -- 5
```

## Vector.add {#Vector.add}

```lua
local geometry = require('geometry')

print(geometry.vector(1, 2, 3):add(geometry.UP))   -- 1,3,3
```

## Vector.sub {#Vector.sub}

```lua
local geometry = require('geometry')

print(geometry.vector(1, 2, 3):sub(geometry.UP))   -- 1,1,3
```

## Vector.mul {#Vector.mul}

```lua
local geometry = require('geometry')

print(geometry.EAST:mul(4), 4 * geometry.EAST)   -- 4,0,0 4,0,0
```

## Vector.div {#Vector.div}

```lua
local geometry = require('geometry')

print(geometry.vector(4, 2, 0):div(2), geometry.vector(4, 2, 0) / 2)   -- 2,1,0 2,1,0
```

## Vector.unm {#Vector.unm}

```lua
local geometry = require('geometry')

print(geometry.NORTH:unm(), -geometry.NORTH)   -- 0,0,1 0,0,1
```

## Vector.dot {#Vector.dot}

```lua
local geometry = require('geometry')

print(geometry.vector(1, 2, 3):dot(geometry.vector(4, 5, 6)))   -- 32
```

## Vector.cross {#Vector.cross}

```lua
local geometry = require('geometry')

print(geometry.EAST:cross(geometry.UP))   -- 0,0,1
```

## Vector.length {#Vector.length}

```lua
local geometry = require('geometry')

print(geometry.vector(3, 4, 0):length())   -- 5
```

## Vector.lengthSquared {#Vector.lengthSquared}

```lua
local geometry = require('geometry')

print(geometry.vector(3, 4, 0):lengthSquared())   -- 25
```

## Vector.manhattanLength {#Vector.manhattanLength}

```lua
local geometry = require('geometry')

print(geometry.vector(-1, 2, -3):manhattanLength())   -- 6: the moves a turtle makes
```

## Vector.normalize {#Vector.normalize}

```lua
local geometry = require('geometry')

print(geometry.vector(0, 0, 5):normalize())   -- 0,0,1
```

## Vector.round {#Vector.round}

```lua
local geometry = require('geometry')

print(geometry.vector(1.4, 1.6, -1.5):round(), geometry.vector(1.24, 0, 0):round(0.5))   -- 1,2,-1 1,0,0
```

## Vector.equals {#Vector.equals}

```lua
local geometry = require('geometry')

local a, b = geometry.vector(1, 2, 3), geometry.vector(1.05, 2, 3)
print(a == b, a:equals(b, 0.1))   -- false true
```

## Vector.tostring {#Vector.tostring}

```lua
local geometry = require('geometry')

print(geometry.UP:tostring(), tostring(geometry.UP))   -- 0,1,0 0,1,0
```

## Vector.x {#Vector.x}

```lua
local geometry = require('geometry')

print(geometry.EAST.x)   -- 1
```

## Vector.y {#Vector.y}

```lua
local geometry = require('geometry')

print(geometry.UP.y)   -- 1
```

## Vector.z {#Vector.z}

```lua
local geometry = require('geometry')

print(geometry.NORTH.z)   -- -1
```

## Point.add {#Point.add}

```lua
local geometry = require('geometry')

print(geometry.point(0, 64, 0):add(geometry.UP * 2))   -- 0,66,0
```

## Point.sub {#Point.sub}

```lua
local geometry = require('geometry')

print(geometry.point(0, 64, 0):sub(geometry.UP))   -- 0,63,0
```

## Point.relative {#Point.relative}

```lua
local geometry = require('geometry')

print(geometry.point(0, 64, 0):relative(geometry.EAST, 3))   -- 3,64,0
```

## Point.vectorTo {#Point.vectorTo}

```lua
local geometry = require('geometry')

local a, b = geometry.point(0, 64, 0), geometry.point(3, 60, 4)
print(a:vectorTo(b), b - a)   -- 3,-4,4 3,-4,4
```

## Point.distance {#Point.distance}

```lua
local geometry = require('geometry')

print(geometry.point(0, 64, 0):distance(geometry.point(3, 68, 0)))   -- 5
```

## Point.distanceSquared {#Point.distanceSquared}

```lua
local geometry = require('geometry')

print(geometry.point(0, 64, 0):distanceSquared(geometry.point(3, 68, 0)))   -- 25
```

## Point.manhattan {#Point.manhattan}

```lua
local geometry = require('geometry')

print(geometry.point(0, 64, 0):manhattan(geometry.point(3, 68, 0)))   -- 7
```

## Point.floor {#Point.floor}

```lua
local geometry = require('geometry')

print(geometry.point(1.5, 64.2, -0.5):floor())   -- 1,64,-1: the block it is in
```

## Point.round {#Point.round}

```lua
local geometry = require('geometry')

print(geometry.point(1.5, 64.2, -0.4):round())   -- 2,64,0
```

## Point.equals {#Point.equals}

```lua
local geometry = require('geometry')

local a, b = geometry.point(1, 2, 3), geometry.point(1, 2, 3.01)
print(a == b, a:equals(b, 0.1))   -- false true
```

## Point.tostring {#Point.tostring}

```lua
local geometry = require('geometry')

local p = geometry.point(10, 64, -3)
print(p:tostring(), tostring(p))   -- 10,64,-3 10,64,-3
```

## Point.x {#Point.x}

```lua
local geometry = require('geometry')

print(geometry.point(10, 64, -3).x)   -- 10
```

## Point.y {#Point.y}

```lua
local geometry = require('geometry')

print(geometry.point(10, 64, -3).y)   -- 64
```

## Point.z {#Point.z}

```lua
local geometry = require('geometry')

print(geometry.point(10, 64, -3).z)   -- -3
```
