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
