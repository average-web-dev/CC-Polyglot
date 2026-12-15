// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// craft: four planks each in slots 0 and 4 (one above the other) are the pattern for sticks, four more in slot 3 refill
// it. The turtle has the crafting upgrade.
import turtle from 'turtle';
import { spawnSync } from 'child_process';

function craft(...args: string[]): number | null {
    return spawnSync('/rom/bin/turtle/craft', args, { stdio: 'pipe' }).status;
}

function count(name: string): number {
    let total = 0;
    for (let slot = 0, size = turtle.getInventorySize(); slot < size; slot++) {
        if (turtle.getItemDetail(slot)?.name === name) total += turtle.getItemCount(slot);
    }
    return total;
}

function grid(slot: number): number {
    return turtle.getGrid()?.get(slot)?.count ?? 0;
}

// --load lays slots 0 and 4 into grid slots 0 and 3; one craft, after slot 3 refilled the top.
test.eq(0, craft('--load', '1'), 'craft --load 1');
test.eq(4, count('minecraft:stick'), 'one craft');
test.eq(7, grid(0), 'the top grid slot was refilled');
test.eq(3, grid(3), 'the bottom grid slot');

// Without a count it crafts until one plank is left in the bottom slot.
test.eq(0, craft(), 'craft');
test.eq(12, count('minecraft:stick'), 'two more crafts');
test.eq(1, grid(3), 'the pattern stays');

// --all uses up the pattern too.
test.eq(0, craft('--all'), 'craft --all');
test.eq(16, count('minecraft:stick'), 'the last craft');
test.eq(0, grid(3), 'the bottom grid slot is used up');

// --clear moves what is left back; an empty grid has no pattern.
test.eq(0, craft('--clear'), 'craft --clear');
test.eq(0, turtle.getGrid()?.size, 'the grid is empty');
test.eq(4, count('minecraft:oak_planks'), 'the planks are back');
test.eq(1, craft(), 'craft without a pattern fails');

export {};
