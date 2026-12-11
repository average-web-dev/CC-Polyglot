// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// unequip — take the upgrade off a turtle or a pocket computer; it goes back into the inventory.
//
//   unequip [left|right]     turtle: the side that has an upgrade (when both do, you are asked); needs a free slot
//   unequip [back]           pocket computer

import { askSide, currentDevice, equipped, isSide, sidesWhere } from '/rom/lib/internal/equip';
import { defineCommand } from 'util';
import { actionFailed, fail } from '/rom/lib/internal/program';
import { emptySlot } from '/rom/lib/internal/turtle_work';

export const command = defineCommand({
    name: 'unequip',
    description: 'Take the upgrade off a turtle (the side that has one; when both do, you are asked; needs a free slot) '
        + 'or a pocket computer; it goes back into the inventory.',
    positionals: [{ name: 'side', choices: ['left', 'right', 'back'] }],
    examples: ['unequip', 'unequip left'],
});

export function main(argv: string[]): void {
    let side: string | undefined = command.parse(argv).positionals.side;

    let device = currentDevice();
    if (device === undefined) return fail('unequip', 'requires a turtle or a pocket computer');

    if (device.kind === 'pocket') {
        if (side !== undefined && side !== 'back') return fail('unequip', `${side}: A pocket computer only has a back`);
        let unequipped: boolean;
        try {
            unequipped = device.pocket.unequipBack();
        } catch (e) {
            return actionFailed('unequip', e);
        }
        if (!unequipped) return fail('unequip', 'Nothing to unequip');
        console.log('Unequipped the back');
        return;
    }

    let turtle = device.turtle;
    if (side === 'back') return fail('unequip', 'back: A turtle has a left and a right side');
    if (side === undefined) {
        let used = sidesWhere(turtle, true);
        if (used.length === 0) return fail('unequip', 'Nothing to unequip');
        side = used.length === 1 ? used[0] : askSide('Which side?');
        if (side === undefined) return command.fail('Which side? left or right');
    }
    let at = side as 'left' | 'right';
    let previous = equipped(turtle, at);
    if (previous === null) return fail('unequip', `Nothing to unequip on the ${at}`);

    // Equipping from an empty slot takes the upgrade off and puts it into the inventory.
    let free = emptySlot(turtle);
    if (free === -1) return fail('unequip', 'no free slot in the inventory');
    let selected = turtle.getSelectedSlot();
    turtle.select(free);
    try {
        if (at === 'left') turtle.equipLeft();
        else turtle.equipRight();
    } catch (e) {
        return actionFailed('unequip', e);
    } finally {
        turtle.select(selected);
    }
    console.log(`Unequipped ${previous.displayName} from the ${at}`);
}
