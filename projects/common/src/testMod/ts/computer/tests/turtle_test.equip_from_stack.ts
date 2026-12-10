// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Equipment from a stack (#81): the turtle takes one cctest:energy_cell of two, which then holds its own energy; the
// other one stays in the slot, and the equipped one comes back on its own with its charge.
// The turtle starts with 2000 fuel; slot 1 holds two empty energy cells (10000 FE each).
import peripheral from 'peripheral';
import turtle from 'turtle';

type Cell = Device<IPeripheral & AbstractEnergyMethods & EquipmentEnergyExtras>;

/** The equipped cell's device. */
function findCell(): Cell | undefined {
    let [device] = peripheral.find('turtle_equipment', (d) => d.types.includes('energy_storage'));
    return device as Cell | undefined;
}

turtle.select(1);
test.eq(true, turtle.equipLeft().success, 'equip one cell of the stack');
test.eq(1, turtle.getItemCount(1), 'the other cell stays in the slot');

let cell = findCell()!;
test.assert(cell !== undefined, 'a turtle_equipment device with an energy_storage');
test.eq(10000, cell.getEnergyCapacity(), 'the capacity of one cell');
test.eq(0, cell.getEnergy(), 'empty at first');
test.eq(1500, cell.pullEnergyFromTurtle(1500), 'charge the equipped cell');
test.eq(1500, cell.getEnergy());

// Unequip into slot 2: the charged cell does not stack with the empty one.
turtle.select(2);
test.eq(true, turtle.equipLeft().success, 'unequip');
test.eq(1, turtle.getItemCount(1), 'the empty cell is still alone');
test.eq(1, turtle.getItemCount(2), 'one cell came back');
test.eq('cctest:energy_cell', turtle.getItemDetail(2)?.name);

test.eq(true, turtle.equipLeft().success, 'equip it again');
let again = findCell();
test.assert(again !== undefined, 'a turtle_equipment device again');
test.eq(1500, again.getEnergy(), 'the charge came back');

export {};
