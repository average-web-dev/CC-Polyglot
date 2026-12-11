// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// moveItems moves items between the slots of one inventory, the same for a placed chest and an equipped shulker box.
// The chest in front holds 20 dirt in slot 0, 60 dirt in slot 2 and 5 cobblestone in slot 3; the turtle holds a
// shulker box in slot 0 and the same items in slots 1 to 3.
import peripheral from 'peripheral';
import turtle from 'turtle';

type Inventory = Device<IPeripheral & AbstractInventoryMethods>;

function failure(call: () => unknown): string {
    try {
        call();
        return 'ok';
    } catch (e) {
        return (e as Error).message;
    }
}

function steps(inventory: Inventory): string {
    let list = () => [...inventory.list()].map(([slot, item]) => `${slot}:${item.name}:${item.count}`).join(' ');
    return [
        `to a slot ${inventory.moveItems(0, 5, 1)}`,
        `list ${list()}`,
        // Onto the dirt in slots 0 and 1, not into the empty slot 4.
        `onto stacks ${inventory.moveItems(2)}`,
        `list ${list()}`,
        // No cobblestone elsewhere: into the first empty slot.
        `empty ${inventory.moveItems(3)}`,
        `list ${list()}`,
        `same slot ${inventory.moveItems(2, undefined, 2)}`,
        `no limit ${inventory.moveItems(2, 0)}`,
        `from empty ${inventory.moveItems(4)}`,
        `taken slot ${inventory.moveItems(2, undefined, 0)}`,
        `range ${failure(() => inventory.moveItems(27))}`,
    ].join('\n');
}

let [chest] = peripheral.find('minecraft:chest') as unknown as Inventory[];

turtle.select(0);
test.eq(true, turtle.equipLeft(), 'equip the shulker box');
type Box = Device<IPeripheral & AbstractInventoryMethods & EquipmentInventoryExtras>;
let [box] = peripheral.find('turtle_equipment') as unknown as Box[];
for (let slot = 1; slot <= 3; slot++) box.pullItemsFromTurtle(slot, undefined, slot === 1 ? 0 : slot);

let expected = [
    'to a slot 5',
    'list 0:minecraft:dirt:15 1:minecraft:dirt:5 2:minecraft:dirt:60 3:minecraft:cobblestone:5',
    'onto stacks 60',
    'list 0:minecraft:dirt:64 1:minecraft:dirt:16 3:minecraft:cobblestone:5',
    'empty 5',
    'list 0:minecraft:dirt:64 1:minecraft:dirt:16 2:minecraft:cobblestone:5',
    'same slot 0',
    'no limit 0',
    'from empty 0',
    'taken slot 0',
];
let chestSteps = steps(chest);
test.eq(expected.join('\n'), chestSteps.split('\n').slice(0, expected.length).join('\n'), 'the chest');
test.eq(chestSteps, steps(box), 'the equipped box as the chest');

turtle.select(4);
test.eq(true, turtle.equipLeft(), 'unequip the box into slot 4');
