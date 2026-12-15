// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The simulated world of the stripmine tests (stripmine.ts, stripmine_boxes.ts): blocks, a chest, a turtle with its
// inventory and equipment, shulker boxes, and a crash at any action. Mounted next to them by StdioLibraryTest.

import * as prelude from './prelude';

// ROM internals are required, not imported: an import would pull the ROM source into the test program (so no types).
export const plan = require('/rom/lib/internal/stripmine/plan') as any;
export const { Miner, newJob, DEFAULT_ORES, DEFAULT_JUNK } = require('/rom/lib/internal/stripmine/miner') as any;

// ── A simulated world ─────────────────────────────────────────────────────────────

/** The computer stopped (a server restart): thrown by the fake turtle in the middle of the job. */
export class Crash extends Error {}

export interface Block { name: string; tags: Set<string>; state: Record<string, string | number | boolean> }
export interface Stack { name: string; count: number; contents?: (Stack | null)[] }

export const BLOCKS: Record<string, { tags: string[]; drop?: string; fluid?: boolean; unbreakable?: boolean }> = {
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
export const ITEM_TAGS: Record<string, string[]> = {
    'minecraft:cobblestone': ['c:cobblestones'], 'minecraft:dirt': ['minecraft:dirt'],
    'minecraft:raw_iron': ['c:raw_materials'], 'minecraft:coal': [], 'minecraft:diamond_pickaxe': ['minecraft:pickaxes'],
};
export const PICKAXE = 'minecraft:diamond_pickaxe';
export const MODEM = 'cc_polyglot:wireless_modem_normal';
export const COMPASS = 'minecraft:compass';
/** Items that hold items: shulker boxes and another mod's backpack. */
export const isBox = (name: string) => /(shulker_box|backpack)$/.test(name);
/** What a box's item detail says about its contents (the real `nbt` is a hash of the components). */
export const boxNbt = (stack: Stack) => stack.contents?.some((s) => s !== null) ? `box:${JSON.stringify(stack.contents)}` : undefined;
export const FUEL: Record<string, number> = { 'minecraft:coal': 80, 'minecraft:lava_bucket': 1000 };
export const MAX_STACK = (name: string) => name.endsWith('bucket') ? 1 : 64;

export function tagSet(tags: string[]): Set<string> {
    return new Set(tags);
}

/**
 * A world (blocks by "x,y,z" in world coordinates) with a turtle at 0,0,0 facing north (-z). The turtle's moves cost
 * 1 energy. `crashAt` makes the n-th world-changing call (counted by `actions`) throw Crash, before or after its effect.
 */
export class World {
    blocks = new Map<string, string>();
    chest: Stack[] = [];
    dropped = new Map<string, number>();
    pos = { x: 0, y: 0, z: 0 };
    facing = { x: 0, z: -1 };
    energy = 2000;
    /** The burner's slot; a lit item gives its energy at once here (no ticks pass in these tests). */
    burner: Stack | null = null;
    /** The turtle's inventory: 9 slots on a normal turtle, 16 on an advanced one. */
    readonly size: number;
    slots: (Stack | null)[];
    selected = 0;
    actions = 0;
    crashAt = -1;
    crashBefore = false;
    chestFull = false;
    /** The module slots (a box module's device is `module_<slot>`). */
    modules: (Stack | null)[] = [null, null];
    hands: Record<TurtleSide, Stack | null> = { left: null, right: null };
    boxSize = 27;
    /** Stacks moved between a box and the turtle, and modules plugged in. */
    boxMoves = 0;
    equips = 0;
    /**
     * The turns in the gallery (z = 0): a restart in the middle of one leaves two headings possible, and there the
     * turtle knows the least about the blocks around it.
     */
    turns: number[] = [];

    constructor(size = 16) {
        this.size = size;
        this.slots = new Array(size).fill(null);
    }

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
        for (let i = 0; i < this.size && count > 0; i++) {
            let slot = (this.selected + i) % this.size;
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

    /** The `turtle_module` device of a box module by its name. */
    device(name: string): unknown {
        let w = this;
        let slot = Number(/^module_(\d+)$/.exec(name)?.[1] ?? -1);
        let box = () => {
            let stack = w.modules[slot];
            if (stack == null || !isBox(stack.name)) throw new Error('No such device');
            return stack.contents ??= new Array(w.boxSize).fill(null);
        };
        if (w.modules[slot] == null || !isBox(w.modules[slot]!.name)) return undefined;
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
                let list = new Map<number, Stack>();
                box().forEach((stack, i) => { if (stack !== null) list.set(i, { name: stack.name, count: stack.count }); });
                return list;
            },
            pushItemsToTurtle: (from: number, limit = 64, to?: number) => move(box(), from, w.slots, to, limit),
            pullItemsFromTurtle: (from = w.selected, limit = 64, to?: number) => move(w.slots, from, box(), to, limit),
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
        // What `use` does with a block or a bucket in a hand; the rest of the hand logic is not simulated.
        let use = (dir: 'f' | 'u' | 'd', hand: TurtleSide = 'right') => w.act(() => {
            let [x, y, z] = w.target(dir);
            let stack = w.hands[hand];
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
            if (--stack.count === 0) w.hands[hand] = null;
            return true;
        });
        let equip = (hand: TurtleSide, slot = w.selected) => w.act(() => {
            let item = w.slots[slot];
            w.slots[slot] = w.hands[hand];
            w.hands[hand] = item;
            return detail(item, true);
        });
        let drop = (dir: 'f' | 'u' | 'd') => w.act(() => {
            let stack = w.slots[w.selected];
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
            w.slots[w.selected] = null;
            return stack.count;
        });
        let detail = (stack: Stack | null, detailed: boolean) => {
            if (stack === null) return null;
            let nbt = boxNbt(stack);
            let basic = {
                name: stack.name, count: stack.count, ...(nbt === undefined ? {} : { nbt }),
                ...(isBox(stack.name) ? { holds: { items: true, fluids: false, energy: false } } : {}),
            };
            return detailed ? { ...basic, tags: tagSet(ITEM_TAGS[stack.name] ?? []) } : basic;
        };
        let equipModule = (slot?: number) => w.act(() => {
            let stack = w.slots[w.selected];
            if (stack === null) return fail('ERR_TURTLE_NOT_MODULE', 'No item selected');
            let target = slot ?? w.modules.indexOf(null);
            if (target < 0 || target >= w.modules.length) return fail('ERR_TURTLE_NO_SPACE', 'No free module slot');
            w.slots[w.selected] = w.modules[target];
            w.modules[target] = stack;
            w.equips++;
            return `module_${target}`;
        });
        let turn = (right: boolean) => w.act(() => {
            if (w.pos.z === 0) w.turns.push(w.actions);
            let { x, z } = w.facing;
            w.facing = right ? { x: -z, z: x } : { x: z, z: -x };
            return true;
        });
        let api = {
            isEnergyNeeded: () => true,
            getEnergy: () => w.energy,
            getEnergyCapacity: () => 20000,
            getEnergyPerMovement: () => 1,
            fillBurner: (count = 64) => w.act(() => {
                let from = w.slots[w.selected];
                if (from === null) return 0;
                if (FUEL[from.name] === undefined) return fail('ERR_TURTLE_NOT_FUEL', 'Items not combustible');
                if (w.burner !== null && w.burner.name !== from.name) return fail('ERR_TURTLE_NO_SPACE', 'The burner holds another item');
                let n = Math.min(count, from.count, MAX_STACK(from.name) - (w.burner?.count ?? 0));
                if (n <= 0) return 0;
                if (w.burner === null) w.burner = { name: from.name, count: n };
                else w.burner.count += n;
                from.count -= n;
                if (from.count === 0) w.slots[w.selected] = null;
                return n;
            }),
            burn: () => w.act(() => {
                let held = w.burner;
                if (held === null || FUEL[held.name] === undefined) return fail('ERR_TURTLE_NOT_FUEL', 'Items not combustible');
                let energy = FUEL[held.name];
                w.energy = Math.min(20000, w.energy + energy);
                held.count--;
                w.burner = held.name === 'minecraft:lava_bucket' ? { name: 'minecraft:bucket', count: 1 } : held.count === 0 ? null : held;
                return energy;
            }),
            emptyBurner: (count = 64) => w.act(() => {
                let held = w.burner;
                if (held === null) return 0;
                let to = w.slots[w.selected];
                if (to !== null && to.name !== held.name) return fail('ERR_TURTLE_NO_SPACE', 'The selected slot holds another item');
                let n = Math.min(count, held.count, MAX_STACK(held.name) - (to?.count ?? 0));
                if (to === null) w.slots[w.selected] = { name: held.name, count: n };
                else to.count += n;
                held.count -= n;
                if (held.count === 0) w.burner = null;
                return n;
            }),
            getBurner: () => ({
                item: detail(w.burner, false), burning: false, fuel: null, ticksLeft: 0, energyLeft: 0, rate: 50,
                mode: 'off', source: null, feeding: false,
            }),
            turnLeft: () => turn(false),
            turnRight: () => turn(true),
            forward: () => moveTo('f'), up: () => moveTo('u'), down: () => moveTo('d'),
            dig: () => dig('f'), digUp: () => dig('u'), digDown: () => dig('d'),
            detect: () => solid(w.get(...w.target('f'))),
            detectUp: () => solid(w.get(...w.target('u'))),
            detectDown: () => solid(w.get(...w.target('d'))),
            inspect: () => inspect('f'), inspectUp: () => inspect('u'), inspectDown: () => inspect('d'),
            use: (hand?: TurtleSide) => use('f', hand), useUp: (hand?: TurtleSide) => use('u', hand),
            useDown: (hand?: TurtleSide) => use('d', hand),
            equip: (hand: TurtleSide, slot?: number) => equip(hand, slot),
            unequip: (hand: TurtleSide) => w.act(() => {
                let item = w.hands[hand];
                if (item === null) return false;
                for (let i = 0; i < w.size; i++) {
                    let slot = (w.selected + i) % w.size;
                    let to = w.slots[slot];
                    if (to === null) w.slots[slot] = item;
                    else if (to.name === item.name && to.count + item.count <= MAX_STACK(item.name)) to.count += item.count;
                    else continue;
                    w.hands[hand] = null;
                    return true;
                }
                return fail('ERR_TURTLE_NO_SPACE', 'No space for items');
            }),
            getHand: (hand: TurtleSide) => detail(w.hands[hand], false),
            hasHands: () => true,
            drop: () => drop('f'),
            attack: () => false, attackUp: () => false, attackDown: () => false,
            select: (slot: number) => { w.selected = slot; },
            getSelectedSlot: () => w.selected,
            getInventorySize: () => w.size,
            getItemCount: (slot = w.selected) => w.slots[slot]?.count ?? 0,
            getItemSpace: (slot = w.selected) => {
                let stack = w.slots[slot];
                return stack === null ? 64 : MAX_STACK(stack.name) - stack.count;
            },
            getItemDetail: (slot = w.selected, detailed = false) => detail(w.slots[slot], detailed),
            getModules: () => w.modules.flatMap((stack, slot) =>
                stack === null ? [] : [{ slot, name: `module_${slot}`, item: detail(stack, true) }]),
            isMiningTool: (at: number | TurtleSide) =>
                (typeof at === 'number' ? w.slots[at] : w.hands[at])?.name === PICKAXE,
            equipModule: (slot?: number) => equipModule(slot),
            transferTo: (slot: number, count = 64) => w.act(() => {
                let from = w.slots[w.selected];
                if (from === null) return 0;
                let to = w.slots[slot];
                if (to !== null && to.name !== from.name) return fail('ERR_TURTLE_NO_SPACE', 'No space for items');
                let n = Math.min(count, from.count, MAX_STACK(from.name) - (to?.count ?? 0));
                if (to === null) w.slots[slot] = { name: from.name, count: n };
                else to.count += n;
                from.count -= n;
                if (from.count === 0) w.slots[w.selected] = null;
                return n;
            }),
        };
        return api as unknown as TurtleModule;
    }
}

/** Logical stripmine coordinates (x right, y up, z ahead) → the world's: the turtle starts facing north. */
export const W = (x: number, y: number, z: number): [number, number, number] => [x, y, -z];

/** Solid stone around the job's area, a chest behind the start, bedrock deep down, and a few features. */
export function makeWorld(size = 16): World {
    let w = new World(size);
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
    w.slots[size - 1] = { name: 'minecraft:bucket', count: 1 };
    return w;
}

export function memoryStore() {
    let text: string | undefined;
    return {
        load: () => text === undefined ? undefined : JSON.parse(text),
        save: (value: unknown) => { text = JSON.stringify(value); },
        clear: () => { text = undefined; },
    };
}

export const OPTIONS: { [key: string]: unknown; tunnels: number | null } = {
    length: 6, tunnels: 3, pattern: { ...plan.DEFAULT_PATTERN }, left: false, ores: [...DEFAULT_ORES],
    junk: [...DEFAULT_JUNK], veins: true, autostart: false,
};
export const hooks = { log: () => undefined, wait: () => undefined };

/** Run a job to its end, restarting it after every crash; returns the outcome and how many restarts it took. */
export function runJob(w: World, options = OPTIONS): { outcome: any; restarts: number; state: any } {
    let store = memoryStore();
    let turtle = w.turtle();
    let state = newJob(turtle, options);
    store.save(state);
    let restarts = 0;
    for (;;) {
        try {
            let outcome = new Miner(turtle, store.load(), store, { ...hooks, device: (name: string) => w.device(name) }).run();
            return { outcome, restarts, state: store.load() };
        } catch (error) {
            if (!(error instanceof Crash)) throw error;
            restarts++;
            w.crashAt = -1;
        }
    }
}

/** What a job left behind: the world's blocks, the chest, the turtle. */
export function snapshot(w: World): string {
    let blocks = [...w.blocks.entries()].sort().map(([k, v]) => `${k}=${v}`).join(';');
    return `${blocks}|${chestText(w)}|${w.pos.x},${w.pos.y},${w.pos.z}|${w.facing.x},${w.facing.z}`;
}

export function chestText(w: World): string {
    return w.chest.slice().sort((a, b) => a.name < b.name ? -1 : 1).map((s) => `${s.name}×${s.count}`).join(',');
}

/**
 * Where to restart a job like `reference`: at about 40 points spread over it, and in the middle of every turn in the
 * gallery.
 */
export function restartPoints(reference: World): number[] {
    let points = new Set(reference.turns);
    for (let at = 1; at <= reference.actions; at += Math.max(1, Math.floor(reference.actions / 40))) points.add(at);
    return [...points].sort((a, b) => a - b);
}

let lastYield = Date.now();

/** Yield now and then: the restart loops run for seconds, longer than the watchdog lets a process go without. */
export async function breathe(): Promise<void> {
    if (Date.now() - lastYield < 1000) return;
    await prelude.sleep(1);
    lastYield = Date.now();
}

// ── Shulker boxes ─────────────────────────────────────────────────────────────────

export const box = (contents?: (Stack | null)[]): Stack => ({ name: 'minecraft:shulker_box', count: 1, ...(contents ? { contents } : {}) });
export const BACKPACK = 'othermod:backpack';
export const isEmptyBox = (stack: Stack | null) => stack !== null && isBox(stack.name) && !(stack.contents ?? []).some((s) => s !== null);

/** One box carried, the module slots free and the inventory nearly full of diamonds. */
export function carriedBoxWorld(): World {
    let w = makeWorld();
    for (let slot = 0; slot < 12; slot++) w.slots[slot] = { name: 'minecraft:diamond', count: 1 };
    w.slots[13] = box();
    return w;
}

/** The same with no free module slot (a modem and a compass): the box cannot be plugged in. */
export function fullModulesWorld(): World {
    let w = carriedBoxWorld();
    w.modules = [{ name: MODEM, count: 1 }, { name: COMPASS, count: 1 }];
    return w;
}
