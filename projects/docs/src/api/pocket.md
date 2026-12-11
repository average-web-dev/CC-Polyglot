---
module: pocket
group: Devices
---

<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# pocket

A pocket computer's back upgrade and which way it faces; the module exists only on pocket computers.

Equipping and unequipping fail with `ERR_POCKET_NO_PLAYER` when no player holds the pocket computer. Which way it faces
is the way its holder looks: the nearest of north, south, east and west as a vector (as a turtle has it), and the exact
yaw and pitch in degrees as the debug screen shows them (yaw 0 is south, 90 west, -90 east, -180 north; pitch -90 is
up). That needs a compass or a wireless modem on the back (`ERR_NO_COMPASS` otherwise). A compass (or recovery compass)
on the back is also a [`compass` device](./devices/compass.md), which tells where its needle points.

## equipBack {#equipBack}

Puts the first other upgrade from the player's inventory on the back, and the old one into the inventory. Fails with
`ERR_POCKET_UPGRADE` when the player carries no upgrade the pocket computer can use.

## unequipBack {#unequipBack}

Takes the back upgrade off, into the player's inventory. False when there was none.

## getFacing {#getFacing}

Which way the pocket computer faces: the way its holder looks, as a direction and as yaw and pitch.

## PocketFacing {#PocketFacing}

<!-- seed -->
Which way a pocket computer faces.

- `x` (number)
- `y` (number)
- `z` (number)
- `yaw` (number)
- `pitch` (number)
