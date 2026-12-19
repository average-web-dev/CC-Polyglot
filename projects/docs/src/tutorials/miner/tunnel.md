<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 2. A tunnel program
Now a proper program, `mine.js`: `mine 32` digs a tunnel 32 blocks long. When the inventory is full, the turtle goes
back to the start, empties it into a chest, and carries on; `mine -b 32` comes back at the end too. Place a chest
behind the turtle before you start, and keep fuel in its first slot.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Turtles come to Lua with stage L4 of the Lua runtime, and `storage`, `gps` and `rednet` with L5. Until then this
tutorial shows the TypeScript version. In Lua, slots will count from 1.
:::

</div>

```ts
import system from 'system';
import turtle from 'turtle';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'mine',
    description: 'Dig a tunnel, 1 wide and 2 high, and bring what it finds back to a chest behind the start.',
    positionals: [{ name: 'length', required: true, type: 'integer', min: 1 }],
    options: { back: { short: 'b', description: 'Come back to the start at the end' } },
    examples: ['mine 32', 'mine -b 64'],
});

// Slots count from 0: the first holds fuel, the others fill up with what the turtle digs. The last one depends on
// the turtle: 8 on a normal turtle, 15 on an advanced one, 24 on a netherite one.
const FUEL_SLOT = 0;
const LAST_SLOT = turtle.getInventorySize() - 1;
const MOVE_COST = 20;   // FE per block, the default

/** Burn one fuel item from the fuel slot in the burner and wait until its energy is in (a coal: 8 seconds). */
function refuel(): void {
    turtle.select(FUEL_SLOT);
    turtle.fillBurner(1);   // fails with ERR_TURTLE_NOT_FUEL if the slot holds no fuel
    turtle.burn();
    while (turtle.getBurner().burning) system.sleep(1);
}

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

function turnAround(): void {
    turtle.turnLeft();
    turtle.turnLeft();
}

function walk(steps: number): void {
    for (let i = 0; i < steps; i++) forward();
}

// Everything but the fuel into the chest in front.
function emptyIntoChest(): void {
    for (let slot = FUEL_SLOT + 1; slot <= LAST_SLOT; slot++) {
        turtle.select(slot);
        turtle.drop();
    }
    turtle.select(FUEL_SLOT);
}

// From `distance` blocks into the tunnel back to the chest behind the start, and on again.
function unload(distance: number): void {
    turnAround();
    walk(distance);
    emptyIntoChest();
    turnAround();
    walk(distance);
}

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let length = args.positionals.length;
    for (let done = 0; done < length; done++) {
        if (turtle.getEnergy() < MOVE_COST * (done + 2)) refuel();   // enough to go on and to come back
        turtle.dig();
        forward();
        turtle.digUp();
        if (turtle.getItemCount(LAST_SLOT) > 0) unload(done + 1);
    }
    if (args.get('back')) {
        turnAround();
        walk(length);
        emptyIntoChest();
    }
    console.log(`Dug ${length} blocks.`);
}
```

## The command line
`defineCommand` describes the command line, as in the [to-do list](../todo/command-line): `length` must be a whole
number of at least 1, `-b` is a flag. `mine --help` explains it, `mine` alone says what is missing.

## The inventory
A turtle has 9 slots on a normal turtle, 16 on an advanced one and 25 on a netherite one, counted from 0
(`getInventorySize()` says how many). What it digs goes into the selected slot, or the next one with room. The
program keeps slot 0 for fuel and checks the last slot after each block: once something is in it, the inventory is
nearly full. `unload` turns around, walks back to the start, `drop`s every slot but the fuel into the chest in front of
it, and walks back. It knows how far to go, because the tunnel is straight: `done + 1` blocks.

Keep fuel in slot 0: an empty slot 0 fills up with stone, and `fillBurner` then fails with `ERR_TURTLE_NOT_FUEL`.

## What you learnt
- A turtle's [inventory](../../api/turtle#select): `select`, [`getItemCount`](../../api/turtle#getItemCount),
  [`drop`](../../api/turtle#drop), [`getInventorySize`](../../api/turtle#getInventorySize), slots from 0.
- A program with a command line, as every program of the computer has.

Next: [knowing where it is](position).
