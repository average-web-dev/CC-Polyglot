// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// stripmine (/rom/lib/internal/stripmine) against a simulated world (stripmine-world.ts): the pattern and the routes,
// ores beside the tunnels and their veins, junk, sealing fluids, lava for fuel, unloading, and resuming after the
// computer stopped at any point of the job. Run by StdioLibraryTest.

import * as prelude from './prelude';
import {
    plan, Miner, newJob, World, W, makeWorld, memoryStore, OPTIONS,
    hooks, runJob, snapshot, restartPoints,
    breathe,
} from './stripmine-world';

const eq = prelude.eq;

// ── The pattern ─────────────────────────────────────────────────────────────────

{
    let pattern = { ...plan.DEFAULT_PATTERN, width: 4 };
    let at = (k: number) => { let e = plan.entrance(pattern, k); return `${e.x},${e.y}`; };
    eq([0, 1, 2, 3].map(at).join(' '), '0,0 2,2 4,0 6,2', 'the first band');
    eq([4, 5, 6, 7].map(at).join(' '), '6,6 4,4 2,6 0,4', 'the second band comes back, 4 higher');
    let down = { ...pattern, down: true };
    eq([4, 5].map((k) => { let e = plan.entrance(down, k); return `${e.x},${e.y}`; }).join(' '), '6,-2 4,-4', 'down');

    // Every block not looked at has looked-at blocks on all four sides (the default) / every block is looked at.
    let seen = (p: any, x: number, y: number) => [[0, 0], [1, 0], [-1, 0], [0, 1], [0, -1]].some(([dx, dy]) => {
        let tx = x - dx, ty = y - dy;
        if (tx % p.spacing !== 0) return false;
        return (((ty - (tx / p.spacing) * p.rise) % p.height) + p.height) % p.height === 0;
    });
    for (let x = 4; x < 20; x++) {
        for (let y = 4; y < 20; y++) {
            if (!seen(pattern, x, y)) {
                assert(seen(pattern, x + 1, y) && seen(pattern, x - 1, y) && seen(pattern, x, y + 1) && seen(pattern, x, y - 1),
                    `unseen block ${x},${y} has an unseen neighbour`);
            }
            assert(seen({ spacing: 1, rise: 2, height: 5 }, x, y), `full coverage misses ${x},${y}`);
        }
    }

    // Routes: out of a tunnel, down to the band's base, along it, up the next shaft.
    let legs = plan.route(pattern, { x: 2, y: 2, z: 5 }, { x: 4, y: 0, z: 0 });
    eq(legs.map((l: any) => `${l.axis}${l.to}`).join(' '), 'z0 y0 x4', 'route to the next tunnel');
    legs = plan.route(pattern, { x: 6, y: 6, z: 0 }, plan.START);
    eq(legs.map((l: any) => `${l.axis}${l.to}`).join(' '), 'y4 x0 y0', 'route home from the second band');
    eq(plan.routeLength(pattern, { x: 6, y: 6, z: 3 }, plan.START), 3 + 2 + 6 + 4, 'route length');
}

// ── A whole job ─────────────────────────────────────────────────────────────────

let clean = makeWorld();
let { outcome } = runJob(clean);
eq(outcome.kind, 'done', outcome.message);
eq(outcome.message, 'Done: 3 tunnels, 5 ore blocks');
eq(`${clean.pos.x},${clean.pos.y},${clean.pos.z}`, '0,0,0', 'back at the start');
eq(`${clean.facing.x},${clean.facing.z}`, '0,-1', 'facing as at the start');
{
    let chest = new Map(clean.chest.map((s) => [s.name, s.count]));
    // Three iron of the vein, one in the second tunnel's path, one beside the third tunnel; the coal.
    eq(chest.get('minecraft:raw_iron'), 5, 'iron in the chest');
    eq(chest.get('minecraft:coal'), 1, 'coal in the chest');
    eq(chest.has('minecraft:cobblestone'), false, 'no junk in the chest');
    eq(clean.dropped.get('minecraft:dirt'), 1, 'junk thrown away');
    eq(chest.has('minecraft:dirt'), false, 'no dirt in the chest');
    let kept = clean.slots.filter((s) => s?.name === 'minecraft:cobblestone');
    eq(kept.length, 1, 'one stack of cobblestone kept for sealing');
    eq(clean.slots[15]?.name, 'minecraft:bucket', 'the bucket is kept');
}
// The tunnels (logical x, y): (0, 0), (2, 2), (4, 0), each 6 long; the blocks between are untouched.
for (let z = 1; z <= 6; z++) {
    eq(clean.get(...W(0, 0, z)), undefined, `tunnel 1 at ${z}`);
    eq(clean.get(...W(2, 2, z)), undefined, `tunnel 2 at ${z}`);
    eq(clean.get(...W(4, 0, z)), undefined, `tunnel 3 at ${z}`);
    eq(clean.get(...W(3, 0, z)), 'minecraft:stone', `between the tunnels at ${z}`);
}
eq(clean.get(...W(0, 0, 7)), 'minecraft:stone', 'the tunnel is 6 long');
eq(clean.get(...W(1, -1, 4)), undefined, 'the vein was followed');
eq(clean.get(...W(-1, 0, 5)), undefined, 'the lava was collected');
eq(clean.get(...W(0, 1, 6)), 'minecraft:cobblestone', 'the water was sealed');
assert(clean.energy > 1000, 'refuelled from the lava');

// ── Restarting at any point ───────────────────────────────────────────────────────
// Stop the computer at many points of the job (before or after a turtle action took effect) and resume: the result
// is the same as without restarts.

{
    let expected = snapshot(clean);
    let points = 0;
    for (let at of restartPoints(clean)) {
        for (let before of [false, true]) {
            await breathe();
            let w = makeWorld();
            w.crashAt = at;
            w.crashBefore = before;
            let result = runJob(w);
            if (result.outcome.kind !== 'done') {
                let { pos, phase, frames, lastMove, lost, tunnel, reach, heading } = result.state;
                assert(false, `restart at action ${at}${before ? ' (before it)' : ''}: ${result.outcome.message}; `
                    + JSON.stringify({ pos, phase, frames, lastMove, lost, tunnel, reach, heading }));
            }
            let got = snapshot(w);
            if (got !== expected) {
                let a = expected.split(/[;|]/), b = got.split(/[;|]/);
                let missing = a.filter((x) => !b.includes(x)).slice(0, 8), extra = b.filter((x) => !a.includes(x)).slice(0, 8);
                assert(false, `restart at action ${at}${before ? ' (before it)' : ''}: expected ${missing.join(' ')}, got ${extra.join(' ')}`);
            }
            points++;
        }
    }
    assert(points >= 40, `restarted at ${points} points`);
}

{
    // The gametest's world (Turtle_Programs_Test.Stripmine, length 4, two tunnels), restarted after every action: a
    // small block of stone with air around it, bedrock two below the start.
    let gametestWorld = () => {
        let w = new World();
        for (let x = -2; x <= 6; x++) for (let y = -1; y <= 4; y++) for (let z = -1; z <= 6; z++) w.set(...W(x, y, z), 'minecraft:stone');
        for (let x = -2; x <= 6; x++) for (let z = -1; z <= 6; z++) w.set(...W(x, -2, z), 'minecraft:bedrock');
        w.set(...W(0, 0, 0), null);
        w.set(...W(0, 0, -1), 'minecraft:chest');
        w.set(...W(0, 0, 2), 'minecraft:dirt');
        w.set(...W(-1, 0, 2), 'minecraft:iron_ore');
        w.set(...W(1, 0, 3), 'minecraft:iron_ore');
        w.set(...W(1, -1, 3), 'minecraft:iron_ore');
        return w;
    };
    let options = { ...OPTIONS, length: 4, tunnels: 2 };
    let reference = gametestWorld();
    eq(runJob(reference, options).outcome.message, 'Done: 2 tunnels, 3 ore blocks', 'the gametest job');
    let expected = snapshot(reference);
    for (let at = 1; at <= reference.actions; at++) {
        for (let before of [false, true]) {
            await breathe();
            let w = gametestWorld();
            w.crashAt = at;
            w.crashBefore = before;
            let result = runJob(w, options);
            if (result.outcome.kind !== 'done') {
                let { pos, phase, frames, lastMove, lost, tunnel, reach, heading } = result.state;
                assert(false, `gametest world, restart at action ${at}${before ? ' (before it)' : ''}: ${result.outcome.message}; `
                    + JSON.stringify({ pos, phase, frames, lastMove, lost, tunnel, reach, heading }));
            }
            eq(snapshot(w), expected, `gametest world, restart at action ${at}${before ? ' (before it)' : ''}`);
        }
    }
}

{
    // A normal turtle's 9 slots: the same job, with the bucket kept in the last slot.
    let small = makeWorld(9);
    let { outcome: nine } = runJob(small);
    eq(nine.message, 'Done: 3 tunnels, 5 ore blocks', 'on 9 slots');
    eq(small.slots[8]?.name, 'minecraft:bucket', 'the bucket is kept on 9 slots');
    eq(`${small.pos.x},${small.pos.y},${small.pos.z}`, '0,0,0', 'back at the start on 9 slots');
}

// ── Stopping early ────────────────────────────────────────────────────────────────

{
    // Too little fuel for the job: it comes home and pauses; with fuel, --resume finishes it.
    let w = makeWorld();
    w.energy = 5;
    w.slots[15] = null;
    w.set(...W(0, -1, 2), 'minecraft:stone'); // no coal to burn on the way
    let store = memoryStore();
    let turtle = w.turtle();
    store.save(newJob(turtle, OPTIONS));
    let first = new Miner(turtle, store.load(), store, hooks).run();
    eq(first.kind, 'paused', first.message);
    eq(first.message, 'low fuel');
    eq(`${w.pos.x},${w.pos.y},${w.pos.z}`, '0,0,0', 'paused at the start');
    w.energy = 2000;
    let second = new Miner(turtle, store.load(), store, hooks).run();
    eq(second.kind, 'done', second.message);
}

{
    // The chest is full when the job comes home at the end: it pauses, and --resume unloads (and finishes).
    let w = makeWorld();
    w.chestFull = true;
    let store = memoryStore();
    let turtle = w.turtle();
    store.save(newJob(turtle, { ...OPTIONS, tunnels: 1 }));
    let first = new Miner(turtle, store.load(), store, hooks).run();
    eq(first.kind, 'paused', first.message);
    eq(first.message, 'the chest behind the start is full');
    w.chestFull = false;
    let second = new Miner(turtle, store.load(), store, hooks).run();
    eq(second.kind, 'done', second.message);
    eq(w.chest.find((stack) => stack.name === 'minecraft:raw_iron')?.count, 3, 'unloaded after the resume');
}

{
    // No end: tunnels until bedrock ends a band below.
    let w = makeWorld();
    let { outcome: endless } = runJob(w, { ...OPTIONS, tunnels: null, length: 3, pattern: { ...plan.DEFAULT_PATTERN, width: 2, down: true } });
    eq(endless.kind, 'done', endless.message);
    assert(/^Reached bedrock after 4 tunnels, \d+ ore blocks$/.test(endless.message), endless.message);
}

{
    // To the left, without veins: only the ore right beside the tunnel.
    let w = makeWorld();
    w.set(...W(-1, 0, 2), 'minecraft:iron_ore');
    w.set(...W(-2, 0, 2), 'minecraft:iron_ore');
    let { outcome: left } = runJob(w, { ...OPTIONS, tunnels: 1, left: true, veins: false });
    eq(left.kind, 'done', left.message);
    eq(w.get(...W(-1, 0, 2)), undefined, 'the ore beside the tunnel');
    eq(w.get(...W(-2, 0, 2)), 'minecraft:iron_ore', 'not the one behind it');
}
