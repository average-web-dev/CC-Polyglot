// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/turtle_stash.ts — shulker boxes as the digging programs' storage (#86). "The pickaxe" is any mining
// tool (`turtle.isMiningTool`), another mod's drill too. What is dug goes
// straight into a box equipped on the side without the pickaxe (a `turtle_equipment` device with an `inventory`); a full box is swapped for
// the next one the turtle carries (partly filled ones first). Without a free side (a modem or a compass there) the
// pickaxe comes off for a moment once the inventory is full: a box takes its place, is filled and the pickaxe goes back.
// At the start the programs empty every box into their chest.

import peripheral from 'peripheral';
import system from 'system';
import { SLOTS, type Wait, canAfford, emptySlot } from '/rom/lib/internal/turtle_work';

export type Side = 'left' | 'right';

/** What the stash needs of an equipped box's device. */
export interface StorageDevice {
    size(): number;
    list(): Record<number, ItemBasicDetail>;
    pushItemsToTurtle(fromSlot: number, limit?: number, toSlot?: number): number;
    pullItemsFromTurtle(fromSlot?: number, limit?: number, toSlot?: number): number;
}

export interface StashOptions {
    /** Items that stay in the turtle (buckets, a sealing stack …). Shulker boxes always stay. */
    keep?: (name: string) => boolean;
    /** Runs before items are pushed: burn what the way home and the next stretch need, so the rest can go. */
    refuel?: () => void;
    /** The storage device on a side (tests pass fakes). */
    device?: (side: Side) => StorageDevice | undefined;
    wait?: Wait;
}

/** How long to wait for the device of a box just equipped. */
const DEVICE_TICKS = 10;

const SHULKER_BOX = /^minecraft:([a-z_]+_)?shulker_box$/;

export function isShulkerBox(name: string): boolean {
    return SHULKER_BOX.test(name);
}

/** A mining tool lying in the inventory (`turtle.isMiningTool` only knows the equipped ones): by its tags. */
function isMiningToolItem(item: ItemDetail | null): boolean {
    return item !== null && (item.tags?.['minecraft:pickaxes'] === true || item.tags?.['c:tools/mining_tool'] === true
        || item.name.endsWith('_pickaxe'));
}

function otherSide(side: Side): Side {
    return side === 'left' ? 'right' : 'left';
}

function defaultDevice(side: Side): StorageDevice | undefined {
    let device = peripheral.wrap(side);
    if (device === undefined || !device.types.includes('turtle_equipment') || !device.types.includes('inventory')) return undefined;
    return device as unknown as StorageDevice;
}

export class Stash {
    /** The equipped box's device and what it holds (by slot - 1), while a box is equipped and opened. */
    private box: StorageDevice | undefined;
    private contents: (ItemBasicDetail | null)[] = [];
    /** Where the pickaxe lies while a box takes its place (swap mode), or 0. */
    private toolSlot = 0;
    /** The `nbt` hashes of carried boxes found full: skipped until they were emptied. */
    private readonly full = new Set<string>();
    private readonly maxCounts = new Map<string, number>();
    private readonly fuel = new Map<string, boolean>();
    private readonly keep: (name: string) => boolean;
    private readonly device: (side: Side) => StorageDevice | undefined;
    private readonly wait: Wait;

    private constructor(
        private readonly turtle: TurtleModule,
        /** The side the boxes go on. */
        readonly side: Side,
        /** No free side: the box takes the pickaxe's place only while it is filled. */
        readonly swap: boolean,
        private readonly options: StashOptions,
    ) {
        let keep = options.keep ?? (() => false);
        this.keep = (name) => isShulkerBox(name) || keep(name);
        this.device = options.device ?? defaultDevice;
        this.wait = options.wait ?? ((ticks) => system.sleep(ticks));
    }

    /**
     * The stash of a turtle that carries or wears a shulker box, or undefined. A swap the computer stopped in the
     * middle of (a box on a side, the pickaxe in the inventory) is undone first.
     */
    static create(turtle: TurtleModule, options: StashOptions = {}): Stash | undefined {
        let equipped = (side: Side) => side === 'left' ? turtle.getEquippedLeft() : turtle.getEquippedRight();
        let boxSide = (['left', 'right'] as const).find((side) => isShulkerBox(equipped(side)?.name ?? ''));
        let tool = (['left', 'right'] as const).find((side) => turtle.isMiningTool(side));

        if (tool === undefined && boxSide !== undefined) {
            let slot = 0;
            for (let s = 1; s <= SLOTS && slot === 0; s++) {
                if (turtle.getItemCount(s) > 0 && isMiningToolItem(turtle.getItemDetail(s, true))) slot = s;
            }
            if (slot !== 0) {
                let selected = turtle.getSelectedSlot();
                turtle.select(slot);
                equip(turtle, boxSide);
                turtle.select(selected);
                tool = boxSide;
                boxSide = undefined;
            }
        }

        let carried = false;
        for (let slot = 1; slot <= SLOTS && !carried; slot++) {
            carried = turtle.getItemCount(slot) > 0 && isShulkerBox(turtle.getItemDetail(slot)!.name);
        }
        if (boxSide === undefined && !carried) return undefined;
        if (boxSide !== undefined) return new Stash(turtle, boxSide, false, options);

        // The side without the pickaxe, if it is free; else the pickaxe's side, for a moment.
        let sides: Side[] = tool === undefined ? ['left', 'right'] : [otherSide(tool)];
        let free = sides.find((side) => equipped(side) === null);
        if (free !== undefined) return new Stash(turtle, free, false, options);
        return new Stash(turtle, tool ?? 'left', true, options);
    }

    /**
     * Push what the turtle carries (but what it keeps) into the boxes. In swap mode only once fewer than `minFree`
     * slots are empty. Returns false if the boxes are full (or none could be equipped) and something is left.
     */
    stow(minFree = 1): boolean {
        if (this.swap && this.freeSlots() >= minFree) return true;
        if (this.pushable().length === 0) return true;
        this.options.refuel?.();
        let slots = this.pushable();
        if (slots.length === 0) return true;
        return this.withBox(() => {
            for (let slot of slots) {
                while (this.turtle.getItemCount(slot) > 0) {
                    if (!this.pushSlot(slot) && !this.next()) return false;
                }
            }
            return true;
        }) ?? false;
    }

    /** Burn fuel from the equipped box until `moves` movements are paid for. Returns whether they are. */
    fuelFor(moves: number): boolean {
        let turtle = this.turtle;
        if (canAfford(turtle, moves)) return true;
        return this.withBox(() => {
            for (let i = 0; i < this.contents.length && !canAfford(turtle, moves); i++) {
                let item = this.contents[i];
                if (item === null || this.fuel.get(item.name) !== true) continue;
                let slot = emptySlot(turtle);
                if (slot === 0) break;
                let moved = this.box!.pushItemsToTurtle(i + 1, undefined, slot);
                this.took(i, moved);
                turtle.select(slot);
                turtle.refuel();
                if (turtle.getItemCount(slot) > 0) {
                    this.box!.pullItemsFromTurtle(slot, undefined, i + 1);
                    this.reload();
                }
            }
            return canAfford(turtle, moves);
        }) ?? false;
    }

    /**
     * Empty every box (the equipped one and the ones carried) into what the turtle faces: each stack is taken into
     * the turtle, `beforeDrop` runs (to burn fuel) and it is dropped. Returns false if a drop fails (a full chest).
     */
    emptyAll(beforeDrop?: () => void): boolean {
        let turtle = this.turtle;
        // Full boxes are the ones to empty: none is skipped here.
        this.full.clear();
        return this.withBox(() => {
            let tried = new Set<number>();
            for (;;) {
                if (!this.emptyBox(beforeDrop)) return false;
                // The next carried box with something in it.
                let slot = 0;
                for (let s = 1; s <= SLOTS && slot === 0; s++) {
                    let item = turtle.getItemCount(s) > 0 ? turtle.getItemDetail(s) : null;
                    if (item !== null && isShulkerBox(item.name) && item.nbt !== undefined && !tried.has(s)) slot = s;
                }
                if (slot === 0) return true;
                tried.add(slot);
                if (!this.equipFrom(slot)) return false;
            }
        }) ?? true;
    }

    // ── Inventory ────────────────────────────────────────────────────────────────

    private freeSlots(): number {
        let free = 0;
        for (let slot = 1; slot <= SLOTS; slot++) if (this.turtle.getItemCount(slot) === 0) free++;
        return free;
    }

    /** The turtle's slots with something to push. */
    private pushable(): number[] {
        let slots: number[] = [];
        for (let slot = 1; slot <= SLOTS; slot++) {
            if (slot === this.toolSlot || this.turtle.getItemCount(slot) === 0) continue;
            if (!this.keep(this.turtle.getItemDetail(slot)!.name)) slots.push(slot);
        }
        return slots;
    }

    private maxCount(slot: number, name: string): number {
        let max = this.maxCounts.get(name);
        if (max === undefined) {
            max = this.turtle.getItemCount(slot) + this.turtle.getItemSpace(slot);
            this.maxCounts.set(name, max);
        }
        return max;
    }

    /** Remember whether an item burns (asked once per kind, with the slot selected). */
    private learnFuel(slot: number, name: string): void {
        if (this.fuel.has(name)) return;
        this.turtle.select(slot);
        this.fuel.set(name, this.turtle.refuel(0).success);
    }

    /** Push (part of) a slot into the box: onto stacks of the same item first, then into an empty slot. */
    private pushSlot(slot: number): boolean {
        let item = this.turtle.getItemDetail(slot)!;
        let max = this.maxCount(slot, item.name);
        this.learnFuel(slot, item.name);
        for (let i = 0; i < this.contents.length; i++) {
            let stack = this.contents[i];
            if (stack === null || stack.name !== item.name || stack.nbt !== item.nbt || stack.count >= max) continue;
            let moved = this.box!.pullItemsFromTurtle(slot, max - stack.count, i + 1);
            if (moved > 0) {
                stack.count += moved;
                return true;
            }
        }
        let empty = this.contents.indexOf(null);
        if (empty < 0) return false;
        let moved = this.box!.pullItemsFromTurtle(slot, undefined, empty + 1);
        if (moved === 0) return false;
        this.contents[empty] = { name: item.name, count: moved, ...(item.nbt === undefined ? {} : { nbt: item.nbt }) };
        return true;
    }

    private took(index: number, count: number): void {
        let stack = this.contents[index];
        if (stack === null) return;
        stack.count -= count;
        if (stack.count <= 0) this.contents[index] = null;
    }

    private reload(): void {
        let list = this.box!.list();
        this.contents = this.contents.map((_, i) => list[i + 1] ?? null);
    }

    /** Take every stack of the equipped box out and drop it. */
    private emptyBox(beforeDrop?: () => void): boolean {
        let turtle = this.turtle;
        for (let i = 0; i < this.contents.length; i++) {
            if (this.contents[i] === null) continue;
            let slot = emptySlot(turtle);
            if (slot === 0) return false;
            this.took(i, this.box!.pushItemsToTurtle(i + 1, undefined, slot));
            turtle.select(slot);
            beforeDrop?.();
            if (turtle.getItemCount(slot) > 0 && !turtle.drop().success) {
                this.box!.pullItemsFromTurtle(slot, undefined, i + 1);
                this.reload();
                return false;
            }
        }
        return true;
    }

    // ── Boxes ────────────────────────────────────────────────────────────────────

    /** Run `fn` with a box equipped and opened (undefined if there is none); swap mode puts the pickaxe back after. */
    private withBox<T>(fn: () => T): T | undefined {
        let selected = this.turtle.getSelectedSlot();
        try {
            if (!this.open()) return undefined;
            return fn();
        } finally {
            if (this.swap) this.close();
            this.turtle.select(selected);
        }
    }

    private equipped(): ItemDetail | null {
        return this.side === 'left' ? this.turtle.getEquippedLeft() : this.turtle.getEquippedRight();
    }

    /** Make sure a box is equipped and its device known: the one on the side, or the best one carried. */
    private open(): boolean {
        if (this.box !== undefined) return true;
        if (!this.swap && isShulkerBox(this.equipped()?.name ?? '')) return this.connect();
        let slot = this.choose();
        if (slot === 0) return false;
        if (this.swap) this.toolSlot = slot;
        return this.equipFrom(slot);
    }

    /** The carried box to fill next: a partly filled one before an empty one, never one known to be full. */
    private choose(): number {
        let empty = 0;
        for (let slot = 1; slot <= SLOTS; slot++) {
            if (slot === this.toolSlot || this.turtle.getItemCount(slot) === 0) continue;
            let item = this.turtle.getItemDetail(slot)!;
            if (!isShulkerBox(item.name)) continue;
            if (item.nbt === undefined) {
                if (empty === 0) empty = slot;
            } else if (!this.full.has(item.nbt)) {
                return slot;
            }
        }
        return empty;
    }

    /** Equip the box in `slot`; what was on the side (a box, the pickaxe) goes into that slot. */
    private equipFrom(slot: number): boolean {
        this.turtle.select(slot);
        if (!equip(this.turtle, this.side)) return false;
        this.box = undefined;
        return this.connect();
    }

    private connect(): boolean {
        for (let tick = 0; tick <= DEVICE_TICKS; tick++) {
            let device = this.device(this.side);
            if (device !== undefined) {
                this.box = device;
                let list = device.list();
                this.contents = [];
                for (let i = 0, size = device.size(); i < size; i++) this.contents.push(list[i + 1] ?? null);
                return true;
            }
            this.wait(1);
        }
        return false;
    }

    /** The equipped box is full: swap it for the next one carried (it is remembered as full). */
    private next(): boolean {
        let slot = this.choose();
        if (slot === 0) return false;
        if (!this.equipFrom(slot)) return false;
        let old = this.turtle.getItemDetail(slot);
        if (old?.nbt !== undefined) this.full.add(old.nbt);
        return true;
    }

    /** Swap mode: the pickaxe back on, the box into its slot. */
    private close(): void {
        if (this.toolSlot === 0) return;
        this.turtle.select(this.toolSlot);
        equip(this.turtle, this.side);
        this.toolSlot = 0;
        this.box = undefined;
    }
}

function equip(turtle: TurtleModule, side: Side): boolean {
    return (side === 'left' ? turtle.equipLeft() : turtle.equipRight()).success;
}
