<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# geometry

## Point {#Point}

```ts
import { Point } from 'geometry';

const home = new Point(120, 64, -38);
console.log(`home is at ${home}`);
```

## Point.ORIGIN {#Point.ORIGIN}

```ts
import { Point } from 'geometry';

const here = new Point(3, 4, 0);
console.log(here.distance(Point.ORIGIN));   // 5
```

## Point.from {#Point.from}

```ts
import { Point } from 'geometry';

const spawn = Point.from({ x: 0, y: 64, z: 0 });
const target = Point.from([10, 70, -5]);
console.log(spawn.manhattan(target));
```

## Point.x {#Point.x}

```ts
import { Point } from 'geometry';

const spot = new Point(120, 64, -38);
console.log(`chunk ${Math.floor(spot.x / 16)}, ${Math.floor(spot.z / 16)}`);
```

## Point.y {#Point.y}

```ts
import { Point } from 'geometry';

const spot = new Point(120, -12, -38);
if (spot.y < 0) console.log('below sea level of deepslate');
```

## Point.z {#Point.z}

```ts
import { Point } from 'geometry';

const spot = Point.from({ x: 3, y: 70, z: -9 });
console.log(spot.z);   // -9
```

## Point.add {#Point.add}

```ts
import { Point, Vector } from 'geometry';

const start = new Point(0, 64, 0);
console.log(start.add(new Vector(5, 0, -2)).toString());
```

## Point.sub {#Point.sub}

```ts
import { Point, Vector } from 'geometry';

const top = new Point(10, 80, 10);
console.log(top.sub(new Vector(0, 16, 0)).toString());   // 16 blocks lower
```

## Point.relative {#Point.relative}

```ts
import { Point, Vector } from 'geometry';

const turtle = new Point(0, 64, 0);
const ahead = turtle.relative(Vector.NORTH, 3);   // three blocks north
console.log(ahead.toString());
```

## Point.vectorTo {#Point.vectorTo}

```ts
import { Point } from 'geometry';

const here = new Point(0, 64, 0);
const chest = new Point(4, 64, -3);
const way = here.vectorTo(chest);
console.log(`go ${way.x} east and ${-way.z} north`);
```

## Point.distance {#Point.distance}

```ts
import { Point } from 'geometry';

const base = new Point(0, 64, 0);
if (base.distance(new Point(30, 70, 40)) > 32) console.log('out of wireless range');
```

## Point.distanceSquared {#Point.distanceSquared}

```ts
import { Point } from 'geometry';

const base = new Point(0, 64, 0);
const spots = [new Point(5, 64, 5), new Point(1, 64, 2)];
spots.sort((a, b) => base.distanceSquared(a) - base.distanceSquared(b));   // nearest first, without roots
```

## Point.manhattan {#Point.manhattan}

```ts
import { Point } from 'geometry';

const here = new Point(0, 64, 0);
const target = new Point(4, 60, -3);
console.log(`${here.manhattan(target)} moves for a turtle`);   // 11
```

## Point.floor {#Point.floor}

```ts
import { Point } from 'geometry';

const player = new Point(10.7, 64.2, -3.4);
console.log(player.floor().toString());   // the block the player stands in
```

## Point.round {#Point.round}

```ts
import { Point } from 'geometry';

const fix = new Point(12.0000001, 64, -7.9999998);   // a GPS fix
console.log(fix.round().toString());
```

## Point.equals {#Point.equals}

```ts
import { Point } from 'geometry';

const a = new Point(1, 2, 3);
console.log(a.equals(new Point(1, 2, 3.0004), 0.001));   // true
```

## Point.toArray {#Point.toArray}

```ts
import { Point } from 'geometry';

const [x, y, z] = new Point(5, 70, -2).toArray();
console.log(x + y + z);
```

## Point.toJSON {#Point.toJSON}

```ts
import { Point } from 'geometry';
import fs from 'fs';

fs.writeFileSync('/home/waypoint.json', JSON.stringify({ home: new Point(5, 70, -2) }));
```

## Point.toString {#Point.toString}

```ts
import { Point } from 'geometry';

console.log(`arrived at ${new Point(5, 70, -2)}`);
```

## Vector {#Vector}

```ts
import { Vector } from 'geometry';

const step = new Vector(1, 0, 0);
console.log(step.toString());
```

## Vector.ZERO {#Vector.ZERO}

```ts
import { Vector } from 'geometry';

let velocity = Vector.ZERO;   // standing still
```

## Vector.UP {#Vector.UP}

```ts
import { Point, Vector } from 'geometry';

const above = new Point(10, 64, -3).add(Vector.UP);
```

## Vector.DOWN {#Vector.DOWN}

```ts
import { Point, Vector } from 'geometry';

const below = new Point(10, 64, -3).add(Vector.DOWN);
```

## Vector.NORTH {#Vector.NORTH}

```ts
import { Point, Vector } from 'geometry';

const ahead = new Point(0, 64, 0).relative(Vector.NORTH, 5);   // five blocks north
```

## Vector.SOUTH {#Vector.SOUTH}

```ts
import { Point, Vector } from 'geometry';

const back = new Point(0, 64, 0).relative(Vector.SOUTH, 2);
```

## Vector.EAST {#Vector.EAST}

```ts
import { Point, Vector } from 'geometry';

const right = new Point(0, 64, 0).add(Vector.EAST.mul(3));
```

## Vector.WEST {#Vector.WEST}

```ts
import { Vector } from 'geometry';

console.log(Vector.WEST.negate().equals(Vector.EAST));   // true
```

## Vector.from {#Vector.from}

```ts
import { Vector } from 'geometry';

const step = Vector.from([1, 0, -1]);
console.log(step.length());
```

## Vector.between {#Vector.between}

```ts
import { Point, Vector } from 'geometry';

const home = new Point(0, 64, 0);
const mine = new Point(12, 40, -7);
console.log(Vector.between(home, mine).manhattanLength(), 'blocks to walk');
```

## Vector.x {#Vector.x}

```ts
import { Vector } from 'geometry';

console.log(Vector.EAST.x);   // 1
```

## Vector.y {#Vector.y}

```ts
import { Vector } from 'geometry';

console.log(Vector.UP.y);   // 1
```

## Vector.z {#Vector.z}

```ts
import { Vector } from 'geometry';

console.log(Vector.NORTH.z);   // -1: north is towards negative z
```

## Vector.add {#Vector.add}

```ts
import { Vector } from 'geometry';

const diagonal = Vector.NORTH.add(Vector.EAST);
console.log(diagonal.toString());
```

## Vector.sub {#Vector.sub}

```ts
import { Vector } from 'geometry';

const travelled = new Vector(10, 0, 4);
const left = new Vector(12, 0, 12).sub(travelled);
console.log(left.toString());
```

## Vector.mul {#Vector.mul}

```ts
import { Vector } from 'geometry';

const tunnel = Vector.SOUTH.mul(32);
console.log(tunnel.toString());
```

## Vector.div {#Vector.div}

```ts
import { Vector } from 'geometry';

const half = new Vector(16, 0, 8).div(2);
console.log(half.toString());
```

## Vector.negate {#Vector.negate}

```ts
import { Vector } from 'geometry';

const back = Vector.NORTH.negate();
console.log(back.equals(Vector.SOUTH));   // true
```

## Vector.dot {#Vector.dot}

```ts
import { Vector } from 'geometry';

const facing = Vector.NORTH;
const toTarget = new Vector(2, 0, -5);
if (facing.dot(toTarget) > 0) console.log('the target is ahead');
```

## Vector.cross {#Vector.cross}

```ts
import { Vector } from 'geometry';

const right = Vector.NORTH.cross(Vector.UP);   // turning right from north gives east
console.log(right.equals(Vector.EAST));
```

## Vector.length {#Vector.length}

```ts
import { Vector } from 'geometry';

console.log(new Vector(3, 0, 4).length());   // 5
```

## Vector.lengthSquared {#Vector.lengthSquared}

```ts
import { Vector } from 'geometry';

const offset = new Vector(20, 3, 25);
if (offset.lengthSquared() > 64 * 64) console.log('too far');
```

## Vector.manhattanLength {#Vector.manhattanLength}

```ts
import { Vector } from 'geometry';

console.log(new Vector(3, -2, 4).manhattanLength());   // 9 moves
```

## Vector.normalize {#Vector.normalize}

```ts
import { Vector } from 'geometry';

const direction = new Vector(10, 0, 0).normalize();
console.log(direction.toString());   // length 1
```

## Vector.round {#Vector.round}

```ts
import { Vector } from 'geometry';

console.log(new Vector(0.9999999, 0, -1.0000002).round().toString());
```

## Vector.equals {#Vector.equals}

```ts
import { Vector } from 'geometry';

console.log(new Vector(0, 1, 0).equals(Vector.UP));   // true
```

## Vector.toArray {#Vector.toArray}

```ts
import { Vector } from 'geometry';

const [dx, , dz] = new Vector(3, 0, -2).toArray();
console.log(dx, dz);
```

## Vector.toJSON {#Vector.toJSON}

```ts
import { Vector } from 'geometry';

console.log(JSON.stringify({ heading: Vector.WEST }));
```

## Vector.toString {#Vector.toString}

```ts
import { Vector } from 'geometry';

console.log(`moving by ${Vector.DOWN}`);
```
