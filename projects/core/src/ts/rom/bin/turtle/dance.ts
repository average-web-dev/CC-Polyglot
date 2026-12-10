// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// dance — the turtle spins, hops and rings the bell, and ends where it started.

import system from 'system';
import { defineCommand } from 'util';
import { requireTurtle } from '/rom/lib/internal/program';
import { canAfford, turtleErrorCode } from '/rom/lib/internal/turtle_work';
import { CSI } from '/rom/lib/tty';

export const command = defineCommand({
    name: 'dance',
    description: 'The turtle spins, hops and rings the bell, and ends where it started.',
});

export function main(argv: string[]): void {
    command.parse(argv);
    let turtle = requireTurtle('dance');
    if (turtle === undefined) return;
    process.stdout.write(CSI.bell);
    for (let round = 0; round < 2; round++) {
        for (let i = 0; i < 4; i++) turtle.turnLeft();
        for (let i = 0; i < 4; i++) turtle.turnRight();
    }
    // A hop needs energy and room; a turtle that cannot hop just spins.
    for (let i = 0; i < 2; i++) {
        if (!canAfford(turtle, 2) || !hop(turtle)) break;
        turtle.turnRight();
        turtle.down();
        turtle.turnLeft();
        system.sleep(2);
    }
    console.log('Ta-da!');
}

/** Move up; false when something is in the way. */
function hop(turtle: TurtleModule): boolean {
    try {
        return turtle.up();
    } catch (e) {
        if (turtleErrorCode(e) === undefined) throw e;
        return false;
    }
}
