// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A multi-tank equipped on a turtle (#104): one fluid_storage holding several fluids side by side.
// In front: a water source (walled in). Above: a lava cauldron. Slots at the start: 0 a multi-tank, 1 an empty bucket.
import peripheral from 'peripheral';
import turtle from 'turtle';

type Tank = Device<IPeripheral & AbstractFluidMethods & EquipmentTankExtras>;

/** The fluids as text, in the tank's order. */
function fluids(tank: Tank): string {
    return [...tank.tanks().values()].map((t) => `${t.name} ${t.amount}`).join(', ');
}

turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the multi-tank');
let [tank] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage')) as Tank[];
test.assert(tank !== undefined, 'a turtle_equipment device with a fluid_storage');
test.eq('cc_polyglot:multi_tank', tank.types[0], 'the device type is the item id');
test.eq(8000, tank.getCapacity());
test.eq('', fluids(tank), 'empty at first');

test.eq(1000, tank.pump(), 'pump the water source');
test.eq(1000, tank.pumpUp(), 'pump the lava cauldron');
test.eq('minecraft:water 1000, minecraft:lava 1000', fluids(tank), 'water and lava side by side');

test.eq(100, tank.burn(100), 'burn the lava, not the water before it');
test.eq('minecraft:lava', turtle.getBurner().fuel);
test.eq('minecraft:water 1000, minecraft:lava 900', fluids(tank));

test.eq(1000, tank.fill(1), 'fill the bucket with the first fluid');
test.eq('minecraft:water_bucket', turtle.getItemDetail(1)?.name);
test.eq('minecraft:lava 900', fluids(tank), 'the lava is left');

test.eq(true, turtle.equipLeft(), 'unequip');
test.eq(true, turtle.equipLeft(), 'equip again');
let [again] = peripheral.find('turtle_equipment', (d) => d.types.includes('fluid_storage')) as Tank[];
test.eq('minecraft:lava 900', fluids(again), 'the lava came back');

export {};
