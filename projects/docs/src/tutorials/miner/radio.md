<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 4. Reporting by radio
A turtle deep underground is out of sight. Plug a wireless modem into it as a module (`equip`), and it can report after every
block; a wireless pocket computer shows the reports.

The turtle's program gets a `report` function, called after each block:

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Turtles come to Lua with stage L4 of the Lua runtime, and `storage`, `gps` and `rednet` with L5. Until then this
tutorial shows the TypeScript version. In Lua, slots will count from 1.
:::

</div>

```ts
import gps from 'gps/promises';
import os from 'os';
import rednet from 'rednet/promises';
import storage from 'storage';
import system from 'system';
import turtle from 'turtle';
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
const LAST_SLOT = turtle.getInventorySize() - 1;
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
// The ores found on the way, one line each in /var/lib/mine/finds.log.
const finds = storage.journal<{ ore: string; at: Position | null }>('mine/finds', { json: true, limit: 1000 });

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

async function newJob(length: number): Promise<Job> {
    let start = await gps.locate();   // null without GPS hosts in range
    let facing: Position | null = null;
    try {
        facing = turtle.getFacing();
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

function noteOres(state: Job): void {
    for (let block of [turtle.inspect(), turtle.inspectUp()]) {
        if (block !== null && block.name.endsWith('_ore')) {
            finds.append({ ore: block.name, at: positionAt(state, state.done + 1) });
        }
    }
}

// Tell every computer in range how far the tunnel is (protocol 'mine'; the watcher listens for it).
async function report(state: Job): Promise<void> {
    let energy = turtle.getEnergy();
    await rednet.broadcast({ name: os.hostname(), done: state.done, length: state.length, energy }, 'mine');
}

export async function main(argv: string[]): Promise<void> {
    let args = command.parse(argv);
    let length = args.positionals.length;
    let state = length !== undefined ? await newJob(length) : job.get();
    if (state === undefined) return command.fail('no tunnel to go on with: give a length');
    if (length === undefined) console.log(`Going on at block ${state.done + 1} of ${state.length}.`);

    while (state.done < state.length) {
        if (turtle.getEnergy() < MOVE_COST * (state.done + 2)) refuel();   // enough to go on and to come back
        noteOres(state);
        turtle.dig();
        forward();
        turtle.digUp();
        state.done++;
        job.set(state);
        await report(state);
        if (turtle.getItemCount(LAST_SLOT) > 0) unload(state.done);
    }
    if (args.get('back')) {
        turnAround();
        walk(state.length);
        emptyIntoChest();
    }
    job.delete();
    console.log(`Dug ${state.length} blocks, found ${finds.read().length} ores so far.`);
}
```

On the pocket computer, write `minewatch.js`:

```ts
import rednet from 'rednet/promises';

interface Report {
    name: string;
    done: number;
    length: number;
    energy: number;
}

export async function main(): Promise<void> {
    console.log('Waiting for turtles… (Ctrl+C ends)');
    while (true) {
        let received = await rednet.receive({ protocol: 'mine' });   // waits for the next report
        if (received === null) continue;
        let { name, done, length, energy } = received.message as Report;
        let distance = received.distance === null ? '' : `, ${Math.round(received.distance)} blocks away`;
        console.log(`${name} (#${received.sender}): ${done} of ${length}, ${energy} FE${distance}`);
    }
}
```

```sh
minewatch
```

## Rednet
`rednet` sends messages between computers over their modems: any value that JSON can hold, with a **protocol**, a
name that says what the message is about. `rednet.broadcast(message, protocol)` sends to every computer in range,
`rednet.send(id, message, protocol)` to one. The OS finds the modems itself; there is nothing to open.

`rednet.receive({ protocol: 'mine' })` waits for the next message of that protocol and returns it with the sender's
id and the distance in blocks. It returns a promise, so the watcher `await`s it in a loop; the loop runs until
<kbd>Ctrl</kbd>+<kbd>C</kbd>.

`os.hostname()` is the computer's name: set it on the turtle with `hostname miner-1`, so that the reports say which
turtle is speaking.

## What you learnt
- [`rednet.broadcast`](../../api/rednet#broadcast) and [`rednet.receive`](../../api/rednet#receive) send and receive
  messages with a protocol.
- A wireless modem reaches computers in range; a pocket computer is a computer in your hand.

Next: [orders from afar](remote).
