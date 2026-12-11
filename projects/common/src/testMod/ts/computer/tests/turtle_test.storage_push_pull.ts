// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A shulker box equipped on a turtle (#86): its turtle_equipment device (an inventory) moves items between the box and the turtle,
// and the box keeps its contents when it is unequipped and equipped again.
// Slots at the start: 1 a white shulker box, 2 32 dirt, 3 an (undyed) shulker box.
import peripheral from 'peripheral';
import turtle from 'turtle';

turtle.select(1);
test.eq(true, turtle.equipLeft(), 'equip the white shulker box');
test.eq('minecraft:white_shulker_box', turtle.getEquippedLeft()?.name);

type Box = Device<IPeripheral & AbstractInventoryMethods & EquipmentInventoryExtras>;

/** The equipped box's device. */
function findBox(): Box | undefined {
    let [device] = peripheral.find('turtle_equipment', (d) => d.types.includes('inventory'));
    return device as Box | undefined;
}

let box = findBox()!;
test.assert(box !== undefined, 'a turtle_equipment device with an inventory');
// The device's type is the placed block's (every colour of box is a minecraft:shulker_box), and its id is named after it;
// the carrier and what the item holds are further types.
test.eq('minecraft:shulker_box', box.types[0]);
test.assert(box.types.includes('turtle_equipment'), `types: ${box.types.join(', ')}`);
test.assert(box.id.startsWith('minecraft:shulker_box_'), `id: ${box.id}`);
test.eq(27, box.size());
test.eq(0, box.list().size, 'empty at first');

test.eq(32, box.pullItemsFromTurtle(2), 'pull the dirt from slot 2');
test.eq(0, turtle.getItemCount(2));
test.eq('minecraft:dirt', box.list().get(1)?.name);
test.eq(32, box.getItemDetail(1)?.count);
test.eq(null, box.getItemDetail(2), 'slot 2 of the box is empty');

test.eq(0, box.pullItemsFromTurtle(3), 'a shulker box does not go into a shulker box');
test.eq(1, turtle.getItemCount(3));

turtle.select(2);
test.eq(0, box.pullItemsFromTurtle(), 'nothing in the selected slot');

test.eq(10, box.pushItemsToTurtle(1, 10, 5), 'push 10 dirt into slot 5');
test.eq(10, turtle.getItemCount(5));
test.eq(22, box.getItemDetail(1)?.count);

let error: unknown = null;
try {
    box.pushItemsToTurtle(28);
} catch (e) {
    error = e;
}
test.assert(error instanceof Error && /out of range/.test(error.message), `slot 28 is out of range (got ${error})`);

// Unequip into the empty slot 4: the box keeps its 22 dirt, and has them again once equipped.
turtle.select(4);
test.eq(true, turtle.equipLeft(), 'unequip');
test.eq(null, turtle.getEquippedLeft());
test.eq('minecraft:white_shulker_box', turtle.getItemDetail(4)?.name);

test.eq(true, turtle.equipLeft(), 'equip again');
let again = findBox()!;
test.assert(again !== undefined, 'a turtle_equipment device again');
test.eq(22, again.getItemDetail(1)?.count, 'the contents came back');

// Without a limit, a push moves what the slot holds (NeoForge's item handler would hand out a whole stack).
test.eq(22, again.pushItemsToTurtle(1, undefined, 6), 'push the rest into slot 6');
test.eq(22, turtle.getItemCount(6));
test.eq(null, again.getItemDetail(1), 'the box is empty');

export {};
