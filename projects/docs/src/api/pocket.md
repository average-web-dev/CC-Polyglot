---
module: pocket
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

<!-- seed -->
A pocket computer's upgrade (only on pocket computers): `import pocket from 'pocket'`. `equipBack()` puts the first
other upgrade from the player's inventory on and returns `true`, `unequipBack()` takes it off and returns `false` if
there was none. Both throw an error with code `ERR_POCKET_NO_PLAYER` when no player holds the pocket computer;
`equipBack()` throws `ERR_POCKET_UPGRADE` when the player carries no upgrade it can use.

`getFacing()` tells which way the pocket computer faces, the way its holder looks: `{ x, y, z }` is the nearest of
north, south, east and west as a vector (as `turtle.getFacing()`), `yaw` and `pitch` the exact angles in degrees as
the debug screen shows them (yaw 0 is south, 90 west, -90 east, -180 north; pitch -90 is up). It needs a compass or a
wireless modem on the back and throws an error with code `ERR_NO_COMPASS` otherwise.

With a compass (or recovery compass) on the back, `peripheral.find('compass')[0].getTarget()` gives the direction its
needle points (see `man peripheral`).

## equipBack {#equipBack}

<!-- seed -->
Search the player's inventory for another upgrade, replacing the existing one with that item if found.

## unequipBack {#unequipBack}

<!-- seed -->
Remove the pocket computer's current upgrade.

## getFacing {#getFacing}

<!-- seed -->
Which way the pocket computer faces: the way its holder looks.
