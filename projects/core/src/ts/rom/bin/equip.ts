// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip — put an item on a turtle or a pocket computer as its upgrade:
//
//   equip [slot] [left|right]     turtle: the item in <slot> (default: the selected one); the free side, or you are asked
//   equip [back]                  pocket computer: the first other upgrade in your inventory
//
// The upgrade that was there goes back into the inventory.

import { askSide, currentDevice, equipped, isSide } from '/rom/lib/internal/equip';
import { fail, parseCount, usageError, wantsHelp } from '/rom/lib/internal/program';

const USAGE = 'Usage: equip [slot] [left|right|back]';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    let slot: number | undefined;
    let side: string | undefined;
    for (let arg of args) {
        if (/^\d+$/.test(arg) && slot === undefined) slot = parseCount(arg);
        else if (isSide(arg) && side === undefined) side = arg;
        else return usageError(USAGE, `${arg}: Not a slot or side`, 'equip');
    }
    if (slot === undefined && args.some((arg) => /^\d+$/.test(arg))) return usageError(USAGE, 'Slots start at 1', 'equip');

    let device = currentDevice();
    if (device === undefined) return fail('equip', 'requires a turtle or a pocket computer');

    if (device.kind === 'pocket') {
        if (slot !== undefined) return fail('equip', 'a pocket computer takes no slot');
        if (side !== undefined && side !== 'back') return fail('equip', `${side}: A pocket computer only has a back`);
        let result = device.pocket.equipBack();
        if (!result.success) return fail('equip', result.reason);
        console.log('Equipped the back');
        return;
    }

    let turtle = device.turtle;
    if (side === 'back') return fail('equip', 'back: A turtle has a left and a right side');
    if (side === undefined) {
        let free = (['left', 'right'] as const).filter((candidate) => equipped(turtle, candidate) === null);
        side = free.length === 1 ? free[0] : askSide('Which side?');
        if (side === undefined) return usageError(USAGE, 'Which side? left or right', 'equip');
    }
    let at = side as 'left' | 'right';
    let selected = turtle.getSelectedSlot();
    let target = slot ?? selected;
    if (target > 16) return fail('equip', `${target}: No such slot`);
    if (turtle.getItemCount(target) === 0) return fail('equip', `slot ${target} is empty`);
    turtle.select(target);
    let result = at === 'left' ? turtle.equipLeft() : turtle.equipRight();
    turtle.select(selected);
    if (!result.success) return fail('equip', result.reason);
    console.log(`Equipped ${equipped(turtle, at)?.displayName ?? 'the item'} on the ${at}`);
}
