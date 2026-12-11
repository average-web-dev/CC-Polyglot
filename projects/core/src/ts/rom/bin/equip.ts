// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip — put an item on a turtle or a pocket computer as its upgrade:
//
//   equip [slot] [left|right]     turtle: the item in <slot> (default: the selected one); the free side, or you are asked
//   equip [back]                  pocket computer: the first other upgrade in your inventory
//
// The upgrade that was there goes back into the inventory.

import { askSide, currentDevice, equipped, isSide, sidesWhere } from '/rom/lib/internal/equip';
import { defineCommand } from 'util';
import { actionFailed, fail, parseCount } from '/rom/lib/internal/program';

const sides = (partial: string) => ['left', 'right', 'back'].filter((side) => side.startsWith(partial));

export const command = defineCommand({
    name: 'equip',
    description: 'Put an item on a turtle (the item in the slot, default the selected one; on the free side, or you '
        + 'are asked) or a pocket computer (the first other upgrade in your inventory) as its upgrade. The upgrade that '
        + 'was there goes back into the inventory.',
    // Slot and side may come in either order.
    positionals: [
        { name: 'slot', description: 'Turtle: the slot, 1-16', complete: (partial: string) => sides(partial) },
        { name: 'side', placeholder: 'left | right | back', complete: (partial: string) => sides(partial) },
    ],
    examples: ['equip', 'equip 3 left', 'equip right'],
});

export function main(argv: string[]): void {
    let { slot: first, side: second } = command.parse(argv).positionals;
    let args = [first, second].filter((arg): arg is string => arg !== undefined);
    let slot: number | undefined;
    let side: string | undefined;
    for (let arg of args) {
        if (/^\d+$/.test(arg) && slot === undefined) slot = parseCount(arg);
        else if (isSide(arg) && side === undefined) side = arg;
        else return command.fail(`${arg}: Not a slot or side`);
    }
    if (slot === undefined && args.some((arg) => /^\d+$/.test(arg))) return command.fail('Slots start at 1');

    let device = currentDevice();
    if (device === undefined) return fail('equip', 'requires a turtle or a pocket computer');

    if (device.kind === 'pocket') {
        if (slot !== undefined) return fail('equip', 'a pocket computer takes no slot');
        if (side !== undefined && side !== 'back') return fail('equip', `${side}: A pocket computer only has a back`);
        try {
            device.pocket.equipBack();
        } catch (e) {
            return actionFailed('equip', e);
        }
        console.log('Equipped the back');
        return;
    }

    let turtle = device.turtle;
    if (side === 'back') return fail('equip', 'back: A turtle has a left and a right side');
    let selected = turtle.getSelectedSlot();
    let target = slot ?? selected;
    if (target > 16) return fail('equip', `${target}: No such slot`);
    if (turtle.getItemCount(target) === 0) return fail('equip', `slot ${target} is empty`);
    if (side === undefined) {
        let free = sidesWhere(turtle, false);
        side = free.length === 1 ? free[0] : askSide('Which side?');
        if (side === undefined) return command.fail('Which side? left or right');
    }
    let at = side as 'left' | 'right';
    turtle.select(target);
    try {
        if (at === 'left') turtle.equipLeft();
        else turtle.equipRight();
    } catch (e) {
        return actionFailed('equip', e);
    } finally {
        turtle.select(selected);
    }
    console.log(`Equipped ${equipped(turtle, at)?.displayName ?? 'the item'} on the ${at}`);
}
