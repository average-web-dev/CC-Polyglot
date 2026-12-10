// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip / unequip on a pocket computer: the speaker in the player's inventory goes onto the pocket computer and back.
import systemPromises from 'system/promises';
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/lang/js/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// The pocket computer's player is known a moment after it starts: `equip` fails with "Cannot find player" until then.
for (let ticks = 0; ticks < 200 && run('unequip').err.includes('Cannot find player'); ticks++) await systemPromises.sleep(1);

test.eq(2, run('equip', 'sideways').status, 'usage');
test.eq('equip: a pocket computer takes no slot\n', run('equip', '3').err);
test.eq('equip: left: A pocket computer only has a back\n', run('equip', 'left').err);

let equip = run('equip');
test.eq(0, equip.status, equip.err);
test.eq('Equipped the back\n', equip.out);

let unequip = run('unequip');
test.eq(0, unequip.status, unequip.err);
test.eq('Unequipped the back\n', unequip.out);

test.eq('unequip: Nothing to unequip\n', run('unequip', 'back').err, 'nothing left to unequip');
test.eq(1, run('unequip').status);

export {};
