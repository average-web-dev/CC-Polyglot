<!--
SPDX-FileCopyrightText: 2026 average-web-dev

SPDX-License-Identifier: MPL-2.0
-->

# 3. Knowing where it is
A long tunnel takes a while, and a server restarts, a chunk unloads, a player picks up the turtle. The program then
starts again from nothing, and `mine 64` would dig a new tunnel from wherever the turtle stands. This step keeps the
job in a file, so that `mine` without a length goes on where it stopped, and writes down every ore it passes, with its
position in the world where the turtle can tell.

<div class="lang-only" data-lang="lua">

::: info Not in Lua yet
Turtles come to Lua with stage L4 of the Lua runtime, and `storage`, `gps` and `rednet` with L5. Until then this
tutorial shows the TypeScript version. In Lua, slots will count from 1.
:::

</div>

```ts
import gps from 'gps/promises';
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

```sh
mine 64
mine
cat /var/lib/mine/finds.log
```

## A job that survives
`job` is a stored value ([`storage.open`](../../api/storage#open)), written after every block: how long the tunnel is
to be and how far it is. The program reads it when it is started without a length, and deletes it when the tunnel is
done. A value is written atomically, so a restart while writing leaves the old one or the new one.

One gap remains: a restart after the turtle moved and before the job was written leaves the job one block behind, and
the turtle then digs one block further than asked.

## Where in the world
Two things tell the turtle where it is:

- **GPS:** `gps.locate()` asks the GPS hosts in range and works out the position from the distances. It needs a
  wireless modem on the turtle and at least four hosts; [Setting up GPS](../../guide/gps) shows how. Without them it
  returns `null`.
- **The compass:** `turtle.getFacing()` says which way the turtle faces, as a vector (`{ x: 0, y: 0, z: -1 }` is north).
  It needs a compass or a wireless modem as a module, and throws `ERR_NO_COMPASS` otherwise.

With both, the start and the direction are known when the job begins, and every block of the tunnel has its position:
the start plus the direction times the distance. Without them, the finds are written without a position.

## A journal of finds
`finds` is a journal ([`storage.journal`](../../api/storage#journal)): a file to which lines are only ever added, here
one JSON object per ore. `inspect()` and `inspectUp()` look at the blocks in front and above before the turtle digs
them. A journal keeps its newest `limit` entries and cuts the file back now and then, so it never fills the disk.

`main` is `async` now, because `gps.locate` waits for the answers of the hosts: it returns a promise, and `await` waits
for it without blocking the computer.

## What you learnt
- [`storage.open`](../../api/storage#open) keeps a job across restarts;
  [`storage.journal`](../../api/storage#journal) collects records.
- [`gps.locate`](../../api/gps#locate) and [`turtle.getFacing`](../../api/turtle#getFacing) tell where the turtle is
  and where it goes.

Next: [reporting by radio](radio).
