// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip / unequip on a pocket computer: the speaker in the player's inventory goes onto the pocket computer and back.
import systemPromises from 'system/promises';
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// The pocket computer's player is known a moment after it starts: `equip` fails with "Cannot find player" until then.
for (let ticks = 0; ticks < 200 && run('unequip').err.includes('Cannot find player'); ticks++) await systemPromises.sleep(1);

test.eq(2, run('equip', 'sideways').status, 'usage');
test.eq('equip: a pocket computer takes no slot\n', run('equip', '3').err);
test.eq(2, run('equip', 'left').status, 'sides are gone: usage');
test.eq('equip: A pocket computer has a top and a bottom slot\n', run('equip', 'module').err);

let equip = run('equip');
test.eq(0, equip.status, equip.err);
test.eq('Equipped the top\n', equip.out);

let unequip = run('unequip');
test.eq(0, unequip.status, unequip.err);
test.eq('Unequipped the top\n', unequip.out);

// TODO(#97): temporary second pocket slot. Without a side, unequip takes the top upgrade, else the bottom one.
let bottom = run('equip', 'bottom');
test.eq(0, bottom.status, bottom.err);
test.eq('Equipped the bottom\n', bottom.out);
test.eq('Unequipped the bottom\n', run('unequip').out);

test.eq('unequip: Nothing to unequip\n', run('unequip', 'top').err, 'nothing left to unequip');
test.eq(1, run('unequip').status);

export {};
