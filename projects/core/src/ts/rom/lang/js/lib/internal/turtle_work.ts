// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/lib/internal/turtle_work.ts — what the digging programs (tunnel, excavate) share: fuel from the inventory,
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
        for (let slot = 1; slot <= SLOTS && !canAfford(turtle, moves); slot++) {
            if (turtle.getItemCount(slot) === 0) continue;
            turtle.select(slot);
            if (turtle.refuel(0).success) turtle.refuel();
        }
    } finally {
        turtle.select(selected);
    }
    return canAfford(turtle, moves);
}

/** The first empty slot, or 0 if every slot holds something. */
export function emptySlot(turtle: TurtleModule): number {
    for (let slot = 1; slot <= SLOTS; slot++) if (turtle.getItemCount(slot) === 0) return slot;
    return 0;
}

/** The first slot holding `name` (a block / item id), or 0. */
export function findItem(turtle: TurtleModule, name: string): number {
    for (let slot = 1; slot <= SLOTS; slot++) {
        if (turtle.getItemCount(slot) > 0 && turtle.getItemDetail(slot)?.name === name) return slot;
    }
    return 0;
}

/** What a failed dig means: bedrock (or another unbreakable block) is in the way. */
export function isUnbreakable(reason: string): boolean {
    return /unbreakable/i.test(reason);
}

type Direction = 'forward' | 'up' | 'down';

const MOVES: Record<Direction, (t: TurtleModule) => Result> = {
    forward: (t) => t.forward(), up: (t) => t.up(), down: (t) => t.down(),
};
const DIGS: Record<Direction, (t: TurtleModule) => Result> = {
    forward: (t) => t.dig(), up: (t) => t.digUp(), down: (t) => t.digDown(),
};
const DETECTS: Record<Direction, (t: TurtleModule) => boolean> = {
    forward: (t) => t.detect(), up: (t) => t.detectUp(), down: (t) => t.detectDown(),
};
const ATTACKS: Record<Direction, (t: TurtleModule) => Result> = {
    forward: (t) => t.attack(), up: (t) => t.attackUp(), down: (t) => t.attackDown(),
};

/** Waits `ticks` game ticks (system.sleep; tests pass something faster). */
export type Wait = (ticks: number) => void;

const sleep: Wait = (ticks) => system.sleep(ticks);

/**
 * Clear the block in `direction` (if there is one). Throws `Stop` for bedrock; an obstacle that cannot be dug
 * (a mob, an entity) is left to the move's retries.
 */
export function clear(turtle: TurtleModule, direction: Direction, wait: Wait = sleep): void {
    for (let tries = 0; tries < MOVE_RETRIES && DETECTS[direction](turtle); tries++) {
        let result = DIGS[direction](turtle);
        if (!result.success && isUnbreakable(result.reason)) throw new Stop('reached bedrock', true);
        if (!result.success) throw new Stop(result.reason);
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
        let result = MOVES[direction](turtle);
        if (result.success) return;
        last = result.reason;
        if (/fuel/i.test(last)) throw new Stop('out of fuel');
        ATTACKS[direction](turtle);
    }
    throw new Stop(last === '' ? 'cannot move' : last);
}
