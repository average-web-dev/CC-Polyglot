// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// stripmine (/rom/lib/internal/stripmine) against a simulated world: the pattern and the routes, ores beside the
// tunnels and their veins, junk, sealing fluids, lava for fuel, unloading, and resuming after the computer stopped at
// any point of the job; shulker boxes (internal/turtle_stash) on a free side, several of them, and swapped with the pickaxe
// when no side is free. Run by StdioLibraryTest.

import * as prelude from './prelude';

// ROM internals are required, not imported: an import would pull the ROM source into the test program (so no types).
const plan = require('/rom/lib/internal/stripmine/plan') as any;
const { Miner, newJob, DEFAULT_ORES, DEFAULT_JUNK } = require('/rom/lib/internal/stripmine/miner') as any;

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

// ── A simulated world ─────────────────────────────────────────────────────────────

/** The computer stopped (a server restart): thrown by the fake turtle in the middle of the job. */
class Crash extends Error {}

interface Block { name: string; tags: Record<string, boolean>; state: Record<string, string | number | boolean> }
interface Stack { name: string; count: number; contents?: (Stack | null)[] }

const BLOCKS: Record<string, { tags: string[]; drop?: string; fluid?: boolean; unbreakable?: boolean }> = {
    'minecraft:stone': { tags: ['c:stones'], drop: 'minecraft:cobblestone' },
    'minecraft:cobblestone': { tags: [], drop: 'minecraft:cobblestone' },
    'minecraft:iron_ore': { tags: ['c:ores'], drop: 'minecraft:raw_iron' },
    'minecraft:coal_ore': { tags: ['c:ores'], drop: 'minecraft:coal' },
    'minecraft:dirt': { tags: ['minecraft:dirt'], drop: 'minecraft:dirt' },
    'minecraft:bedrock': { tags: [], unbreakable: true },
    'minecraft:chest': { tags: [] },
    'minecraft:lava': { tags: [], fluid: true },
    'minecraft:water': { tags: [], fluid: true },
};
const ITEM_TAGS: Record<string, string[]> = {
    'minecraft:cobblestone': ['c:cobblestones'], 'minecraft:dirt': ['minecraft:dirt'],
    'minecraft:raw_iron': ['c:raw_materials'], 'minecraft:coal': [], 'minecraft:diamond_pickaxe': ['minecraft:pickaxes'],
};
const PICKAXE = 'minecraft:diamond_pickaxe';
const MODEM = 'cc_polyglot:wireless_modem_normal';
const isBox = (name: string) => /shulker_box$/.test(name);
/** What a box's item detail says about its contents (the real `nbt` is a hash of the components). */
const boxNbt = (stack: Stack) => stack.contents?.some((s) => s !== null) ? `box:${JSON.stringify(stack.contents)}` : undefined;
const FUEL: Record<string, number> = { 'minecraft:coal': 80, 'minecraft:lava_bucket': 1000 };
const MAX_STACK = (name: string) => name.endsWith('bucket') ? 1 : 64;

function tagSet(tags: string[]): Record<string, boolean> {
    let set: Record<string, boolean> = {};
    for (let tag of tags) set[tag] = true;
    return set;
}

/**
 * A world (blocks by "x,y,z" in world coordinates) with a turtle at 0,0,0 facing north (-z). The turtle's moves cost
 * 1 energy. `crashAt` makes the n-th world-changing call (counted by `actions`) throw Crash, before or after its effect.
 */
class World {
    blocks = new Map<string, string>();
    chest: Stack[] = [];
    dropped = new Map<string, number>();
    pos = { x: 0, y: 0, z: 0 };
    facing = { x: 0, z: -1 };
    energy = 2000;
    slots: (Stack | null)[] = new Array(16).fill(null);
    selected = 1;
    actions = 0;
    crashAt = -1;
    crashBefore = false;
    chestFull = false;
    left: Stack | null = null;
    right: Stack | null = null;
    boxSize = 27;
    /** Stacks moved between a box and the turtle, and equips. */
    boxMoves = 0;
    equips = 0;

    set(x: number, y: number, z: number, name: string | null): void {
        if (name === null) this.blocks.delete(`${x},${y},${z}`);
        else this.blocks.set(`${x},${y},${z}`, name);
    }

    get(x: number, y: number, z: number): string | undefined {
        return this.blocks.get(`${x},${y},${z}`);
    }

    /** A world-changing call: counts it and crashes there if asked. */
    act<T>(effect: () => T): T {
        this.actions++;
        if (this.actions === this.crashAt && this.crashBefore) throw new Crash();
        let result = effect();
        if (this.actions === this.crashAt) throw new Crash();
        return result;
    }

    target(dir: 'f' | 'u' | 'd'): [number, number, number] {
        let { x, y, z } = this.pos;
        return dir === 'u' ? [x, y + 1, z] : dir === 'd' ? [x, y - 1, z] : [x + this.facing.x, y, z + this.facing.z];
    }

    store(name: string, count = 1): void {
        for (let i = 0; i < 16 && count > 0; i++) {
            let slot = (this.selected - 1 + i) % 16;
            let stack = this.slots[slot];
            if (stack === null) {
                let n = Math.min(count, MAX_STACK(name));
                this.slots[slot] = { name, count: n };
                count -= n;
            } else if (stack.name === name && stack.count < MAX_STACK(name)) {
                let n = Math.min(count, MAX_STACK(name) - stack.count);
                stack.count += n;
                count -= n;
            }
        }
        if (count > 0) this.dropped.set(name, (this.dropped.get(name) ?? 0) + count);
    }

    /** The `turtle_equipment` device of a box equipped on `side`. */
    device(side: 'left' | 'right'): unknown {
        let w = this;
        let box = () => {
            let stack = w[side];
            if (stack === null || !isBox(stack.name)) throw new Error('No such device');
            return stack.contents ??= new Array(w.boxSize).fill(null);
        };
        if (w[side] === null || !isBox(w[side]!.name)) return undefined;
        let move = (from: (Stack | null)[], i: number, to: (Stack | null)[], j: number | undefined, limit: number) => w.act(() => {
            let stack = from[i];
            if (stack === undefined || (j !== undefined && to[j] === undefined)) throw new Error('Slot out of range');
            if (stack === null || (to !== w.slots && isBox(stack.name))) return 0;
            let moved = 0;
            for (let t of j === undefined ? to.keys() : [j]) {
                let target = to[t];
                let room = target === null ? MAX_STACK(stack.name) : target.name === stack.name && !isBox(stack.name) ? MAX_STACK(stack.name) - target.count : 0;
                let n = Math.min(room, limit - moved, stack.count);
                if (n <= 0) continue;
                if (target === null) to[t] = { ...stack, count: n };
                else target.count += n;
                stack.count -= n;
                moved += n;
            }
            if (stack.count === 0) from[i] = null;
            if (moved > 0) w.boxMoves++;
            return moved;
        });
        return {
            size: () => w.boxSize,
            list: () => {
                let list: Record<number, Stack> = {};
                box().forEach((stack, i) => { if (stack !== null) list[i + 1] = { name: stack.name, count: stack.count }; });
                return list;
            },
            pushItemsToTurtle: (from: number, limit = 64, to?: number) => move(box(), from - 1, w.slots, to === undefined ? undefined : to - 1, limit),
            pullItemsFromTurtle: (from = w.selected, limit = 64, to?: number) => move(w.slots, from - 1, box(), to === undefined ? undefined : to - 1, limit),
        };
    }

    turtle(): TurtleModule {
        let w = this;
        // A failure in the world (D9): an Error with the code, as the native turtle throws it.
        let fail = (code: string, message: string): never => { throw Object.assign(new Error(message), { code }); };
        let solid = (name: string | undefined) => name !== undefined && !BLOCKS[name].fluid;
        let moveTo = (dir: 'f' | 'u' | 'd') => w.act(() => {
            let [x, y, z] = w.target(dir);
            if (solid(w.get(x, y, z))) return fail('ERR_TURTLE_OBSTRUCTED', 'Movement obstructed');
            if (w.energy < 1) return fail('ERR_TURTLE_NO_FUEL', 'Out of fuel');
            w.energy--;
            w.set(x, y, z, null);
            w.pos = { x, y, z };
            return true;
        });
        let dig = (dir: 'f' | 'u' | 'd') => w.act(() => {
            let [x, y, z] = w.target(dir);
            let name = w.get(x, y, z);
            if (!solid(name)) return false;
            if (BLOCKS[name!].unbreakable) return fail('ERR_TURTLE_UNBREAKABLE', 'Cannot break unbreakable block');
            w.set(x, y, z, null);
            if (BLOCKS[name!].drop) w.store(BLOCKS[name!].drop!);
            return true;
        });
        let inspect = (dir: 'f' | 'u' | 'd'): BlockDetail | null => {
            let name = w.get(...w.target(dir));
            if (name === undefined) return null;
            let block: Block = {
                name, state: BLOCKS[name].fluid ? { level: 0 } : {},
                tags: tagSet(BLOCKS[name].tags),
            };
            return block as BlockDetail;
        };
        let place = (dir: 'f' | 'u' | 'd') => w.act(() => {
            let [x, y, z] = w.target(dir);
            let stack = w.slots[w.selected - 1];
            let name = w.get(x, y, z);
            if (stack === null) return false;
            if (solid(name)) return fail('ERR_TURTLE_OBSTRUCTED', 'Cannot place block here');
            if (stack.name === 'minecraft:bucket') {
                if (name !== 'minecraft:lava') return false;
                w.set(x, y, z, null);
                stack.name = 'minecraft:lava_bucket';
                return true;
            }
            w.set(x, y, z, stack.name);
            if (--stack.count === 0) w.slots[w.selected - 1] = null;
            return true;
        });
        let drop = (dir: 'f' | 'u' | 'd') => w.act(() => {
            let stack = w.slots[w.selected - 1];
            if (stack === null) return 0;
            let [x, y, z] = w.target(dir);
            if (w.get(x, y, z) === 'minecraft:chest') {
                if (w.chestFull) return fail('ERR_TURTLE_NO_SPACE', 'No space for items');
                let existing = w.chest.find((s) => s.name === stack!.name);
                if (existing) existing.count += stack.count;
                else w.chest.push({ ...stack });
            } else {
                w.dropped.set(stack.name, (w.dropped.get(stack.name) ?? 0) + stack.count);
            }
            w.slots[w.selected - 1] = null;
            return stack.count;
        });
        let detail = (stack: Stack | null, detailed: boolean) => {
            if (stack === null) return null;
            let nbt = boxNbt(stack);
            let basic = { name: stack.name, count: stack.count, ...(nbt === undefined ? {} : { nbt }) };
            return detailed ? { ...basic, tags: tagSet(ITEM_TAGS[stack.name] ?? []) } : basic;
        };
        let equip = (side: 'left' | 'right') => w.act(() => {
            let stack = w.slots[w.selected - 1];
            w.slots[w.selected - 1] = w[side];
            w[side] = stack;
            w.equips++;
            return true;
        });
        let turn = (right: boolean) => w.act(() => {
            let { x, z } = w.facing;
            w.facing = right ? { x: -z, z: x } : { x: z, z: -x };
            return true;
        });
        let api = {
            isEnergyNeeded: () => true,
            getEnergy: () => w.energy,
            getEnergyCapacity: () => 20000,
            getEnergyPerMovement: () => 1,
            refuel: (count = 64) => w.act(() => {
                let stack = w.slots[w.selected - 1];
                if (stack === null || FUEL[stack.name] === undefined) return fail('ERR_TURTLE_NOT_FUEL', 'Items not combustible');
                let n = Math.min(count, stack.count);
                w.energy += n * FUEL[stack.name];
                stack.count -= n;
                if (stack.count === 0) w.slots[w.selected - 1] = null;
                if (stack.name === 'minecraft:lava_bucket' && n > 0) w.store('minecraft:bucket');
                return true;
            }),
            turnLeft: () => turn(false),
            turnRight: () => turn(true),
            forward: () => moveTo('f'), up: () => moveTo('u'), down: () => moveTo('d'),
            dig: () => dig('f'), digUp: () => dig('u'), digDown: () => dig('d'),
            detect: () => solid(w.get(...w.target('f'))),
            detectUp: () => solid(w.get(...w.target('u'))),
            detectDown: () => solid(w.get(...w.target('d'))),
            inspect: () => inspect('f'), inspectUp: () => inspect('u'), inspectDown: () => inspect('d'),
            place: () => place('f'), placeUp: () => place('u'), placeDown: () => place('d'),
            drop: () => drop('f'),
            attack: () => false, attackUp: () => false, attackDown: () => false,
            select: (slot: number) => { w.selected = slot; },
            getSelectedSlot: () => w.selected,
            getItemCount: (slot = w.selected) => w.slots[slot - 1]?.count ?? 0,
            getItemSpace: (slot = w.selected) => {
                let stack = w.slots[slot - 1];
                return stack === null ? 64 : MAX_STACK(stack.name) - stack.count;
            },
            getItemDetail: (slot = w.selected, detailed = false) => detail(w.slots[slot - 1], detailed),
            getEquippedLeft: () => detail(w.left, true),
            getEquippedRight: () => detail(w.right, true),
            isMiningTool: (at: 'left' | 'right' | number) =>
                (typeof at === 'number' ? w.slots[at - 1] : w[at])?.name === PICKAXE,
            equipLeft: () => equip('left'),
            equipRight: () => equip('right'),
            transferTo: (slot: number, count = 64) => w.act(() => {
                let from = w.slots[w.selected - 1];
                if (from === null) return 0;
                let to = w.slots[slot - 1];
                if (to !== null && to.name !== from.name) return fail('ERR_TURTLE_NO_SPACE', 'No space for items');
                let n = Math.min(count, from.count, MAX_STACK(from.name) - (to?.count ?? 0));
                if (to === null) w.slots[slot - 1] = { name: from.name, count: n };
                else to.count += n;
                from.count -= n;
                if (from.count === 0) w.slots[w.selected - 1] = null;
                return n;
            }),
        };
        return api as unknown as TurtleModule;
    }
}

/** Logical stripmine coordinates (x right, y up, z ahead) → the world's: the turtle starts facing north. */
const W = (x: number, y: number, z: number): [number, number, number] => [x, y, -z];

/** Solid stone around the job's area, a chest behind the start, bedrock deep down, and a few features. */
function makeWorld(): World {
    let w = new World();
    for (let x = -3; x <= 10; x++) for (let y = -6; y <= 6; y++) for (let z = 0; z <= 8; z++) w.set(...W(x, y, z), 'minecraft:stone');
    w.set(...W(0, 0, 0), null); // the turtle
    w.set(...W(0, 0, -1), 'minecraft:chest');
    for (let x = -3; x <= 10; x++) for (let z = 0; z <= 8; z++) w.set(...W(x, -7, z), 'minecraft:bedrock');
    // A vein of iron starting beside tunnel 0 (x = 0) and leading away from it, out of its cross.
    w.set(...W(1, 0, 3), 'minecraft:iron_ore');
    w.set(...W(1, -1, 3), 'minecraft:iron_ore');
    w.set(...W(1, -1, 4), 'minecraft:iron_ore');
    // Coal below tunnel 0, lava (a source) left of it, water above it.
    w.set(...W(0, -1, 2), 'minecraft:coal_ore');
    w.set(...W(-1, 0, 5), 'minecraft:lava');
    w.set(...W(0, 1, 6), 'minecraft:water');
    // Iron in the second tunnel's path and beside the third.
    w.set(...W(2, 2, 2), 'minecraft:iron_ore');
    w.set(...W(4, 1, 3), 'minecraft:iron_ore');
    // Dirt in the first tunnel's path, after some cobblestone: junk beyond the kept stack.
    w.set(...W(0, 0, 4), 'minecraft:dirt');
    w.slots[15] = { name: 'minecraft:bucket', count: 1 };
    return w;
}

function memoryStore() {
    let text: string | undefined;
    return {
        load: () => text === undefined ? undefined : JSON.parse(text),
        save: (value: unknown) => { text = JSON.stringify(value); },
        clear: () => { text = undefined; },
    };
}

const OPTIONS: { [key: string]: unknown; tunnels: number | null } = {
    length: 6, tunnels: 3, pattern: { ...plan.DEFAULT_PATTERN }, left: false, ores: [...DEFAULT_ORES],
    junk: [...DEFAULT_JUNK], veins: true, autostart: false,
};
const hooks = { log: () => undefined, wait: () => undefined };

/** Run a job to its end, restarting it after every crash; returns the outcome and how many restarts it took. */
function runJob(w: World, options = OPTIONS): { outcome: any; restarts: number; state: any } {
    let store = memoryStore();
    let turtle = w.turtle();
    let state = newJob(turtle, options);
    store.save(state);
    let restarts = 0;
    for (;;) {
        try {
            let outcome = new Miner(turtle, store.load(), store, { ...hooks, device: (side: 'left' | 'right') => w.device(side) }).run();
            return { outcome, restarts, state: store.load() };
        } catch (error) {
            if (!(error instanceof Crash)) throw error;
            restarts++;
            w.crashAt = -1;
        }
    }
}

/** What a job left behind: the world's blocks, the chest, the turtle. */
function snapshot(w: World): string {
    let blocks = [...w.blocks.entries()].sort().map(([k, v]) => `${k}=${v}`).join(';');
    return `${blocks}|${chestText(w)}|${w.pos.x},${w.pos.y},${w.pos.z}|${w.facing.x},${w.facing.z}`;
}

function chestText(w: World): string {
    return w.chest.slice().sort((a, b) => a.name < b.name ? -1 : 1).map((s) => `${s.name}×${s.count}`).join(',');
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
    let total = clean.actions;
    let expected = snapshot(clean);
    let points = 0;
    for (let at = 1; at <= total; at += Math.max(1, Math.floor(total / 40))) {
        for (let before of [false, true]) {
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

// ── Shulker boxes ─────────────────────────────────────────────────────────────────

const box = (contents?: (Stack | null)[]): Stack => ({ name: 'minecraft:shulker_box', count: 1, ...(contents ? { contents } : {}) });
const isEmptyBox = (stack: Stack | null) => stack !== null && isBox(stack.name) && !(stack.contents ?? []).some((s) => s !== null);

{
    // A box beside the pickaxe: what is mined goes into it and from there into the chest; the box stays, empty.
    let w = makeWorld();
    w.left = { name: PICKAXE, count: 1 };
    w.right = box();
    let { outcome } = runJob(w);
    eq(outcome.message, 'Done: 3 tunnels, 5 ore blocks');
    eq(chestText(w), chestText(clean), 'the chest holds what it holds without a box');
    assert(w.boxMoves > 0, 'the ores went through the box');
    assert(isEmptyBox(w.right), 'the box is equipped and empty at the end');
    eq(w.left?.name, PICKAXE);
    eq(w.equips, 0, 'nothing was swapped');
}

{
    // Boxes of one slot: the equipped one, a carried one with iron (filled first) and an empty one, one after another.
    let w = makeWorld();
    w.boxSize = 1;
    w.left = { name: PICKAXE, count: 1 };
    w.right = box();
    w.slots[11] = box();
    w.slots[12] = box([{ name: 'minecraft:raw_iron', count: 2 }]);
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:raw_iron'), 5 + 2, 'the iron, also the iron of the carried box');
    eq(chest.get('minecraft:coal'), 1, 'the coal');
    assert(w.equips >= 2, `the boxes were swapped (${w.equips} equips)`);
    let boxes = [w.right, ...w.slots].filter((s) => s !== null && isBox(s.name));
    eq(boxes.length, 3, 'all three boxes are still there');
    assert(boxes.every(isEmptyBox), 'all of them empty');
}

/** No free side (a modem beside the pickaxe), one box carried and the inventory nearly full of diamonds. */
function swapWorld(): World {
    let w = makeWorld();
    w.left = { name: PICKAXE, count: 1 };
    w.right = { name: MODEM, count: 1 };
    for (let slot = 0; slot < 12; slot++) w.slots[slot] = { name: 'minecraft:diamond', count: 1 };
    w.slots[13] = box();
    return w;
}

{
    // The pickaxe comes off for a moment once the inventory is full, a box takes its place, and it goes back on.
    let w = swapWorld();
    let { outcome } = runJob(w);
    eq(outcome.message, 'Done: 3 tunnels, 5 ore blocks');
    eq(w.left?.name, PICKAXE, 'the pickaxe is back');
    eq(w.right?.name, MODEM, 'the modem stayed');
    assert(w.equips >= 2, `the pickaxe was swapped (${w.equips} equips)`);
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:diamond'), 12, 'the diamonds went through the box into the chest');
    eq(chest.get('minecraft:raw_iron'), 5);
    assert(w.slots.some(isEmptyBox), 'the box is carried again, empty');

    // Restarts at any point (in the middle of a swap too) end the same way.
    let expected = snapshot(w);
    let points = 0;
    for (let at = 1; at <= w.actions; at += Math.max(1, Math.floor(w.actions / 40))) {
        for (let before of [false, true]) {
            let r = swapWorld();
            r.crashAt = at;
            r.crashBefore = before;
            let result = runJob(r);
            let where = `swap world, restart at action ${at}${before ? ' (before it)' : ''}`;
            eq(result.outcome.kind, 'done', `${where}: ${result.outcome.message}`);
            eq(r.left?.name, PICKAXE, `${where}: the pickaxe`);
            eq(snapshot(r), expected, where);
            points++;
        }
    }
    assert(points >= 40, `restarted at ${points} points`);
}

{
    // Swapping with boxes of one slot: the diamonds fill the first box, the next takes the rest; at the chest the full
    // box is emptied too.
    let w = swapWorld();
    w.boxSize = 1;
    w.slots[12] = box();
    let { outcome } = runJob(w);
    eq(outcome.kind, 'done', outcome.message);
    let chest = new Map(w.chest.map((s) => [s.name, s.count]));
    eq(chest.get('minecraft:diamond'), 12, 'the diamonds of the full box');
    eq(chest.get('minecraft:raw_iron'), 5);
    eq(w.left?.name, PICKAXE, 'the pickaxe is back');
    eq(w.slots.filter(isEmptyBox).length, 2, 'both boxes are carried again, empty');
}

{
    // The computer stopped in the middle of a swap: the box on the pickaxe's side, the pickaxe in the inventory.
    let w = swapWorld();
    w.left = box();
    w.slots[13] = { name: PICKAXE, count: 1 };
    let { outcome } = runJob(w, { ...OPTIONS, tunnels: 1 });
    eq(outcome.kind, 'done', outcome.message);
    eq(w.left?.name, PICKAXE, 'the pickaxe is back on');
}
