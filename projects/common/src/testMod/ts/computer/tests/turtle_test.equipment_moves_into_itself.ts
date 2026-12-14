// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Equipped items that move things into themselves (#124): a box pulling from its own side lost the items, as two copies
// of the item were written back. Nothing may be lost or made, by side name or by id, for items, fluids and energy.
// The item details say what each item holds.
// Slots at the start: 0 a shulker box, 1 32 dirt, 2 a tank, 3 a lava bucket, 4 an empty cctest:battery; 2000 fuel.
import peripheral from 'peripheral';
import systemPromises from 'system/promises';
import turtle from 'turtle';

type Box = Device<IPeripheral & AbstractInventoryMethods & EquipmentInventoryExtras>;
type Tank = Device<IPeripheral & AbstractFluidMethods & EquipmentTankExtras>;
type Battery = Device<IPeripheral & AbstractEnergyMethods>;

function find<T>(type: string): T {
    let [device] = peripheral.find('turtle_equipment', (d) => d.types.includes(type));
    test.assert(device !== undefined, `an equipped ${type}`);
    return device as unknown as T;
}

/** Every item in the box, as "slot: count". */
function contents(box: Box): string {
    return [...box.list()].map(([slot, item]) => `${slot}: ${item.count}`).join(', ');
}

// holds: the box items, the tank and the lava bucket fluids, the battery energy, dirt nothing.
let holds = (item: ItemDetail | null) => item?.holds === undefined ? '-'
    : Object.entries(item.holds).filter(([, has]) => has).map(([what]) => what).join('+');
test.eq('items - fluids fluids energy', [0, 1, 2, 3, 4].map((slot) => holds(turtle.getItemDetail(slot))).join(' '), 'holds');

turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the box');
turtle.select(2);
test.eq(true, turtle.equipRight(), 'equip the tank');
test.eq('items', holds(turtle.getEquippedLeft()), 'the equipped box holds items');
test.eq('fluids', holds(turtle.getEquippedRight()), 'the equipped tank holds fluids');

let box = find<Box>('inventory');
test.eq(32, box.pullItemsFromTurtle(1), 'fill the box');

box.pullItems('left', 0, 5);
test.eq('0: 32', contents(box), 'pulling from its own side');
box.pullItems(box.id, 0, 5);
test.eq('0: 32', contents(box), 'pulling from its own id');
test.eq(5, box.pushItems('left', 0, 5, 1), 'pushing into another slot of itself');
test.eq('0: 27, 1: 5', contents(box));

let tank = find<Tank>('fluid_storage');
test.eq(1000, tank.drain(3), 'fill the tank');
tank.pushFluid('right');
tank.pullFluid(tank.id, 500);
test.eq('minecraft:lava 1000', [...tank.tanks().values()].map((t) => `${t.name} ${t.amount}`).join(', '), 'the tank into itself');

turtle.select(5);
test.eq(true, turtle.equipLeft(), 'unequip the box into slot 5');
turtle.select(4);
test.eq(true, turtle.equipLeft(), 'equip the battery');
let battery = find<Battery>('energy_storage');
// The turtle fills the battery to its fill ratio (#133).
for (let i = 0; i < 100 && battery.getEnergy() === 0; i++) await systemPromises.sleep(1);
let charge = battery.getEnergy();
test.assert(charge > 0, 'the turtle charged the battery');
battery.pushEnergy('left');
battery.pullEnergy(battery.id, 300);
test.eq(charge, battery.getEnergy(), 'the battery into itself');
test.eq(2000, turtle.getEnergy());
