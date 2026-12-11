// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// energy — print the turtle's energy level: `Energy: 4200 / 20000 (21 %)`, or JSON with --json.

import { defineCommand } from 'util';
import { requireTurtle } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'energy',
    description: 'Print the energy the turtle holds, its capacity and how many moves it pays for.',
    options: {
        json: { short: 'j', description: 'Print a JSON object (energy, capacity, perMove, moves, needed) for scripts' },
    },
    examples: ['energy', 'energy --json'],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let turtle = requireTurtle('energy');
    if (turtle === undefined) return;
    let energy = turtle.getEnergy();
    let capacity = turtle.getEnergyCapacity();
    let perMove = turtle.getEnergyPerMovement();
    let needed = turtle.isEnergyNeeded();
    let moves = perMove > 0 ? Math.floor(energy / perMove) : null;

    if (args.get('json')) return void console.log(JSON.stringify({ energy, capacity, perMove, moves, needed }));
    let percent = capacity > 0 ? Math.floor((energy * 100) / capacity) : 0;
    console.log(`Energy: ${energy} / ${capacity} (${percent} %)`);
    if (!needed) console.log('Moving needs no energy');
    else if (moves !== null) console.log(`Moves: ${moves} (${perMove} each)`);
}
