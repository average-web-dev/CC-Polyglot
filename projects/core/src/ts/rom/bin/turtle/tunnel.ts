// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// tunnel — dig a tunnel 1 wide and 2 high straight ahead and walk through it:
//
//   tunnel <length> [-t | --torches]     -t places a torch from the inventory every 6 blocks, behind the turtle
//
// Fuel items in the inventory are burnt when the turtle runs low. It stops with a message at bedrock, when the
// inventory has no free slot left, or when it is out of fuel.

import { fail, parseCount, requireTurtle, usageError, wantsHelp } from '/rom/lib/internal/program';
import { Stop, clear, emptySlot, findItem, move, refuelFor } from '/rom/lib/internal/turtle_work';

const USAGE = 'Usage: tunnel <length> [-t | --torches]';
const TORCH = 'minecraft:torch';
const TORCH_EVERY = 6;
const REPORT_EVERY = 8;

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let torches = args.includes('-t') || args.includes('--torches');
    let rest = args.filter((arg) => arg !== '-t' && arg !== '--torches');
    if (rest.length !== 1) return usageError(USAGE);
    let length = parseCount(rest[0]);
    if (length === undefined) return usageError(USAGE, `${rest[0]}: Not a positive length`, 'tunnel');
    let turtle = requireTurtle('tunnel');
    if (turtle === undefined) return;
    if (torches && findItem(turtle, TORCH) === 0) return fail('tunnel', 'no torches in the inventory');

    let done = 0;
    try {
        while (done < length) {
            if (emptySlot(turtle) === 0) throw new Stop('inventory full');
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
    if (slot === 0) return;
    let selected = turtle.getSelectedSlot();
    turtle.turnLeft();
    turtle.turnLeft();
    turtle.select(slot);
    turtle.place();
    turtle.select(selected);
    turtle.turnLeft();
    turtle.turnLeft();
}
