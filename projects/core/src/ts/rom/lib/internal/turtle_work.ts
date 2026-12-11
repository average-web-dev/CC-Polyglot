// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lib/internal/turtle_work.ts — what the digging programs (tunnel, excavate) share: fuel from the inventory,
// finding a free slot, digging through obstacles.

import system from 'system';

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

export const SLOTS = 16;

/**
 * The `code` of an action that failed in the world (`ERR_TURTLE_OBSTRUCTED`, `ERR_TURTLE_NO_FUEL`, …), or `undefined`
 * for any other error.
 */
export function turtleErrorCode(error: unknown): string | undefined {
    let code = (error as { code?: unknown } | null)?.code;
    return typeof code === 'string' && code.startsWith('ERR_TURTLE_') ? code : undefined;
}

/** Whether the items in the selected slot are fuel (an empty slot is not). */
export function isFuel(turtle: TurtleModule): boolean {
    try {
        turtle.refuel(0);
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

/**
 * Burn fuel items from the inventory until the turtle holds `moves` movements' worth of energy (or is full).
 * Restores the selected slot. Returns whether the turtle can now afford `moves`.
 */
export function refuelFor(turtle: TurtleModule, moves: number): boolean {
    if (canAfford(turtle, moves)) return true;
    let selected = turtle.getSelectedSlot();
    try {
        for (let slot = 0; slot < SLOTS && !canAfford(turtle, moves); slot++) {
            if (turtle.getItemCount(slot) === 0) continue;
            turtle.select(slot);
            if (isFuel(turtle)) turtle.refuel();
        }
    } finally {
        turtle.select(selected);
    }
    return canAfford(turtle, moves);
}

/** The first empty slot, or -1 if every slot holds something. */
export function emptySlot(turtle: TurtleModule): number {
    for (let slot = 0; slot < SLOTS; slot++) if (turtle.getItemCount(slot) === 0) return slot;
    return -1;
}

/** The first slot holding `name` (a block / item id), or -1. */
export function findItem(turtle: TurtleModule, name: string): number {
    for (let slot = 0; slot < SLOTS; slot++) {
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
