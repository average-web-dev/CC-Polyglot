// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/turtle_work.ts — what the digging programs (tunnel, excavate) share: fuel from the inventory
// burnt in the turtle's burner, finding a free slot, digging through obstacles.

import system from 'system';
import { fail } from '/rom/lib/internal/program';

/** How often a blocked move is retried (falling gravel, mobs) before it counts as obstructed. */
const MOVE_RETRIES = 8;

/** How long to wait after a dig for blocks that fall into the hole. */
const FALL_TICKS = 5;

/** Why a job stopped early; the program reports it and exits with code 1 (except bedrock, which is a normal end). */
export class Stop extends Error {
    constructor(message: string, readonly bedrock = false) {
        super(message);
    }
}

/**
 * The `code` of an action that failed in the world (`ERR_TURTLE_OBSTRUCTED`, `ERR_TURTLE_NO_FUEL`, …), or `undefined`
 * for any other error.
 */
export function turtleErrorCode(error: unknown): string | undefined {
    let code = (error as { code?: unknown } | null)?.code;
    return typeof code === 'string' && code.startsWith('ERR_TURTLE_') ? code : undefined;
}

/**
 * Whether the items in the selected slot are fuel (an empty slot is not): the burner takes them and they hold no
 * energy (a battery goes into the burner too, but does not burn).
 */
export function isFuel(turtle: TurtleModule): boolean {
    if (turtle.getItemCount() === 0 || turtle.getItemDetail()?.energy !== undefined) return false;
    try {
        turtle.fillBurner(0);
        return true;
    } catch (e) {
        if (turtleErrorCode(e) === 'ERR_TURTLE_NOT_FUEL') return false;
        throw e;
    }
}

/** Drop the selected stack; false when the inventory in front has no room for it. */
export function dropAll(turtle: TurtleModule): boolean {
    try {
        return turtle.drop() > 0;
    } catch (e) {
        if (turtleErrorCode(e) === 'ERR_TURTLE_NO_SPACE') return false;
        throw e;
    }
}

/** Whether the turtle spends energy to move at all. */
export function needsFuel(turtle: TurtleModule): boolean {
    return turtle.isEnergyNeeded();
}

/** Whether the turtle can afford `moves` movements right now. */
export function canAfford(turtle: TurtleModule, moves: number): boolean {
    return !turtle.isEnergyNeeded() || turtle.getEnergy() >= moves * turtle.getEnergyPerMovement();
}

/** Whether the burner is busy: a flame burns or a tank feeds it. */
export function isBurning(turtle: TurtleModule): boolean {
    let burner = turtle.getBurner();
    return burner.burning || burner.feeding;
}

/**
 * Move what the burner holds that is no fuel (the empty bucket a lava bucket left, a battery) into a free slot.
 * Returns false if there is none. Restores the selected slot.
 */
export function clearBurner(turtle: TurtleModule): boolean {
    if (turtle.getBurner().item === null) return true;
    let free = emptySlot(turtle);
    if (free === -1) return false;
    let selected = turtle.getSelectedSlot();
    try {
        turtle.select(free);
        turtle.emptyBurner();
    } finally {
        turtle.select(selected);
    }
    return true;
}

/**
 * Light the next fuel: what the burner holds, else one item from the first fuel slot of the inventory. What is in the
 * burner and no fuel is set aside into a free slot first. Returns whether a flame burns now (also when one burnt
 * already). Restores the selected slot.
 */
export function lightNext(turtle: TurtleModule): boolean {
    if (isBurning(turtle)) return true;
    let held = turtle.getBurner().item;
    if (held !== null) {
        try {
            if (held.energy === undefined) {
                turtle.burn();
                return isBurning(turtle);
            }
        } catch (e) {
            if (turtleErrorCode(e) !== 'ERR_TURTLE_NOT_FUEL') throw e;
        }
        if (!clearBurner(turtle)) return false;
    }

    let selected = turtle.getSelectedSlot();
    try {
        for (let slot = 0, size = turtle.getInventorySize(); slot < size; slot++) {
            if (turtle.getItemCount(slot) === 0) continue;
            turtle.select(slot);
            if (!isFuel(turtle)) continue;
            turtle.fillBurner(1);
            turtle.burn();
            if (isBurning(turtle)) return true;
        }
    } finally {
        turtle.select(selected);
    }
    return false;
}

/**
 * Keep fuel from the inventory in the burner instead of dropping it: fuel items go into the burner while it is empty
 * or holds the same item and has room. Nothing is lit. Restores the selected slot.
 */
export function stockBurner(turtle: TurtleModule): void {
    let selected = turtle.getSelectedSlot();
    try {
        for (let slot = 0, size = turtle.getInventorySize(); slot < size; slot++) {
            if (turtle.getItemCount(slot) === 0) continue;
            turtle.select(slot);
            if (!isFuel(turtle)) continue;
            try {
                turtle.fillBurner();
            } catch (e) {
                if (turtleErrorCode(e) !== 'ERR_TURTLE_NO_SPACE') throw e;
            }
        }
    } finally {
        turtle.select(selected);
    }
}

/**
 * Make sure the turtle can afford `moves` movements (or is full): light fuel from the burner and the inventory, one
 * item at a time, and wait while it burns. Restores the selected slot. Returns whether the turtle can now afford
 * `moves`.
 */
export function refuelFor(turtle: TurtleModule, moves: number, wait: Wait = sleep): boolean {
    if (canAfford(turtle, moves)) return true;
    let target = Math.min(moves * turtle.getEnergyPerMovement(), turtle.getEnergyCapacity());
    while (turtle.getEnergy() < target) {
        if (!lightNext(turtle)) break;
        // The flame gives its energy over time; wait for it, and light the next one once it is out.
        while (turtle.getEnergy() < target && isBurning(turtle)) wait(1);
    }
    return canAfford(turtle, moves);
}

/** The first empty slot, or -1 if every slot holds something. */
export function emptySlot(turtle: TurtleModule): number {
    for (let slot = 0, size = turtle.getInventorySize(); slot < size; slot++) if (turtle.getItemCount(slot) === 0) return slot;
    return -1;
}

/** The first slot holding `name` (a block / item id), or -1. */
export function findItem(turtle: TurtleModule, name: string): number {
    for (let slot = 0, size = turtle.getInventorySize(); slot < size; slot++) {
        if (turtle.getItemCount(slot) > 0 && turtle.getItemDetail(slot)?.name === name) return slot;
    }
    return -1;
}

type Direction = 'forward' | 'up' | 'down';

const MOVES: Record<Direction, (t: TurtleModule) => boolean> = {
    forward: (t) => t.forward(), up: (t) => t.up(), down: (t) => t.down(),
};
const DIGS: Record<Direction, (t: TurtleModule) => boolean> = {
    forward: (t) => t.dig(), up: (t) => t.digUp(), down: (t) => t.digDown(),
};
const DETECTS: Record<Direction, (t: TurtleModule) => boolean> = {
    forward: (t) => t.detect(), up: (t) => t.detectUp(), down: (t) => t.detectDown(),
};
const ATTACKS: Record<Direction, (t: TurtleModule) => boolean> = {
    forward: (t) => t.attack(), up: (t) => t.attackUp(), down: (t) => t.attackDown(),
};
const USES: Record<Direction, (t: TurtleModule, hand: TurtleSide) => boolean> = {
    forward: (t, hand) => t.use(hand), up: (t, hand) => t.useUp(hand), down: (t, hand) => t.useDown(hand),
};

/**
 * Check that the turtle can dig: it has hands, and one of them holds a mining tool. Otherwise report why
 * (`prog: …`, exit code 1) and give false.
 */
export function requireMiningTool(turtle: TurtleModule, program: string): boolean {
    if (!turtle.hasHands()) {
        fail(program, 'the turtle has no hands (craft a mechanical hand onto it)');
        return false;
    }
    if (!turtle.isMiningTool('right') && !turtle.isMiningTool('left')) {
        fail(program, 'no pickaxe in a hand (equip right <slot>)');
        return false;
    }
    return true;
}

/** The hand placeFrom uses: the one without a mining tool. */
function placingHand(turtle: TurtleModule): TurtleSide {
    return turtle.isMiningTool('right') ? 'left' : 'right';
}

/**
 * Take back into the inventory what a placeFrom left in its hand when the computer restarted between its two swaps.
 * A job that places calls it when it starts; it needs that hand empty anyway.
 */
export function restoreHand(turtle: TurtleModule): void {
    let hand = placingHand(turtle);
    if (turtle.getHand(hand) !== null) turtle.unequip(hand);
}

/**
 * Place the item in an inventory slot (a block, a torch, a bucket on a fluid) in `direction`: it goes into the hand
 * that holds no mining tool for the `use`, and the hand's own item comes back afterwards; what the item leaves (the
 * rest of the stack, a filled bucket) ends up in the slot again. Whether something was placed or used.
 */
export function placeFrom(turtle: TurtleModule, slot: number, direction: Direction): boolean {
    let hand = placingHand(turtle);
    turtle.equip(hand, slot);
    try {
        return USES[direction](turtle, hand);
    } finally {
        turtle.equip(hand, slot);
    }
}

/** Waits `ticks` game ticks (system.sleep; tests pass something faster). */
export type Wait = (ticks: number) => void;

const sleep: Wait = (ticks) => system.sleep(ticks);

/**
 * Clear the block in `direction` (if there is one). Throws `Stop` for bedrock and for a block the turtle cannot dig;
 * an obstacle that is no block (a mob, an entity) is left to the move's retries.
 */
export function clear(turtle: TurtleModule, direction: Direction, wait: Wait = sleep): void {
    for (let tries = 0; tries < MOVE_RETRIES && DETECTS[direction](turtle); tries++) {
        try {
            DIGS[direction](turtle);
        } catch (e) {
            let code = turtleErrorCode(e);
            if (code === 'ERR_TURTLE_UNBREAKABLE') throw new Stop('reached bedrock', true);
            // The block changed while it was dug (a falling block landed): try again.
            if (code === 'ERR_TURTLE_INTERRUPTED') continue;
            if (code !== undefined) throw new Stop((e as Error).message);
            throw e;
        }
        // Gravel and sand above the hole turn into a falling block a couple of ticks later and fall for a few more:
        // detect() is free right after the dig, but not for long.
        if (direction !== 'down') wait(FALL_TICKS);
    }
}

/** Move one block, digging whatever is in the way (and fighting what stands there). Throws `Stop` if it cannot. */
export function move(turtle: TurtleModule, direction: Direction, wait: Wait = sleep): void {
    let last = '';
    for (let tries = 0; tries < MOVE_RETRIES; tries++) {
        clear(turtle, direction, wait);
        try {
            MOVES[direction](turtle);
            return;
        } catch (e) {
            let code = turtleErrorCode(e);
            if (code === 'ERR_TURTLE_NO_FUEL') throw new Stop('out of fuel');
            if (code === undefined) throw e;
            if (code !== 'ERR_TURTLE_OBSTRUCTED') throw new Stop((e as Error).message);
            last = (e as Error).message;
        }
        // A mob or another entity in the way: hit it, if there is a tool to hit with.
        try {
            ATTACKS[direction](turtle);
        } catch (e) {
            if (turtleErrorCode(e) !== 'ERR_TURTLE_TOOL') throw e;
        }
    }
    throw new Stop(last === '' ? 'cannot move' : last);
}
