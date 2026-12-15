// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A battery module of a turtle (#81, #133, #97): its turtle_module device (an energy_storage) is part of the turtle's
// energy, which fills it to the turtle's fill ratio; it keeps its energy when it is taken out.
// The turtle starts with 2000 fuel; slot 0 holds an empty cctest:battery (10000 FE).
import { spawnSync } from 'child_process';
import peripheral from 'peripheral';
import systemPromises from 'system/promises';
import turtle from 'turtle';

type Battery = Device<IPeripheral & AbstractEnergyMethods>;

/** The battery module's device. */
function findBattery(): Battery | undefined {
    let [device] = peripheral.find('turtle_module', (d) => d.types.includes('energy_storage'));
    return device as Battery | undefined;
}

/** Wait a tick at a time until `done` holds. */
async function until(what: string, done: () => boolean): Promise<void> {
    for (let i = 0; i < 100; i++) {
        if (done()) return;
        await systemPromises.sleep(1);
    }
    throw new Error(`timed out waiting until ${what}`);
}

let own = turtle.getEnergyCapacity();
turtle.select(0);
let name = turtle.equipModule();

let battery = findBattery()!;
test.assert(battery !== undefined, 'a turtle_module device with an energy_storage');
// The device's type is the placed block's, else the item's id, and its id is named after it; the carrier and what the
// item holds are further types.
test.eq('cctest:battery', battery.types[0]);
test.assert(battery.types.includes('turtle_module'), `types: ${battery.types.join(', ')}`);
test.assert(battery.id.startsWith('cctest:battery_'), `id: ${battery.id}`);
test.eq(10000, battery.getEnergyCapacity());

// The turtle's energy and capacity are the sums; the turtle evens out the fill ratios, so the battery takes its share.
test.eq(own + 10000, turtle.getEnergyCapacity(), 'the battery adds its capacity');
test.eq(2000, turtle.getEnergy(), 'the sum');
let share = Math.floor(2000 * 10000 / (own + 10000));
await until(`the battery holds its share (${share})`, () => Math.abs(battery.getEnergy() - share) <= 2);
test.eq(2000, turtle.getEnergy(), 'evening out moves no energy in or out');

// Battery modules are no source of refuel's.
let option = spawnSync('/rom/bin/turtle/refuel', ['--battery'], { stdio: 'pipe' });
test.eq(2, option.status, option.stderr);

// Taken out into slot 1: the battery keeps its energy, and the turtle has it again once plugged in.
let kept = battery.getEnergy();
turtle.select(1);
test.eq(true, turtle.unequipModule(name), 'take it out');
test.eq('cctest:battery', turtle.getItemDetail(1)?.name);
test.eq(kept, turtle.getItemDetail(1, true)?.energy?.stored, 'the battery keeps its energy');
test.eq(2000 - kept, turtle.getEnergy(), 'which left the turtle with it');
test.eq(own, turtle.getEnergyCapacity());
turtle.equipModule();
test.eq(2000, turtle.getEnergy(), 'the energy came back');

export {};
