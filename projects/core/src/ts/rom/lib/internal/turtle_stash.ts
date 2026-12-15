// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/turtle_stash.ts — inventory modules as the digging programs' storage (#86, #97): any item that
// holds items (`holds.items` in its item details), a shulker box or another mod's backpack, called "box" below. What is
// dug goes straight into a box plugged in as a module (a `turtle_module` device with an `inventory`); a full box is
// swapped for the next one the turtle carries (partly filled ones first). Without a box module, a carried box is
// plugged into a free module slot once needed. At the start the programs empty every box into their chest.

import peripheral from 'peripheral';
import system from 'system';
import { type Wait, canAfford, dropAll, emptySlot, isFuel, refuelFor, turtleErrorCode } from '/rom/lib/internal/turtle_work';

/** What the stash needs of a box module's device. */
export interface StorageDevice {
    size(): number;
    list(): Map<number, ItemBasicDetail>;
    pushItemsToTurtle(fromSlot: number, limit?: number, toSlot?: number): number;
    pullItemsFromTurtle(fromSlot?: number, limit?: number, toSlot?: number): number;
}

export interface StashOptions {
    /** Items that stay in the turtle (buckets, a sealing stack …). Items that hold items always stay. */
    keep?: (name: string) => boolean;
    /** Runs before items are pushed: burn what the way home and the next stretch need, so the rest can go. */
    refuel?: () => void;
    /** The storage device of a module by its device name (tests pass fakes). */
    device?: (name: string) => StorageDevice | undefined;
    wait?: Wait;
}

/** How long to wait for the device of a box just plugged in. */
const DEVICE_TICKS = 10;

/** Whether an item holds items, so that it is a box of the stash (a shulker box, another mod's backpack). */
export function holdsItems(item: ItemDetail | null | undefined): boolean {
    return item?.holds?.items === true;
}

function defaultDevice(name: string): StorageDevice | undefined {
    let device = peripheral.wrap(name);
    if (device === undefined || !device.types.includes('turtle_module') || !device.types.includes('inventory')) return undefined;
    return device as unknown as StorageDevice;
}

export class Stash {
    /** The box module's device and what it holds (by slot), while a box is plugged in and opened. */
    private box: StorageDevice | undefined;
    private contents: (ItemBasicDetail | null)[] = [];
    /** The module slot the boxes go into. */
    private slot: number | undefined;
    /** The `nbt` hashes of carried boxes found full: skipped until they were emptied. */
    private readonly full = new Set<string>();
    private readonly maxCounts = new Map<string, number>();
    private readonly fuel = new Map<string, boolean>();
    private readonly keep: (name: string) => boolean;
    private readonly device: (name: string) => StorageDevice | undefined;
    private readonly wait: Wait;

    private constructor(
        private readonly turtle: TurtleModule,
        private readonly options: StashOptions,
    ) {
        this.keep = options.keep ?? (() => false);
        this.device = options.device ?? defaultDevice;
        this.wait = options.wait ?? ((ticks) => system.sleep(ticks));
        this.slot = this.boxModule()?.slot;
    }

    /** The stash of a turtle with a box module or carrying a box, or undefined. */
    static create(turtle: TurtleModule, options: StashOptions = {}): Stash | undefined {
        let carried = false;
        for (let slot = 0, size = turtle.getInventorySize(); slot < size && !carried; slot++) {
            carried = turtle.getItemCount(slot) > 0 && holdsItems(turtle.getItemDetail(slot));
        }
        if (!carried && !turtle.getModules().some((module) => holdsItems(module.item))) return undefined;
        return new Stash(turtle, options);
    }

    private boxModule(): ModuleInfo | undefined {
        return this.turtle.getModules().find((module) => module.name !== null && holdsItems(module.item));
    }

    /**
     * Push what the turtle carries (but what it keeps) into the boxes. Returns false if the boxes are full (or none
     * could be plugged in) and something is left.
     */
    stow(): boolean {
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

    /** Burn fuel from the box module until `moves` movements are paid for. Returns whether they are. */
    fuelFor(moves: number): boolean {
        let turtle = this.turtle;
        if (canAfford(turtle, moves)) return true;
        return this.withBox(() => {
            for (let i = 0; i < this.contents.length && !canAfford(turtle, moves); i++) {
                let item = this.contents[i];
                if (item === null || this.fuel.get(item.name) !== true) continue;
                let slot = emptySlot(turtle);
                if (slot === -1) break;
                let moved = this.box!.pushItemsToTurtle(i, undefined, slot);
                this.took(i, moved);
                refuelFor(turtle, moves, this.wait);
                turtle.select(slot);
                if (turtle.getItemCount(slot) > 0) {
                    this.box!.pullItemsFromTurtle(slot, undefined, i);
                    this.reload();
                }
            }
            return canAfford(turtle, moves);
        }) ?? false;
    }

    /**
     * Empty every box (the box module and the ones carried) into what the turtle faces: each stack is taken into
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
                let slot = -1;
                for (let s = 0, size = turtle.getInventorySize(); s < size && slot === -1; s++) {
                    let item = turtle.getItemCount(s) > 0 ? turtle.getItemDetail(s) : null;
                    if (item !== null && item.nbt !== undefined && !tried.has(s) && holdsItems(item)) slot = s;
                }
                if (slot === -1) return true;
                tried.add(slot);
                if (!this.equipFrom(slot)) return false;
            }
        }) ?? true;
    }

    // ── Inventory ────────────────────────────────────────────────────────────────

    /** The turtle's slots with something to push. */
    private pushable(): number[] {
        let slots: number[] = [];
        for (let slot = 0, size = this.turtle.getInventorySize(); slot < size; slot++) {
            if (this.turtle.getItemCount(slot) === 0) continue;
            let item = this.turtle.getItemDetail(slot)!;
            if (!this.keep(item.name) && !holdsItems(item)) slots.push(slot);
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
        this.fuel.set(name, isFuel(this.turtle));
    }

    /** Push (part of) a slot into the box: onto stacks of the same item first, then into an empty slot. */
    private pushSlot(slot: number): boolean {
        let item = this.turtle.getItemDetail(slot)!;
        let max = this.maxCount(slot, item.name);
        this.learnFuel(slot, item.name);
        for (let i = 0; i < this.contents.length; i++) {
            let stack = this.contents[i];
            if (stack === null || stack.name !== item.name || stack.nbt !== item.nbt || stack.count >= max) continue;
            let moved = this.box!.pullItemsFromTurtle(slot, max - stack.count, i);
            if (moved > 0) {
                stack.count += moved;
                return true;
            }
        }
        let empty = this.contents.indexOf(null);
        if (empty < 0) return false;
        let moved = this.box!.pullItemsFromTurtle(slot, undefined, empty);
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
        this.contents = this.contents.map((_, i) => list.get(i) ?? null);
    }

    /** Take every stack of the box module out and drop it. */
    private emptyBox(beforeDrop?: () => void): boolean {
        let turtle = this.turtle;
        for (let i = 0; i < this.contents.length; i++) {
            if (this.contents[i] === null) continue;
            let slot = emptySlot(turtle);
            if (slot === -1) return false;
            this.took(i, this.box!.pushItemsToTurtle(i, undefined, slot));
            turtle.select(slot);
            beforeDrop?.();
            if (turtle.getItemCount(slot) > 0 && !dropAll(turtle)) {
                this.box!.pullItemsFromTurtle(slot, undefined, i);
                this.reload();
                return false;
            }
        }
        return true;
    }

    // ── Boxes ────────────────────────────────────────────────────────────────────

    /** Run `fn` with a box plugged in and opened (undefined if there is none). */
    private withBox<T>(fn: () => T): T | undefined {
        let selected = this.turtle.getSelectedSlot();
        try {
            if (!this.open()) return undefined;
            return fn();
        } finally {
            this.turtle.select(selected);
        }
    }

    /** Make sure a box is plugged in and its device known: the box module, or the best box carried. */
    private open(): boolean {
        if (this.box !== undefined) return true;
        let module = this.boxModule();
        if (module !== undefined) {
            this.slot = module.slot;
            return this.connect(module.name!);
        }
        let slot = this.choose();
        return slot !== -1 && this.equipFrom(slot);
    }

    /** The carried box to fill next: a partly filled one before an empty one, never one known to be full. */
    private choose(): number {
        let empty = -1;
        for (let slot = 0, size = this.turtle.getInventorySize(); slot < size; slot++) {
            if (this.turtle.getItemCount(slot) === 0) continue;
            let item = this.turtle.getItemDetail(slot)!;
            if (!holdsItems(item)) continue;
            if (item.nbt === undefined) {
                if (empty === -1) empty = slot;
            } else if (!this.full.has(item.nbt)) {
                return slot;
            }
        }
        return empty;
    }

    /** Plug in the box in `slot`; the box module there before comes out into that slot. False without a free module slot. */
    private equipFrom(slot: number): boolean {
        this.turtle.select(slot);
        let name: string;
        try {
            name = this.turtle.equipModule(this.slot);
        } catch (e) {
            if (turtleErrorCode(e) === 'ERR_TURTLE_NO_SPACE' || turtleErrorCode(e) === 'ERR_TURTLE_NOT_MODULE') return false;
            throw e;
        }
        this.box = undefined;
        this.slot = this.turtle.getModules().find((module) => module.name === name)?.slot;
        return this.connect(name);
    }

    private connect(name: string): boolean {
        for (let tick = 0; tick <= DEVICE_TICKS; tick++) {
            let device = this.device(name);
            if (device !== undefined) {
                this.box = device;
                let list = device.list();
                this.contents = [];
                for (let i = 0, size = device.size(); i < size; i++) this.contents.push(list.get(i) ?? null);
                return true;
            }
            this.wait(1);
        }
        return false;
    }

    /** The box module is full: swap it for the next one carried (it is remembered as full). */
    private next(): boolean {
        let slot = this.choose();
        if (slot === -1) return false;
        if (!this.equipFrom(slot)) return false;
        let old = this.turtle.getItemDetail(slot);
        if (old?.nbt !== undefined) this.full.add(old.nbt);
        return true;
    }
}
