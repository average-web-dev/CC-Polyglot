<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 6. Settings that change
The service takes the first chest it finds and does a round every five seconds. With two chests on the network, or a
lot of furnaces, you want to choose, without stopping the service and editing the program:

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Devices (`peripheral`) come to Lua with stage L4 of the Lua runtime. Until then this tutorial shows the TypeScript
version.
:::

</div>

```ts
import config from 'config';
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

// Kept in /etc/furnaced.json; `config set furnaced.<key> <value>` changes them while the service runs.
const settings = config.define('furnaced', {
    chest: { type: 'string', default: '', description: 'The id of the chest to use (empty: the first one found)' },
    interval: { type: 'number', min: 1, default: 5, description: 'Seconds between two rounds' },
});

let chest: Inventory | undefined;
let furnaces: Inventory[] = [];
let screen: Term | undefined;
let smelted = 0;

// Looks for the devices again: at the start, and whenever one comes or goes.
function findDevices(): void {
    const wanted = settings.get('chest');
    [chest] = peripheral.find('inventory', (device) =>
        device.types.includes('minecraft:chest') && (wanted === '' || device.id === wanted));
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
function work(): void {
    round();
    show();
}

let timer = setInterval(work, settings.get('interval') * 1000);
settings.on('change', ({ key }) => {
    if (key === 'interval') {
        clearInterval(timer);
        timer = setInterval(work, settings.get('interval') * 1000);
    } else {
        findDevices();
    }
});
```

```sh
config set furnaced.chest minecraft:chest_3
config set furnaced.interval 10
config unset furnaced.chest
```

## Reacting to a change
`settings.get(key)` reads the file every time, so the next call sees a change. A value used once at the start, such as
the interval of a timer, has to be applied anew: `settings.on('change', …)` is called whenever a value of the settings
changes, here or from another program such as `config`, with the `key` that changed. The service starts a new timer for
a new interval and looks for its devices again for a new chest.

The [to-do list](../todo/config) explains `config.define` itself.

## What you learnt
- [`settings.on('change')`](../../api/config#Config.on) tells a running program about new settings.
- A service is set up once and then changed from the shell, without stopping it.

That is the whole program. From here, try smelting into a second chest, reporting empty fuel with a speaker, or
keeping a count of the items smelted per day with `storage`.
