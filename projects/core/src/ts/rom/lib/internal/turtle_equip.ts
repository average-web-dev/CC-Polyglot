// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/turtle_equip.ts — equipping an item for a moment: on a free side, else in place of what the other
// side wears, which goes back on afterwards. Used by the stash of boxes (internal/turtle_stash) and by `refuel` (energy items).

import peripheral from 'peripheral';
import system from 'system';
import { SLOTS, type Wait, emptySlot, turtleErrorCode } from '/rom/lib/internal/turtle_work';

export type Side = 'left' | 'right';

export const SIDES: readonly Side[] = ['left', 'right'];

/** How long to wait for the device of an item just equipped. */
const DEVICE_TICKS = 10;

/** Why an item could not be equipped for a moment. */
export class EquipError extends Error {
}

export function otherSide(side: Side): Side {
    return side === 'left' ? 'right' : 'left';
}

export function equippedOn(turtle: TurtleModule, side: Side): ItemDetail | null {
    return side === 'left' ? turtle.getEquippedLeft() : turtle.getEquippedRight();
}

/** Equip the selected slot's item on `side` (or take the side's item off into it); false if it is no upgrade. */
export function equip(turtle: TurtleModule, side: Side): boolean {
    try {
        return side === 'left' ? turtle.equipLeft() : turtle.equipRight();
    } catch (e) {
        if (turtleErrorCode(e) === 'ERR_TURTLE_UPGRADE') return false;
        throw e;
    }
}

/** The device on `side` once `accept` takes it, waiting a few ticks for one just equipped; undefined if none comes. */
export function waitForDevice<T>(side: Side, accept: (device: Device) => T | undefined, wait?: Wait): T | undefined {
    let sleep = wait ?? ((ticks: number) => system.sleep(ticks));
    for (let tick = 0; tick <= DEVICE_TICKS; tick++) {
        let device = peripheral.wrap(side);
        let accepted = device === undefined ? undefined : accept(device);
        if (accepted !== undefined) return accepted;
        sleep(1);
    }
    return undefined;
}

type Snapshot = ({ name: string; count: number } | null)[];

function snapshot(turtle: TurtleModule): Snapshot {
    let slots: Snapshot = [];
    for (let slot = 0; slot < SLOTS; slot++) {
        let item = turtle.getItemDetail(slot);
        slots.push(item === null ? null : { name: item.name, count: item.count });
    }
    return slots;
}

/** The slot an item `name` came into since `before`, or -1. */
function arrived(turtle: TurtleModule, before: Snapshot, name: string): number {
    for (let slot = 0; slot < SLOTS; slot++) {
        let item = turtle.getItemDetail(slot);
        let old = before[slot];
        if (item !== null && item.name === name && (old === null || old.name !== name || item.count > old.count)) return slot;
    }
    return -1;
}

/**
 * Run `fn` with the item of `slot` equipped, then take it off into `slot` again (as far as it stacks there). The item
 * goes on a free side; without one, in place of the other side's item (not a mining tool's, if there is a choice),
 * which goes back on afterwards. The selected slot is kept. Throws an `EquipError` if the item cannot be equipped.
 */
export function withEquipped<T>(turtle: TurtleModule, slot: number, fn: (side: Side) => T): T {
    let item = turtle.getItemDetail(slot);
    if (item === null) throw new EquipError(`slot ${slot} is empty`);
    let side = SIDES.find((s) => equippedOn(turtle, s) === null)
        ?? SIDES.find((s) => !turtle.isMiningTool(s))
        ?? 'left';
    // A stack leaves its slot full: the item taken off again (or the one it replaced) needs another.
    if (item.count > 1 && emptySlot(turtle) === -1) {
        throw new EquipError(`no free slot to take ${item.name} off again`);
    }

    let selected = turtle.getSelectedSlot();
    try {
        let old = equippedOn(turtle, side);
        let before = snapshot(turtle);
        turtle.select(slot);
        if (!equip(turtle, side)) throw new EquipError(`${item.name} cannot be equipped`);
        let oldSlot = old === null ? -1 : arrived(turtle, before, old.name);
        try {
            return fn(side);
        } finally {
            let beforeBack = snapshot(turtle);
            // The old item back on, or an empty slot selected to take this one off into.
            turtle.select(oldSlot !== -1 ? oldSlot : turtle.getItemCount(slot) === 0 ? slot : emptySlot(turtle));
            equip(turtle, side);
            let back = arrived(turtle, beforeBack, item.name);
            if (back !== -1 && back !== slot) {
                turtle.select(back);
                try {
                    turtle.transferTo(slot);
                } catch (e) {
                    // It does not stack with what is left there (a charged item with an empty one): it stays.
                    if (turtleErrorCode(e) !== 'ERR_TURTLE_NO_SPACE') throw e;
                }
            }
        }
    } finally {
        turtle.select(selected);
    }
}
