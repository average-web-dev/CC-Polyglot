// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// craft — craft with the pattern in the turtle's crafting grid (#97 P3): the filled grid slots are refilled from the
// inventory and crafted, keeping one item in every slot so the pattern stays (`--all` uses those up as well).
// `--load` lays the inventory's top-left 3 × 3 into an empty grid first; `--clear` empties the grid.

import { defineCommand } from 'util';
import { actionFailed, fail, requireTurtle } from '/rom/lib/internal/program';
import { turtleErrorCode } from '/rom/lib/internal/turtle_work';

/** The most crafts, as the turtle crafts at most a stack at once. */
const MAX_CRAFTS = 64;
const GRID_WIDTH = 3;

export const command = defineCommand({
    name: 'craft',
    description: 'Craft with the pattern in the turtle\'s crafting grid, refilled from its inventory (needs the crafting upgrade).',
    options: {
        all: { short: 'a', description: 'Use up the pattern too, instead of keeping one item in every grid slot' },
        load: { short: 'l', description: 'Lay the inventory\'s top-left 3 × 3 into the empty grid first' },
        clear: { short: 'c', description: 'Move everything in the grid back into the inventory, and craft nothing' },
    },
    positionals: [{ name: 'count', type: 'integer', min: 1, description: 'At most this many crafts (default: as many as the items allow)' }],
    examples: ['craft', 'craft 4', 'craft --load', 'craft --all', 'craft --clear'],
});

type Turtle = TurtleModule;
type Pattern = Map<number, ItemBasicDetail>;

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let turtle = requireTurtle('craft');
    if (turtle === undefined) return;
    if (!turtle.hasCrafting()) return fail('craft', 'no crafting upgrade fitted');

    let selected = turtle.getSelectedSlot();
    try {
        if (args.get('clear')) {
            console.log(`Moved ${turtle.clearGrid()} items back`);
            return;
        }
        if (args.get('load') && !load(turtle)) return;

        let pattern = turtle.getGrid() ?? new Map();
        if (pattern.size === 0) return fail('craft', 'the crafting grid is empty: lay out a pattern first (craft --load)');
        turtle.craft(0);

        let crafted = craft(turtle, pattern, args.positionals.count ?? Infinity, args.get('all') ? 0 : 1);
        if (crafted === 0) return fail('craft', 'not enough items for the pattern');
        console.log(`Crafted ${crafted} times`);
    } catch (e) {
        if (turtleErrorCode(e) === 'ERR_TURTLE_NO_RECIPE') return fail('craft', 'no recipe matches the pattern');
        return actionFailed('craft', e);
    } finally {
        turtle.select(selected);
    }
}

/** Lay the inventory's top-left 3 × 3 into the empty grid; false (after the message) if the grid holds items. */
function load(turtle: Turtle): boolean {
    if ((turtle.getGrid()?.size ?? 0) > 0) {
        fail('craft', 'the crafting grid is not empty (craft --clear first)');
        return false;
    }
    let width = Math.round(Math.sqrt(turtle.getInventorySize()));
    for (let y = 0; y < GRID_WIDTH; y++) {
        for (let x = 0; x < GRID_WIDTH; x++) {
            let slot = x + y * width;
            if (turtle.getItemCount(slot) === 0) continue;
            turtle.select(slot);
            turtle.toGrid(x + y * GRID_WIDTH);
        }
    }
    return true;
}

/** Refill the pattern and craft until `count` crafts are done or the items run out; the crafts done. */
function craft(turtle: Turtle, pattern: Pattern, count: number, keep: number): number {
    let crafted = 0;
    while (crafted < count) {
        refill(turtle, pattern);
        let grid = turtle.getGrid() ?? new Map();
        let possible = MAX_CRAFTS;
        for (let [slot, wanted] of pattern) {
            let held = grid.get(slot);
            possible = held !== undefined && sameItem(held, wanted) ? Math.min(possible, held.count - keep) : 0;
            if (possible <= 0) return crafted;
        }
        let crafts = Math.min(possible, count - crafted);
        turtle.craft(crafts);
        crafted += crafts;
    }
    return crafted;
}

/** Top every pattern slot up with matching items from the inventory. */
function refill(turtle: Turtle, pattern: Pattern): void {
    for (let [gridSlot, wanted] of pattern) {
        for (let slot = 0, size = turtle.getInventorySize(); slot < size; slot++) {
            let item = turtle.getItemDetail(slot);
            if (item === null || !sameItem(item, wanted)) continue;
            turtle.select(slot);
            try {
                turtle.toGrid(gridSlot);
            } catch (e) {
                if (turtleErrorCode(e) === 'ERR_TURTLE_NO_SPACE') break;
                throw e;
            }
            if (turtle.getItemCount(slot) > 0) break;
        }
    }
}

function sameItem(a: ItemBasicDetail, b: ItemBasicDetail): boolean {
    return a.name === b.name && a.nbt === b.nbt;
}
