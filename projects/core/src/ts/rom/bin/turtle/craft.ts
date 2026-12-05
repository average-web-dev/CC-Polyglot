// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// craft — craft with the recipe laid out in the turtle's inventory (needs a crafting table upgrade):
// `craft [count]` crafts up to <count> items (default 64).

import peripheral from 'peripheral';
import { fail, parseCount, requireTurtle, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: craft [count]';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    if (args.length > 1) return usageError(USAGE);
    let count = args.length === 0 ? 64 : parseCount(args[0]);
    if (count === undefined) return usageError(USAGE, `${args[0]}: Not a positive count`, 'craft');
    if (requireTurtle('craft') === undefined) return;
    let table = peripheral.find('workbench')[0];
    if (table === undefined) return fail('craft', 'no crafting table equipped');
    let result = table.craft(count);
    if (!result.success) return fail('craft', result.reason);
    console.log('Crafted');
}
