// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A multi-tank module of a turtle (#104, #97): one fluid_storage holding several fluids side by side.
// In front: a water source (walled in). Above: a lava cauldron. Slots at the start: 0 a multi-tank, 1 an empty bucket.
import peripheral from 'peripheral';
import turtle from 'turtle';

type Tank = Device<IPeripheral & AbstractFluidMethods & EquipmentTankExtras>;

/** The fluids as text, in the tank's order. */
function fluids(tank: Tank): string {
    return [...tank.tanks().values()].map((t) => `${t.name} ${t.amount}`).join(', ');
}

turtle.select(0);
let name = turtle.equipModule();
let tank = peripheral.wrap(name) as unknown as Tank;
test.assert(tank.types.includes('fluid_storage'), 'a turtle_module device with a fluid_storage');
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

turtle.select(2);
test.eq(true, turtle.unequipModule(name), 'take it out into slot 2');
let again = peripheral.wrap(turtle.equipModule()) as unknown as Tank;
test.eq('minecraft:lava 900', fluids(again), 'the lava came back');

export {};
