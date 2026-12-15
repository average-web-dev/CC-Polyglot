// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// unequip — empty a turtle's hand, take a module out of a turtle, or an upgrade off a pocket computer, back into the
// inventory:
//
//   unequip left|right            turtle: what that hand holds
//   unequip <device | slot>       turtle: the module of that device name or module slot
//   unequip [top|bottom]          pocket computer: that slot, else the top one if it has an upgrade, else the bottom

import { currentDevice } from '/rom/lib/internal/equip';
import { defineCommand } from 'util';
import { actionFailed, fail } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'unequip',
    description: 'Empty a turtle\'s left or right hand, take a module out of a turtle (by its device name or module '
        + 'slot) or the upgrade off a pocket computer (the given slot, else the top one if it has an upgrade, else the '
        + 'bottom); it goes back into the inventory.',
    positionals: [{ name: 'device', placeholder: 'left | right | device | slot | top | bottom', complete: 'device' }],
    examples: ['unequip left', 'unequip modem_0', 'unequip 1', 'unequip bottom'],
});

export function main(argv: string[]): void {
    let which: string | undefined = command.parse(argv).positionals.device;

    let device = currentDevice();
    if (device === undefined) return fail('unequip', 'requires a turtle or a pocket computer');

    if (device.kind === 'pocket') {
        if (which !== undefined && which !== 'top' && which !== 'bottom') {
            return fail('unequip', `${which}: A pocket computer has a top and a bottom slot`);
        }
        let unequipped: 'top' | 'bottom' | undefined;
        try {
            for (let at of which === undefined ? (['top', 'bottom'] as const) : [which as 'top' | 'bottom']) {
                if (device.pocket.unequip(at)) {
                    unequipped = at;
                    break;
                }
            }
        } catch (e) {
            return actionFailed('unequip', e);
        }
        if (unequipped === undefined) return fail('unequip', 'Nothing to unequip');
        console.log(`Unequipped the ${unequipped}`);
        return;
    }

    let turtle = device.turtle;
    if (which === 'left' || which === 'right') {
        let held = turtle.getHand(which);
        try {
            if (!turtle.unequip(which)) return fail('unequip', `The ${which} hand is empty`);
        } catch (e) {
            return actionFailed('unequip', e);
        }
        if (held !== null) console.log(`Took ${held.displayName} out of the ${which} hand`);
        return;
    }

    let modules = turtle.getModules();
    if (which === undefined) {
        if (modules.length === 0) return fail('unequip', 'Nothing to unequip');
        return command.fail(`Which module? ${modules.map((m) => m.name ?? m.slot).join(', ')}`);
    }
    let slot = /^\d+$/.test(which) ? Number(which) : undefined;
    let module = modules.find((m) => slot === undefined ? m.name === which : m.slot === slot);
    if (module === undefined) return fail('unequip', `${which}: No such module`);
    try {
        turtle.unequipModule(module.slot);
    } catch (e) {
        return actionFailed('unequip', e);
    }
    console.log(`Took out ${module.item.displayName}${module.name === null ? '' : ` (${module.name})`}`);
}
