---
title: Setting up GPS
description: Build a constellation of GPS hosts, so that computers, turtles and pocket computers can find their position.
---

<!--
SPDX-FileCopyrightText: 2022 The CC: Tweaked Developers
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# Setting up GPS
A computer with a wireless modem can find its own position with GPS. It asks the computers around it that already know
their position (the *GPS hosts*), measures how far away each of them is, and works its position out from theirs (this
is called [trilateration](https://en.wikipedia.org/wiki/Trilateration)).

For this to work, the hosts have to be placed in a particular pattern: they must not all lie on one line or in one
plane. This guide builds such a *constellation* of four hosts and then uses it to find a computer's position.

## Prerequisites
You need:

- Four computers.
- Four ender modems. Wireless modems work too, but the constellation then only reaches a short distance.

To test the constellation, you also need one more computer (or a turtle, or a pocket computer) with a wireless modem.

## Picking an area
First, choose a place for the constellation: a cube of 10 × 10 × 10 blocks, or smaller if needed. A larger
constellation is more accurate over long distances, but even one of 5 × 5 × 5 blocks serves a radius of several
thousand blocks.

The hosts only answer while they are loaded, so build the constellation in a chunk that is always loaded: a part of your
base that is kept loaded anyway, or the [spawn chunks](https://minecraft.wiki/w/Spawn_chunk). <kbd>F3</kbd> +
<kbd>G</kbd> shows the chunk borders.

This is the area the example constellation is built in:

![An empty 10 × 10 × 10 area, with the axes marked with smooth stone.](/images/gps-constellation-area.png)

## Building the constellation

1. Place the first computer in a corner of the area and put a modem on top of it.
2. Go to the two neighbouring corners, place a computer in each and put a modem on top of each.
3. Build a pillar above the first computer up to the top of the cube and place the last computer there, again with a
   modem.

It should now look like this:

![The same area as before, with a computer in each corner.](/images/gps-constellation-built.png)

## Configuring the hosts
Each host has to know its own position.

1. Press <kbd>F3</kbd> to open Minecraft's debug screen.
2. Go back to the first computer and look at it. On the right of the screen, the entry *Targeted Block* shows the
   position of the block you are looking at. Write these numbers down: they are the position of the **computer**, not
   of its modem. A modem measures distances from the computer it is attached to, so this is the position the host has
   to announce.
3. Open the computer and run `gps host` with the position:

   ```sh
   gps host 120 64 -30
   ```

`gps host` stores the position in the config key `gps.position`, then enables and starts the service `gps-host`, which
answers the requests. An enabled service starts again whenever the computer boots, so there is nothing else to set up:
no startup program is needed. `systemctl status gps-host` shows whether the host is running, and its log is
`/var/log/gps-host.log`.

Repeat this for the other three computers. To stop being a host, run `gps unhost`.

## Finding a position
The constellation is ready. Place another computer nearby, put a wireless modem on it and run:

```sh
gps locate
```

It prints the computer's position as `x y z`, or why it could not find one (no host in range, the hosts lie on one
line, …). A turtle or pocket computer with a wireless modem works the same way: a turtle finds its own position, a
pocket computer the position of the player who holds it.

A program asks with the `gps/promises` module. `locate()` waits for the answers (two seconds by default) and gives a
`Point`, or `null` when there is no unambiguous position:

```ts
import { locate } from 'gps/promises';

let where = await locate({ timeout: 3 });
if (where === null) {
    console.error('No position: are there GPS hosts in range?');
} else {
    console.log(`I am at ${where.x}, ${where.y}, ${where.z}`);
}
```

A host that already knows the positions of other hosts can also find its own: `gps host` without coordinates locates the
computer first and then hosts that position.
