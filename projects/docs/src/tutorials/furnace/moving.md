<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 2. Moving items
Now the program does its job: every five seconds, it takes the results out of each furnace and fills it up with what
there is to smelt and to burn.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Devices (`peripheral`) come to Lua with stage L4 of the Lua runtime. Until then this tutorial shows the TypeScript
version.
:::

</div>

```ts
import peripheral from 'peripheral';

type Inventory = Device<PeripheralTypeMap['inventory']>;

// A furnace's slots, counted from 0: what it smelts, its fuel, the result.
const INPUT = 0;
const FUEL = 1;
const OUTPUT = 2;

const SMELTABLE = new Set(['minecraft:raw_iron', 'minecraft:raw_gold', 'minecraft:raw_copper', 'minecraft:sand']);
const FUELS = new Set(['minecraft:coal', 'minecraft:charcoal']);

function findChest(): Inventory {
    const [chest] = peripheral.find('inventory', (device) => device.types.includes('minecraft:chest'));
    if (chest === undefined) {
        console.error('furnaced: no chest found');
        process.exit(1);
    }
    return chest;
}

const chest = findChest();
const furnaces = peripheral.find('inventory', (device) => device.types.includes('minecraft:furnace'));

function feed(furnace: Inventory): void {
    chest.pullItems(furnace.id, OUTPUT);   // the result back into the chest
    for (const [slot, item] of chest.list()) {
        if (SMELTABLE.has(item.name)) chest.pushItems(furnace.id, slot, 64, INPUT);
        else if (FUELS.has(item.name)) chest.pushItems(furnace.id, slot, 64, FUEL);
    }
}

function round(): void {
    for (const furnace of furnaces) feed(furnace);
}

console.log(`Feeding ${furnaces.length} furnaces from ${chest.id}.`);
round();
setInterval(round, 5000);
```

## Push and pull
`chest.pushItems(furnace.id, slot, 64, INPUT)` moves up to 64 items from a slot of the chest into the furnace's input
slot and returns how many it moved. The furnace takes only what fits: nothing if its slot holds something else, the
rest of the stack if it is nearly full. `chest.pullItems(furnace.id, OUTPUT)` is the other way round, from the furnace
into the chest. Both name the other device by its id, and both must be on the same network of cable.

## A round every few seconds
`setInterval(round, 5000)` runs a round every five seconds, for as long as the program runs: the timer keeps it alive.
The first `round()` runs at once, so you need not wait for the first one. <kbd>Ctrl</kbd>+<kbd>C</kbd> ends the program.

The program finds its devices once, at the start: a furnace added later is not fed until it is started again, and a
furnace taken away makes the next round fail. The next step deals with that.

## What you learnt
- [`pushItems`](../../api/devices/inventory#pushItems) and [`pullItems`](../../api/devices/inventory#pullItems) move
  items between devices.
- A [`setInterval`](../../api/timers#setInterval) timer repeats work and keeps the program running.

Next: [devices that come and go](robust).
