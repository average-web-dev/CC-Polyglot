// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A shulker box module of a turtle (#86, #97): its turtle_module device (an inventory) moves items between the box and
// the turtle, and the box keeps its contents when it is taken out and plugged in again.
// Slots at the start: 0 a white shulker box, 1 32 dirt, 2 an (undyed) shulker box.
import peripheral from 'peripheral';
import turtle from 'turtle';

turtle.select(0);
let name = turtle.equipModule();
test.eq('minecraft:white_shulker_box', turtle.getModules()[0]?.item.name);

type Box = Device<IPeripheral & AbstractInventoryMethods & EquipmentInventoryExtras>;

/** The box module's device. */
function findBox(): Box | undefined {
    let [device] = peripheral.find('turtle_module', (d) => d.types.includes('inventory'));
    return device as Box | undefined;
}

let box = findBox()!;
test.assert(box !== undefined, 'a turtle_module device with an inventory');
// The device's type is the placed block's (every colour of box is a minecraft:shulker_box), and its id is named after it;
// the carrier and what the item holds are further types.
test.eq('minecraft:shulker_box', box.types[0]);
test.assert(box.types.includes('turtle_module'), `types: ${box.types.join(', ')}`);
test.assert(box.id.startsWith('minecraft:shulker_box_'), `id: ${box.id}`);
test.eq(27, box.size());
test.eq(0, box.list().size, 'empty at first');

test.eq(32, box.pullItemsFromTurtle(1), 'pull the dirt from slot 1');
test.eq(0, turtle.getItemCount(1));
test.eq('minecraft:dirt', box.list().get(0)?.name);
test.eq(32, box.getItemDetail(0)?.count);
test.eq(null, box.getItemDetail(1), 'slot 1 of the box is empty');

test.eq(0, box.pullItemsFromTurtle(2), 'a shulker box does not go into a shulker box');
test.eq(1, turtle.getItemCount(2));

turtle.select(1);
test.eq(0, box.pullItemsFromTurtle(), 'nothing in the selected slot');

test.eq(10, box.pushItemsToTurtle(0, 10, 4), 'push 10 dirt into slot 4');
test.eq(10, turtle.getItemCount(4));
test.eq(22, box.getItemDetail(0)?.count);

let error: unknown = null;
try {
    box.pushItemsToTurtle(27);
} catch (e) {
    error = e;
}
test.assert(error instanceof Error && /out of range/.test(error.message), `slot 27 is out of range (got ${error})`);

// Taken out into the empty slot 3: the box keeps its 22 dirt, and has them again once plugged in.
turtle.select(3);
test.eq(true, turtle.unequipModule(name), 'take it out');
test.eq(false, turtle.unequipModule(name), 'nothing left to take out');
test.eq(0, turtle.getModules().length);
test.eq('minecraft:white_shulker_box', turtle.getItemDetail(3)?.name);

turtle.equipModule();
let again = findBox()!;
test.assert(again !== undefined, 'a turtle_module device again');
test.eq(22, again.getItemDetail(0)?.count, 'the contents came back');

// Without a limit, a push moves what the slot holds (NeoForge's item handler would hand out a whole stack).
test.eq(22, again.pushItemsToTurtle(0, undefined, 5), 'push the rest into slot 5');
test.eq(22, turtle.getItemCount(5));
test.eq(null, again.getItemDetail(0), 'the box is empty');

export {};
