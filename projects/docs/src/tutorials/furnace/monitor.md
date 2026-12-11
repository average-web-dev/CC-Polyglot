<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 4. A status monitor
Place a monitor next to a modem of the network (or next to the computer) to see how the furnaces are doing: what each
one smelts, how much fuel it has left, and how many items came out so far.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Devices (`peripheral`) come to Lua with stage L4 of the Lua runtime. Until then this tutorial shows the TypeScript
version.
:::

</div>

```ts
import peripheral from 'peripheral';
import { ColorIndex, Term } from 'term';
import { TTY } from 'tty';

type Inventory = Device<PeripheralTypeMap['inventory']>;

// A furnace's slots, counted from 0: what it smelts, its fuel, the result.
const INPUT = 0;
const FUEL = 1;
const OUTPUT = 2;

const SMELTABLE = new Set(['minecraft:raw_iron', 'minecraft:raw_gold', 'minecraft:raw_copper', 'minecraft:sand']);
const FUELS = new Set(['minecraft:coal', 'minecraft:charcoal']);

let chest: Inventory | undefined;
let furnaces: Inventory[] = [];
let screen: Term | undefined;
let smelted = 0;

// Looks for the devices again: at the start, and whenever one comes or goes.
function findDevices(): void {
    [chest] = peripheral.find('inventory', (device) => device.types.includes('minecraft:chest'));
    furnaces = peripheral.find('inventory', (device) => device.types.includes('minecraft:furnace'));
    const [monitor] = peripheral.find('monitor');
    screen = monitor === undefined ? undefined : new Term(TTY.from(monitor.getTty()));
    console.log(`Feeding ${furnaces.length} furnaces from ${chest?.id ?? 'no chest'}.`);
}

function feed(chest: Inventory, furnace: Inventory): void {
    smelted += chest.pullItems(furnace.id, OUTPUT);   // the result back into the chest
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

// One line per furnace: what it smelts and how much fuel it has left.
function show(): void {
    if (screen === undefined) return;
    screen.setBackgroundColor(ColorIndex.BLACK);
    screen.clear();
    screen.setCursorPos({ x: 0, y: 0 });
    screen.setTextColor(ColorIndex.YELLOW);
    screen.print(`${furnaces.length} furnaces, ${smelted} items smelted`);
    for (const furnace of furnaces) {
        const slots = furnace.list();
        const input = slots.get(INPUT);
        const fuel = slots.get(FUEL)?.count ?? 0;
        screen.setTextColor(input === undefined ? ColorIndex.GRAY : ColorIndex.WHITE);
        const what = input === undefined ? 'idle' : `${input.count} × ${input.name.replace('minecraft:', '')}`;
        screen.write(`${furnace.id}: ${what}`);
        screen.setTextColor(fuel === 0 ? ColorIndex.RED : ColorIndex.LIME);
        screen.print(`, fuel ${fuel}`);
    }
}

findDevices();
peripheral.on('attach', findDevices);
peripheral.on('detach', findDevices);
setInterval(() => {
    round();
    show();
}, 5000);
```

## Drawing with Term
A monitor's screen is a terminal of its own (`monitor.getTty()`), and a `Term` draws on any terminal:
`setTextColor` and `setBackgroundColor` choose the colours (`ColorIndex.RED`, …), `setCursorPos({ x, y })` moves the
cursor (counting from 0), `write` writes text where the cursor is and `print` writes it and goes to the next line.
`clear` fills the screen with the background colour.

The program draws the whole screen anew after each round. That is simple and quick enough for a few lines; a screen
that changes often draws only what changed.

`monitor.setTextScale(0.5)` makes the text smaller, so more fits on a small monitor.

## What you learnt
- [`Term`](../../api/term) draws text and colours on the computer's screen or a monitor.
- [`ColorIndex`](../../api/term#ColorIndex) names the 16 colours.

Next: [running as a service](service).
