// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip / unequip on a turtle: an item is plugged into the first free module slot, and a module taken out by its device
// name or its module slot goes back into the inventory; a hand gets the stack of a slot and gives back what it held.
// Slots at the start: 0 a wireless modem, 1 a diamond pickaxe; the turtle has hands.
import { spawnSync } from 'child_process';

function run(name: string, ...args: string[]) {
    let result = spawnSync('/rom/bin/' + name, args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

let equip = run('equip');
test.eq(0, equip.status, equip.err);
let [, device] = /^Plugged in .+ as (\S+) \(module slot 0\)\n$/.exec(equip.out) ?? [];
test.assert(device !== undefined, equip.out);
test.eq('equip: slot 0 is empty\n', run('equip').err, 'the modem is a module now');
test.eq('equip: Not a module\n', run('equip', 'module', '1').err, 'a pickaxe is no module');
test.eq('equip: top: A turtle takes modules or items in its hands\n', run('equip', '1', 'top').err);

let byName = run('unequip', device);
test.eq(0, byName.status, byName.err);
test.eq(`Took out Wireless Modem (${device})\n`, byName.out);

test.eq(0, run('equip').status, 'the modem is back in slot 0');
let bySlot = run('unequip', '0');
test.eq(0, bySlot.status, bySlot.err);

test.eq('unequip: Nothing to unequip\n', run('unequip').err, 'nothing left');
test.eq('unequip: 1: No such module\n', run('unequip', '1').err);
test.eq(1, run('unequip', '1').status);

let pickaxe = run('equip', 'right', '1');
test.eq(0, pickaxe.status, pickaxe.err);
test.eq('The right hand holds Diamond Pickaxe\n', pickaxe.out);
test.eq('Diamond Pickaxe went into slot 1\n', run('equip', 'right', '1').out, 'an empty slot takes the hand\'s item');
test.eq('equip: slot 2 and the left hand are empty\n', run('equip', 'left', '2').err);

test.eq('The left hand holds Wireless Modem\n', run('equip', 'left', '0').out);
test.eq('Took Wireless Modem out of the left hand\n', run('unequip', 'left').out);
test.eq('unequip: The left hand is empty\n', run('unequip', 'left').err);

export {};
