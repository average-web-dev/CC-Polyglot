<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 1. First steps
A turtle is a computer that moves. Place a mining turtle, put coal into its first slot, open it with a right click,
and write `dig.js`:

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Turtles come to Lua with stage L4 of the Lua runtime, and `storage`, `gps` and `rednet` with L5. Until then this
tutorial shows the TypeScript version. In Lua, slots will count from 1.
:::

</div>

```ts
import system from 'system';
import turtle from 'turtle';

// Move forward, digging through blocks and hitting mobs that stand in the way.
function forward(): void {
    while (true) {
        try {
            turtle.forward();
            return;
        } catch (err) {
            if ((err as { code?: string }).code !== 'ERR_TURTLE_OBSTRUCTED') throw err;
            if (!turtle.dig()) turtle.attack();
        }
    }
}

export function main(): void {
    console.log(`Energy: ${turtle.getEnergy()} FE`);
    if (turtle.getEnergy() < 1000) {
        turtle.select(0);
        turtle.fillBurner(1);   // one fuel item into the burner; fails with ERR_TURTLE_NOT_FUEL if it is none
        turtle.burn();          // lights it: its energy comes in over the next seconds
        while (turtle.getBurner().burning) system.sleep(1);
    }
    for (let i = 0; i < 10; i++) {
        turtle.dig();      // false if there was nothing to dig
        forward();
        turtle.digUp();
    }
}
```

```sh
./dig.js
```

The turtle digs a corridor ten blocks long and two high, and stays at its end.

## Three outcomes
Every action of the `turtle` module waits until it is done and then has one of three outcomes:

- **It did something:** `dig()` returns `true`, `forward()` moved the turtle.
- **There was nothing to do:** `dig()` in front of air returns `false`. That is not a mistake, so the program goes on.
- **The world refused:** a block that will not break, a mob in the way, no energy left. The action throws an error
  whose `code` says why: `ERR_TURTLE_OBSTRUCTED`, `ERR_TURTLE_NO_FUEL`, `ERR_TURTLE_UNBREAKABLE`, …

`forward()` in the program handles the one refusal it can do something about: something in the way is dug away, or
hit if it cannot be dug (a mob). Any other error ends the program and is printed, which is right: the program cannot
fix it.

## Energy
Moving costs energy, 20 FE a block by default. `getEnergy()` says how much is left. Fuel burns in the turtle's burner,
a slot of its own: `fillBurner(1)` moves one item of the selected slot into it, and `burn()` lights it. Its energy
then comes in over its burn time, as in a furnace (a coal gives 8,000 FE, 400 blocks, over 8 seconds), so the program
waits while `getBurner().burning`; `system.sleep(1)` waits a tick. `select(0)` selects the first slot: **slots count
from 0**, to 15 on an advanced turtle.

## What you learnt
- [`turtle`](../../api/turtle) actions return what they did and throw an error with a `code` when the world refuses.
- [`getEnergy`](../../api/turtle#getEnergy), [`fillBurner`](../../api/turtle#fillBurner) and [`burn`](../../api/turtle#burn) keep the turtle going.

Next: [a tunnel program](tunnel).
