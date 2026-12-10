// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// craft — craft with the recipe laid out in the turtle's inventory (needs a crafting table upgrade):
// `craft [count]` crafts up to <count> items (default 64).

import peripheral from 'peripheral';
import { defineCommand } from 'util';
import { actionFailed, fail, requireTurtle } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'craft',
    description: 'Craft with the recipe laid out in the turtle\'s inventory (needs a crafting table upgrade).',
    positionals: [{ name: 'count', type: 'integer', min: 1, description: 'At most this many items (default 64)' }],
    examples: ['craft', 'craft 4'],
});

export function main(argv: string[]): void {
    let count = command.parse(argv).positionals.count ?? 64;
    if (requireTurtle('craft') === undefined) return;
    let table = peripheral.find('workbench')[0];
    if (table === undefined) return fail('craft', 'no crafting table equipped');
    try {
        table.craft(count);
    } catch (e) {
        return actionFailed('craft', e);
    }
    console.log('Crafted');
}
