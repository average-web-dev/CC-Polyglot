// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel — dig a tunnel 1 wide and 2 high straight ahead and walk through it, with a pickaxe in a hand:
//
//   tunnel <length> [-t | --torches]     -t places a torch from the inventory every 6 blocks, behind the turtle
//
// Fuel items in the inventory are burnt when the turtle runs low. It stops with a message at bedrock, when the
// inventory has no free slot left, or when it is out of fuel.

import { defineCommand } from 'util';
import { fail, requireTurtle } from '/rom/lib/internal/program';
import { Stop, clear, emptySlot, findItem, move, placeFrom, refuelFor, requireMiningTool, turtleErrorCode } from '/rom/lib/internal/turtle_work';

export const command = defineCommand({
    name: 'tunnel',
    description: 'Dig a tunnel 1 wide and 2 high straight ahead and walk through it, with a pickaxe in one of the '
        + 'turtle\'s hands (torches go into the other for a moment). Fuel items in the inventory are burnt when needed; '
        + 'it stops at bedrock, with a full inventory or out of fuel.',
    options: {
        torches: { short: 't', description: 'Place a torch from the inventory every 6 blocks' },
    },
    positionals: [{ name: 'length', required: true, type: 'integer', min: 1, description: 'Blocks to dig' }],
    examples: ['tunnel 20', 'tunnel -t 64'],
});
const TORCH = 'minecraft:torch';
const TORCH_EVERY = 6;
const REPORT_EVERY = 8;

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let torches = args.get('torches');
    let length = args.positionals.length;
    let turtle = requireTurtle('tunnel');
    if (turtle === undefined || !requireMiningTool(turtle, 'tunnel')) return;
    if (torches && findItem(turtle, TORCH) === -1) return fail('tunnel', 'no torches in the inventory');

    let done = 0;
    try {
        while (done < length) {
            if (emptySlot(turtle) === -1) throw new Stop('inventory full');
            if (!refuelFor(turtle, 1)) throw new Stop('out of fuel');
            move(turtle, 'forward');
            done++;
            clear(turtle, 'up');
            // The torch goes to the block just left behind (a torch has no collision, the tunnel stays walkable).
            if (torches && done > TORCH_EVERY && (done - 1) % TORCH_EVERY === 0) placeTorchBehind(turtle);
            if (done % REPORT_EVERY === 0) console.log(`${done} / ${length}`);
        }
    } catch (error) {
        if (!(error instanceof Stop)) throw error;
        return fail('tunnel', `${error.message} after ${done} of ${length} blocks`);
    }
    console.log(`Dug ${length} blocks`);
}

function placeTorchBehind(turtle: TurtleModule): void {
    let slot = findItem(turtle, TORCH);
    if (slot === -1) return;
    turtle.turnLeft();
    turtle.turnLeft();
    try {
        placeFrom(turtle, slot, 'forward');
    } catch (e) {
        // No room or no support for a torch there: go on without it.
        if (turtleErrorCode(e) === undefined) throw e;
    } finally {
        turtle.turnLeft();
        turtle.turnLeft();
    }
}
