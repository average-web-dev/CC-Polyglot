// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A battery equipped on a turtle (#81): its turtle_equipment device (an energy_storage) is charged from the turtle and
// charges it back (`refuel --battery`), and keeps its energy when it is unequipped.
// The turtle starts with 2000 fuel; slot 1 holds an empty cctest:battery (10000 FE).
import { spawnSync } from 'child_process';
import peripheral from 'peripheral';
import turtle from 'turtle';

type Battery = Device<IPeripheral & AbstractEnergyMethods & EquipmentEnergyExtras>;

function refuel(...args: string[]) {
    let result = spawnSync('/rom/bin/turtle/refuel', args, { stdio: 'pipe' });
    return { status: result.status, out: result.stdout, err: result.stderr };
}

/** The equipped battery's device. */
function findBattery(): Battery | undefined {
    let [device] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
    return device as Battery | undefined;
}

turtle.select(1);
test.eq(true, turtle.equipLeft(), 'equip the battery');

let battery = findBattery()!;
test.assert(battery !== undefined, 'a turtle_equipment device with an energy_storage');
// The device's type is the placed block's, else the item's id, and its id is named after it; the carrier and what the
// item holds are further types.
test.eq('cctest:battery', battery.types[0]);
test.assert(battery.types.includes('turtle_equipment'), `types: ${battery.types.join(', ')}`);
test.assert(battery.id.startsWith('cctest:battery_'), `id: ${battery.id}`);
test.eq(10000, battery.getEnergyCapacity());
test.eq(0, battery.getEnergy(), 'empty at first');

test.eq(1500, battery.pullEnergyFromTurtle(1500), 'charge the battery from the turtle');
test.eq(500, turtle.getEnergy());
test.eq(1500, battery.getEnergy());

let until = refuel('--battery', '--until', '1000');
test.eq(0, until.status, until.err);
test.eq('Charged 500 from the batteries; fuel level is 1000 / ' + turtle.getEnergyCapacity() + '\n', until.out);
test.eq(1000, battery.getEnergy());

let all = refuel('-b');
test.eq(0, all.status, all.err);
test.eq(2000, turtle.getEnergy(), 'the rest of the battery');
test.eq(0, battery.getEnergy());

let empty = refuel('-b');
test.eq(1, empty.status);
test.eq('refuel: the batteries are empty\n', empty.err);

// Unequip into slot 2: the battery keeps its charge, and has it again once equipped.
test.eq(300, battery.pullEnergyFromTurtle(300));
turtle.select(2);
test.eq(true, turtle.equipLeft(), 'unequip');
test.eq('cctest:battery', turtle.getItemDetail(2)?.name);
test.eq(true, turtle.equipLeft(), 'equip again');
let again = findBattery();
test.assert(again !== undefined, 'a turtle_equipment device again');
test.eq(300, again.getEnergy(), 'the charge came back');

export {};
