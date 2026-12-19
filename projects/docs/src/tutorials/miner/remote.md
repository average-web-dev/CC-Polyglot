<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 5. Orders from afar
The last step turns the radio around: `minewatch stop` stops the turtle where it is (`mine` goes on later),
`minewatch home` calls it back to the chest, and `minewatch status` asks every turtle in range how it is doing, and gets
an answer at once, even while a turtle is busy digging.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Turtles come to Lua with stage L4 of the Lua runtime, and `storage`, `gps` and `rednet` with L5. Until then this
tutorial shows the TypeScript version. In Lua, slots will count from 1.
:::

</div>

```ts
import gps from 'gps/promises';
import os from 'os';
import rednet from 'rednet';
import rednetPromises from 'rednet/promises';
import storage from 'storage';
import systemPromises from 'system/promises';
import turtle from 'turtle/promises';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'mine',
    description: 'Dig a tunnel, 1 wide and 2 high, and bring what it finds back to a chest behind the start.',
    positionals: [{ name: 'length', type: 'integer', min: 1, description: 'Start a new tunnel (without: go on)' }],
    options: { back: { short: 'b', description: 'Come back to the start at the end' } },
    examples: ['mine 32', 'mine -b 64', 'mine'],
});

// Slots count from 0: the first holds fuel, the others fill up with what the turtle digs. The last one depends on
// the turtle: 8 on a normal turtle, 15 on an advanced one, 24 on a netherite one.
const FUEL_SLOT = 0;
const lastSlot = async (): Promise<number> => await turtle.getInventorySize() - 1;
const MOVE_COST = 20;   // FE per block, the default

interface Position {
    x: number;
    y: number;
    z: number;
}

// The job, kept in /var/lib/mine/job.json: it survives a restart of the turtle.
interface Job {
    length: number;
    done: number;
    // Where the tunnel starts and where it goes, if GPS and a compass (or wireless modem) tell.
    start: Position | null;
    facing: Position | null;
}

const job = storage.open<Job>('mine/job');

// What the pocket computer asked for: 'stop' (stay here; `mine` goes on later) or 'home' (come back and finish).
let request: 'stop' | 'home' | undefined;
// The ores found on the way, one line each in /var/lib/mine/finds.log.
const finds = storage.journal<{ ore: string; at: Position | null }>('mine/finds', { json: true, limit: 1000 });

/** Burn one fuel item from the fuel slot in the burner and wait until its energy is in (a coal: 8 seconds). */
async function refuel(): Promise<void> {
    await turtle.select(FUEL_SLOT);
    await turtle.fillBurner(1);   // fails with ERR_TURTLE_NOT_FUEL if the slot holds no fuel
    await turtle.burn();
    while ((await turtle.getBurner()).burning) await systemPromises.sleep(1);
}

async function forward(): Promise<void> {
    while (true) {
        try {
            await turtle.forward();
            return;
        } catch (err) {
            if ((err as { code?: string }).code !== 'ERR_TURTLE_OBSTRUCTED') throw err;
            if (!(await turtle.dig())) await turtle.attack();
        }
    }
}

async function turnAround(): Promise<void> {
    await turtle.turnLeft();
    await turtle.turnLeft();
}

async function walk(steps: number): Promise<void> {
    for (let i = 0; i < steps; i++) await forward();
}

// Everything but the fuel into the chest in front.
async function emptyIntoChest(): Promise<void> {
    const last = await lastSlot();
    for (let slot = FUEL_SLOT + 1; slot <= last; slot++) {
        await turtle.select(slot);
        await turtle.drop();
    }
    await turtle.select(FUEL_SLOT);
}

// From `distance` blocks into the tunnel back to the chest behind the start, and on again.
async function unload(distance: number): Promise<void> {
    await turnAround();
    await walk(distance);
    await emptyIntoChest();
    await turnAround();
    await walk(distance);
}

async function newJob(length: number): Promise<Job> {
    let start = await gps.locate();   // null without GPS hosts in range
    let facing: Position | null = null;
    try {
        facing = await turtle.getFacing();
    } catch {
        // No compass and no wireless modem: the turtle does not know where it faces.
    }
    return { length, done: 0, start, facing };
}

// The block `distance` blocks into the tunnel, if the job knows where the tunnel is.
function positionAt(state: Job, distance: number): Position | null {
    let { start, facing } = state;
    if (start === null || facing === null) return null;
    return { x: start.x + facing.x * distance, y: start.y, z: start.z + facing.z * distance };
}

async function noteOres(state: Job): Promise<void> {
    for (let block of [await turtle.inspect(), await turtle.inspectUp()]) {
        if (block !== null && block.name.endsWith('_ore')) {
            finds.append({ ore: block.name, at: positionAt(state, state.done + 1) });
        }
    }
}

async function progress(state: Job): Promise<object> {
    return { name: os.hostname(), done: state.done, length: state.length, energy: await turtle.getEnergy() };
}

// Tell every computer in range how far the tunnel is (protocol 'mine'; the watcher listens for it).
async function report(state: Job): Promise<void> {
    await rednetPromises.broadcast(await progress(state), 'mine');
}

export async function main(argv: string[]): Promise<void> {
    let args = command.parse(argv);
    let length = args.positionals.length;
    let state = length !== undefined ? await newJob(length) : job.get();
    if (state === undefined) return command.fail('no tunnel to go on with: give a length');
    if (length === undefined) console.log(`Going on at block ${state.done + 1} of ${state.length}.`);

    // Runs whenever a message comes, also while the turtle is busy digging or moving.
    let current = state;
    let onMessage = async ({ sender, message, protocol }: rednet.Message) => {
        if (protocol !== 'mine-control') return;
        if (message === 'stop' || message === 'home') request = message;
        else if (message === 'status') await rednetPromises.send(sender, await progress(current), 'mine');
    };
    rednet.on('message', onMessage);

    while (state.done < state.length && request === undefined) {
        if (await turtle.getEnergy() < MOVE_COST * (state.done + 2)) {
            await refuel();   // enough to go on and to come back
        }
        await noteOres(state);
        await turtle.dig();
        await forward();
        await turtle.digUp();
        state.done++;
        job.set(state);
        await report(state);
        if (await turtle.getItemCount(await lastSlot()) > 0) await unload(state.done);
    }
    rednet.off('message', onMessage);

    if (request === 'stop') {
        console.log(`Stopped at block ${state.done}; run mine to go on.`);
        return;
    }
    if (args.get('back') || request === 'home') {
        await turnAround();
        await walk(state.done);
        await emptyIntoChest();
    }
    job.delete();
    console.log(`Dug ${state.done} blocks, found ${finds.read().length} ores so far.`);
}
```

And the watcher, with requests:

```ts
import type { Message } from 'rednet';
import rednet from 'rednet/promises';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'minewatch',
    description: 'Show what the mining turtles in range report, or send them a request.',
    positionals: [{ name: 'request', choices: ['stop', 'home', 'status'] }],
    examples: ['minewatch', 'minewatch stop', 'minewatch status'],
});

interface Report {
    name: string;
    done: number;
    length: number;
    energy: number;
}

function show(received: Message): void {
    let { name, done, length, energy } = received.message as Report;
    let distance = received.distance === null ? '' : `, ${Math.round(received.distance)} blocks away`;
    console.log(`${name} (#${received.sender}): ${done} of ${length}, ${energy} FE${distance}`);
}

export async function main(argv: string[]): Promise<void> {
    let request = command.parse(argv).positionals.request;
    if (request !== undefined) {
        await rednet.broadcast(request, 'mine-control');
        if (request !== 'status') return;
        // The answers of every turtle that heard it, for two seconds.
        while (true) {
            let received = await rednet.receive({ protocol: 'mine', timeout: 2 });
            if (received === null) return;
            show(received);
        }
    }
    console.log('Waiting for turtles… (Ctrl+C ends)');
    while (true) {
        let received = await rednet.receive({ protocol: 'mine' });   // waits for the next report
        if (received !== null) show(received);
    }
}
```

```sh
minewatch status
minewatch stop
minewatch home
```

## Listening while working
In the previous steps, `turtle.dig()` blocks the whole program until the block is broken: a listener for messages
could only run between two actions. `turtle/promises` has the same actions, but each returns a promise. While the
turtle digs, the program is free: the listener of `rednet.on('message', …)` runs as soon as a message comes, and a
`status` request gets its answer at once.

The work itself still goes one action after the other: each `await` waits for the action before the next starts. The
loop checks `request` after every block and stops when the pocket computer asked for it. A listener that stays
registered would keep the program running, so `main` removes it with `rednet.off` when the work is done.

## Stop and home
`stop` leaves the job as it is: the turtle stays in the tunnel, and `mine` goes on later. `home` walks back to the
chest, empties the inventory, and finishes the job.

## What you learnt
- [`turtle/promises`](../../api/turtle) does the same as `turtle`, without blocking the program.
- [`rednet.on`](../../api/rednet#on) handles messages while the program works.
- With `await`, the order of the work stays as it was; only the waiting is shared.

That is the whole program. From here, try a wider tunnel, side tunnels every few blocks (a strip mine; the turtle's own
`stripmine` program does that), or several turtles reporting to one monitor.
