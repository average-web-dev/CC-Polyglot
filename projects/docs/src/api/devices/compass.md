---
module: devices/compass
group: Device types
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# compass

A compass equipped on a turtle (on a side) or a pocket computer (on its back). It tells where its needle points, as
a direction of length 1, never a position or a distance, or nothing where the needle would spin:

- a compass points towards the world spawn, a recovery compass (pocket computers only) towards its holder's last
  death point, both horizontally;
- a lodestone compass points straight at its lodestone, also up or down. Once the lodestone is destroyed, it forgets
  it.

Two readings at different places, with positions from GPS, give the position of the target.

## getTarget {#getTarget}

Where the needle points, as a direction of length 1 (never a position or a distance), or nothing where the needle
would spin: no spawn point in this dimension, the target in another dimension, the lodestone destroyed, no death point,
or standing on the target.
