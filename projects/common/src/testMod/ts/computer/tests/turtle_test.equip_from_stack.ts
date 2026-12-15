// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A module from a stack (#81, #97): the turtle takes one cctest:energy_cell of two, which then holds its own energy
// (the turtle fills it to its fill ratio, #133); the other one stays in the slot, and the module comes back on its own
// with its charge.
// The turtle starts with 2000 fuel; slot 0 holds two empty energy cells (10000 FE each).
import peripheral from 'peripheral';
import systemPromises from 'system/promises';
import turtle from 'turtle';

type Cell = Device<IPeripheral & AbstractEnergyMethods>;

/** The cell module's device. */
function findCell(): Cell | undefined {
    let [device] = peripheral.find('turtle_module', (d) => d.types.includes('energy_storage'));
    return device as Cell | undefined;
}

turtle.select(0);
let name = turtle.equipModule();
test.eq(1, turtle.getItemCount(0), 'the other cell stays in the slot');

let cell = findCell()!;
test.assert(cell !== undefined, 'a turtle_module device with an energy_storage');
test.eq(10000, cell.getEnergyCapacity(), 'the capacity of one cell');
for (let i = 0; i < 100 && cell.getEnergy() === 0; i++) await systemPromises.sleep(1);
let charge = cell.getEnergy();
test.assert(charge > 0, 'the turtle charged the cell module');

// Taken out into slot 1: the charged cell does not stack with the empty one.
turtle.select(1);
test.eq(true, turtle.unequipModule(name), 'take it out');
test.eq(1, turtle.getItemCount(0), 'the empty cell is still alone');
test.eq(1, turtle.getItemCount(1), 'one cell came back');
test.eq('cctest:energy_cell', turtle.getItemDetail(1)?.name);
test.eq(charge, turtle.getItemDetail(1, true)?.energy?.stored, 'with its charge');
test.eq(2000 - charge, turtle.getEnergy());

turtle.equipModule();
let again = findCell();
test.assert(again !== undefined, 'a turtle_module device again');
test.eq(2000, turtle.getEnergy(), 'the charge came back');

export {};
