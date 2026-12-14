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

Any item that holds items, fluids or energy (a shulker box, a tank, a battery) can be put on the back too, one taken
from a stack; it keeps what it holds and is a [`pocket_equipment` device](./devices/pocket_equipment.md). Turtles
and pocket computers cannot.

## equipBack {#equipBack}

Puts the first other upgrade from the player's inventory on the back, and the old one into the inventory. Fails with
`ERR_POCKET_UPGRADE` when the player carries no upgrade the pocket computer can use.

## unequipBack {#unequipBack}

Takes the back upgrade off, into the player's inventory. False when there was none.

## getFacing {#getFacing}

Which way the pocket computer faces: the way its holder looks, as a direction and as yaw and pitch.

## PocketFacing {#PocketFacing}

Which way a pocket computer faces: the way its holder (or the reader of the lectern it lies on) looks.

- `x` (number): the direction along west to east: -1, 0 or 1.
- `y` (number): always 0.
- `z` (number): the direction along north to south: -1, 0 or 1. Together with `x` one of the four directions, as a
  turtle's facing (north is `z` = -1).
- `yaw` (number): the exact horizontal angle in degrees: 0 south, 90 west, -90 east, -180 north.
- `pitch` (number): the exact vertical angle in degrees: -90 straight up, 90 straight down.
