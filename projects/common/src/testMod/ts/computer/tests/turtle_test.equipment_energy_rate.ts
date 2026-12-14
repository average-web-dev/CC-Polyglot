// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// An equipped battery moves energy to and from the turtle at most at the turtle's rates in one call, and
// `refuel --battery` calls it until the battery is empty. The turtle starts with 9000 fuel; slot 0 holds an empty
// cctest:battery (10000 FE).
import { spawnSync } from 'child_process';
import peripheral from 'peripheral';
import turtle from 'turtle';

type Battery = Device<IPeripheral & AbstractEnergyMethods & EquipmentEnergyExtras>;

turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the battery');
let [battery] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage')) as unknown as Battery[];

// The defaults of a normal turtle: full in about 10 seconds.
test.eq(2000, turtle.getMaxChargeRate());
test.eq(2000, turtle.getMaxDischargeRate());

test.eq(2000, battery.pullEnergyFromTurtle(), 'one call gives at most the discharge rate');
test.eq(500, battery.pullEnergyFromTurtle(500), 'a smaller limit');
test.eq(2000, battery.pullEnergyFromTurtle());
test.eq(4500, battery.getEnergy());
test.eq(4500, turtle.getEnergy());

test.eq(2000, battery.pushEnergyToTurtle(), 'one call takes at most the charge rate');
test.eq(2500, battery.getEnergy());

let result = spawnSync('/rom/bin/turtle/refuel', ['--battery'], { stdio: 'pipe' });
test.eq(0, result.status, result.stderr);
test.eq(0, battery.getEnergy(), 'refuel takes the rest in several calls');
test.eq(9000, turtle.getEnergy());
