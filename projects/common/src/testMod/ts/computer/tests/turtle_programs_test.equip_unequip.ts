// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip / unequip on a turtle: the free side is found without asking (a modem sits on the right), and the upgrade
// that is taken off goes back into the inventory.
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/lang/js/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

let equip = run('equip');
test.eq(0, equip.status, equip.err);
test.assert(/^Equipped .+ on the left\n$/.test(equip.out), equip.out);
test.eq('equip: slot 1 is empty\n', run('equip').err, 'the pickaxe is on the turtle now');
test.eq('equip: back: A turtle has a left and a right side\n', run('equip', '1', 'back').err);

let left = run('unequip', 'left');
test.eq(0, left.status, left.err);
test.assert(/^Unequipped .+ from the left\n$/.test(left.out), left.out);

// Only the right side has an upgrade left: found without asking.
let right = run('unequip');
test.eq(0, right.status, right.err);
test.assert(/from the right\n$/.test(right.out), right.out);

test.eq('unequip: Nothing to unequip\n', run('unequip').err, 'nothing left');
test.eq(1, run('unequip').status);

export {};
