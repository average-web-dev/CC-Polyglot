// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// unequip — take the upgrade off a turtle or a pocket computer; it goes back into the inventory.
//
//   unequip [left|right]     turtle: the side that has an upgrade (when both do, you are asked); needs a free slot
//   unequip [back]           pocket computer

import { askSide, currentDevice, equipped, isSide } from '/rom/lib/internal/equip';
import { fail, usageError, wantsHelp } from '/rom/lib/internal/program';
import { emptySlot } from '/rom/lib/internal/turtle_work';

const USAGE = 'Usage: unequip [left|right|back]';

export function main(args: string[]): void {
    if (wantsHelp(args, USAGE)) return;
    if (args.length > 1 || (args.length === 1 && !isSide(args[0]))) return usageError(USAGE);
    let side = args[0] as string | undefined;

    let device = currentDevice();
    if (device === undefined) return fail('unequip', 'requires a turtle or a pocket computer');

    if (device.kind === 'pocket') {
        if (side !== undefined && side !== 'back') return fail('unequip', `${side}: A pocket computer only has a back`);
        let result = device.pocket.unequipBack();
        if (!result.success) return fail('unequip', result.reason);
        console.log('Unequipped the back');
        return;
    }

    let turtle = device.turtle;
    if (side === 'back') return fail('unequip', 'back: A turtle has a left and a right side');
    if (side === undefined) {
        let used = (['left', 'right'] as const).filter((candidate) => equipped(turtle, candidate) !== null);
        if (used.length === 0) return fail('unequip', 'nothing to unequip');
        side = used.length === 1 ? used[0] : askSide('Which side?');
        if (side === undefined) return usageError(USAGE, 'Which side? left or right', 'unequip');
    }
    let at = side as 'left' | 'right';
    let previous = equipped(turtle, at);
    if (previous === null) return fail('unequip', `nothing on the ${at}`);

    // Equipping from an empty slot takes the upgrade off and puts it into the inventory.
    let free = emptySlot(turtle);
    if (free === 0) return fail('unequip', 'no free slot in the inventory');
    let selected = turtle.getSelectedSlot();
    turtle.select(free);
    let result = at === 'left' ? turtle.equipLeft() : turtle.equipRight();
    turtle.select(selected);
    if (!result.success) return fail('unequip', result.reason);
    console.log(`Unequipped ${previous.displayName} from the ${at}`);
}
