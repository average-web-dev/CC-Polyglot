// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// refuel — burn fuel items from the turtle's inventory and print the energy level:
//
//   refuel                 one item from the selected slot
//   refuel <count>         up to <count> items from the selected slot
//   refuel all             every slot, until the turtle is full
//   refuel --until <level> every slot, until the turtle holds at least <level> (stops when no fuel is left)

import { fail, parseCount, requireTurtle, usageError, wantsHelp } from '/rom/lib/internal/program';
import { SLOTS } from '/rom/lib/internal/turtle_work';

const USAGE = 'Usage: refuel [count | all] [--until <level>]';

/** Burn up to `limit` items of `slot`; returns how many went. */
function burn(turtle: TurtleModule, slot: number, limit: number | undefined): number {
    if (turtle.getItemCount(slot) === 0) return 0;
    turtle.select(slot);
    if (!turtle.refuel(0).success) return 0;
    let before = turtle.getItemCount(slot);
    turtle.refuel(limit);
    return before - turtle.getItemCount(slot);
}

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let all = false;
    let count: number | undefined;
    let until: number | undefined;
    for (let i = 0; i < args.length; i++) {
        let arg = args[i];
        if (arg === 'all') all = true;
        else if (arg === '--until') {
            until = parseCount(args[++i]);
            if (until === undefined) return usageError(USAGE, `${args[i] ?? ''}: --until needs a level`, 'refuel');
        } else if (parseCount(arg) !== undefined) count = parseCount(arg);
        else return usageError(USAGE, `${arg}: Not a count`, 'refuel');
    }
    let turtle = requireTurtle('refuel');
    if (turtle === undefined) return;
    if (!turtle.isEnergyNeeded()) return void console.log('Turtle does not need fuel');
    let capacity = turtle.getEnergyCapacity();
    if (until !== undefined && until > capacity) return fail('refuel', `${until}: More than the capacity (${capacity})`);

    let target = until ?? capacity;
    let selected = turtle.getSelectedSlot();
    let items = 0;
    try {
        if (!all && until === undefined) {
            if (turtle.getItemCount(selected) === 0) return fail('refuel', `slot ${selected} is empty`);
            items = burn(turtle, selected, count ?? 1);
            if (items === 0) {
                if (turtle.getEnergy() >= capacity) return void console.log(`Fuel level is ${turtle.getEnergy()} (full)`);
                return fail('refuel', `slot ${selected} holds no fuel`);
            }
        } else {
            for (let slot = 1; slot <= SLOTS && turtle.getEnergy() < target; slot++) {
                if (until === undefined) {
                    items += burn(turtle, slot, undefined);
                    continue;
                }
                // One item at a time, so that only what is needed for the level is burnt.
                while (turtle.getEnergy() < target) {
                    let burnt = burn(turtle, slot, 1);
                    if (burnt === 0) break;
                    items += burnt;
                }
            }
            if (items === 0 && turtle.getEnergy() < target) return fail('refuel', 'no fuel in the inventory');
        }
    } finally {
        turtle.select(selected);
    }
    let level = turtle.getEnergy();
    if (until !== undefined && level < until) {
        fail('refuel', `out of fuel items at ${level}, wanted ${until}`);
        return;
    }
    console.log(`Refuelled with ${items} item${items === 1 ? '' : 's'}; fuel level is ${level} / ${capacity}`);
}
