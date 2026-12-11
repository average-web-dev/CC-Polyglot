<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 3. Devices that come and go
Players break and place blocks, chunks unload, modems are switched off. A program that runs for days has to cope: it
looks for its devices again whenever one comes or goes, and a device that fails costs one furnace a round, not the
whole program.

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

let chest: Inventory | undefined;
let furnaces: Inventory[] = [];

// Looks for the devices again: at the start, and whenever one comes or goes.
function findDevices(): void {
    [chest] = peripheral.find('inventory', (device) => device.types.includes('minecraft:chest'));
    furnaces = peripheral.find('inventory', (device) => device.types.includes('minecraft:furnace'));
    console.log(`Feeding ${furnaces.length} furnaces from ${chest?.id ?? 'no chest'}.`);
}

function feed(chest: Inventory, furnace: Inventory): void {
    chest.pullItems(furnace.id, OUTPUT);   // the result back into the chest
    for (const [slot, item] of chest.list()) {
        if (SMELTABLE.has(item.name)) chest.pushItems(furnace.id, slot, 64, INPUT);
        else if (FUELS.has(item.name)) chest.pushItems(furnace.id, slot, 64, FUEL);
    }
}

function round(): void {
    if (chest === undefined) return;
    for (const furnace of furnaces) {
        try {
            feed(chest, furnace);
        } catch (err) {
            // A device that went away or failed: report it and go on with the others.
            console.error(`${furnace.id}: ${(err as Error).message}`);
        }
    }
}

findDevices();
peripheral.on('attach', findDevices);
peripheral.on('detach', findDevices);
setInterval(round, 5000);
```

## Attach and detach
`peripheral.on('attach', …)` is called whenever a device appears, `peripheral.on('detach', …)` whenever one goes away.
The program simply looks for all its devices again: that is cheap, and it cannot get out of step. While there is no
chest, a round does nothing.

## Errors that do not end the program
A call to a device that has just gone away fails with an error, and an error nobody catches ends the program. `round`
catches the error of each furnace, prints it on the error output, and carries on with the next one. Catch errors where
you know what to do with them, and only there: here, skipping a furnace for a round is the right answer.

## What you learnt
- [`peripheral.on`](../../api/peripheral#on) reports devices that come and go.
- `try` / `catch` around the work for one device keeps the rest going.

Next: [a status monitor](monitor).
