// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip / unequip on a pocket computer: the speaker in the player's inventory goes into a module slot and back.
import systemPromises from 'system/promises';
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

// The pocket computer's player is known a moment after it starts: `equip` fails with "Cannot find player" until then.
for (let ticks = 0; ticks < 200 && run('unequip').err.includes('Cannot find player'); ticks++) await systemPromises.sleep(1);

test.eq(2, run('equip', 'sideways').status, 'usage');
test.eq('equip: top: A pocket computer takes modules\n', run('equip', 'top').err, 'the top and bottom slots are gone');
test.eq('equip: The pocket computer has no module slot 5\n', run('equip', 'module', '5').err);

// Into the first free module slot, named after its device.
let equip = run('equip');
test.eq(0, equip.status, equip.err);
let match = /^Plugged in Speaker as (\S+) \(module slot 0\)\n$/.exec(equip.out);
test.assert(match !== null, equip.out);
let name = match![1];

let unequip = run('unequip', name);
test.eq(0, unequip.status, unequip.err);
test.eq(`Took out Speaker (${name})\n`, unequip.out);

// Into a given module slot, out by its number.
let second = run('equip', 'module', '1');
test.eq(0, second.status, second.err);
test.assert(second.out.endsWith('(module slot 1)\n'), second.out);
test.eq(0, run('unequip', '1').status);

test.eq('unequip: 1: No such module\n', run('unequip', '1').err, 'nothing left to unequip');
test.eq('unequip: Nothing to unequip\n', run('unequip').err);
test.eq(1, run('unequip').status);

export {};
