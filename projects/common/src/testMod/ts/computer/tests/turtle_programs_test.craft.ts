// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// craft: two stacks of planks, one above the other, make sticks.
import turtle from 'turtle';
import { spawnSync } from 'child_process';

let result = spawnSync('/rom/lang/js/bin/turtle/craft', [], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
let sticks = 0;
for (let slot = 1; slot <= 16; slot++) {
    if (turtle.getItemCount(slot) > 0 && turtle.getItemDetail(slot)?.name === 'minecraft:stick') sticks += turtle.getItemCount(slot);
}
test.assert(sticks > 0, 'sticks were crafted');

export {};
