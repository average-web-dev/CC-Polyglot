<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 1. Finding the devices
A device is anything the computer can talk to: a monitor, a disk drive, and through wired modems the chests and
furnaces of the world. Each has an **id** that stays the same (`minecraft:chest_0`, `minecraft:furnace_2`) and a list
of **types**: its own (`minecraft:furnace`) and what it can do (`inventory`). Write `furnaced.js`:

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Devices (`peripheral`) come to Lua with stage L4 of the Lua runtime. Until then this tutorial shows the TypeScript
version.
:::

</div>

```ts
import peripheral from 'peripheral';

const furnaces = peripheral.find('inventory', (device) => device.types.includes('minecraft:furnace'));
const [chest] = peripheral.find('inventory', (device) => device.types.includes('minecraft:chest'));
if (chest === undefined) {
    console.error('furnaced: no chest found');
    process.exit(1);
}

console.log(`The chest: ${chest.id}`);
console.log(`The furnaces: ${furnaces.map((furnace) => furnace.id).join(', ')}`);
for (const [slot, item] of chest.list()) {
    console.log(`slot ${slot}: ${item.count} × ${item.name}`);
}
```

```sh
peripherals
./furnaced.js
```

`peripherals` lists every device the computer sees, with its id and types; `/dev` has a file for each.

## Finding by type
`peripheral.find('inventory', filter)` returns every device of the type `inventory` that `filter` accepts, ready to
use: its functions are the device's. Every block with slots is an `inventory`, so the filter looks at the more exact
type, `minecraft:chest` or `minecraft:furnace`. A device is also there by id: `peripheral.wrap('minecraft:chest_0')`.

## Slots
`chest.list()` returns the slots that hold something, as a `Map` from the slot number to the item (`name`, `count`).
Slots count from 0 in JavaScript (in Lua they will count from 1). A furnace has three: 0 is what it smelts, 1 its fuel,
2 the result.

The program has no `main`: its code runs at the top level, as in Node.js, which suits a program that only ever does
one thing.

## What you learnt
- [`peripheral.find`](../../api/peripheral#find) finds devices by type; the filter picks the ones you mean.
- A device has an id and types; an [`inventory`](../../api/devices/inventory) lists its slots with
  [`list`](../../api/devices/inventory#list).

Next: [moving items](moving).
