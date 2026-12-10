// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A shulker box equipped on a turtle (#86): the turtle_storage peripheral moves items between the box and the turtle,
// and the box keeps its contents when it is unequipped and equipped again.
// Slots at the start: 1 a white shulker box, 2 32 dirt, 3 an (undyed) shulker box.
import peripheral from 'peripheral';
import turtle from 'turtle';

turtle.select(1);
test.eq(true, turtle.equipLeft().success, 'equip the white shulker box');
test.eq('minecraft:white_shulker_box', turtle.getEquippedLeft()?.name);

let [box] = peripheral.find('turtle_storage');
test.assert(box !== undefined, 'a turtle_storage device');
test.eq('turtle_storage', box.types[0]);
test.eq(27, box.size());
test.eq(0, Object.keys(box.list()).length, 'empty at first');

test.eq(32, box.pullItems(2), 'pull the dirt from slot 2');
test.eq(0, turtle.getItemCount(2));
test.eq('minecraft:dirt', box.list()[1]?.name);
test.eq(32, box.getItemDetail(1)?.count);
test.eq(null, box.getItemDetail(2), 'slot 2 of the box is empty');

test.eq(0, box.pullItems(3), 'a shulker box does not go into a shulker box');
test.eq(1, turtle.getItemCount(3));

turtle.select(2);
test.eq(0, box.pullItems(), 'nothing in the selected slot');

test.eq(10, box.pushItems(1, 10, 5), 'push 10 dirt into slot 5');
test.eq(10, turtle.getItemCount(5));
test.eq(22, box.getItemDetail(1)?.count);

let error: unknown = null;
try {
    box.pushItems(28);
} catch (e) {
    error = e;
}
test.assert(error instanceof Error && /out of range/.test(error.message), `slot 28 is out of range (got ${error})`);

// Unequip into the empty slot 4: the box keeps its 22 dirt, and has them again once equipped.
turtle.select(4);
test.eq(true, turtle.equipLeft().success, 'unequip');
test.eq(null, turtle.getEquippedLeft());
test.eq('minecraft:white_shulker_box', turtle.getItemDetail(4)?.name);

test.eq(true, turtle.equipLeft().success, 'equip again');
let [again] = peripheral.find('turtle_storage');
test.assert(again !== undefined, 'a turtle_storage device again');
test.eq(22, again.getItemDetail(1)?.count, 'the contents came back');

// Without a limit, a push moves what the slot holds (NeoForge's item handler would hand out a whole stack).
test.eq(22, again.pushItems(1, undefined, 6), 'push the rest into slot 6');
test.eq(22, turtle.getItemCount(6));
test.eq(null, again.getItemDetail(1), 'the box is empty');

export {};
