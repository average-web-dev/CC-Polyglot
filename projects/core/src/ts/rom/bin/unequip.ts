// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// unequip — empty a turtle's hand, or take a module out of a turtle or a pocket computer, back into the inventory:
//
//   unequip left|right            turtle: what that hand holds
//   unequip <device | slot>       the module of that device name or module slot

import { currentDevice } from '/rom/lib/internal/equip';
import { defineCommand } from 'util';
import { actionFailed, fail } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'unequip',
    description: 'Empty a turtle\'s left or right hand, or take a module out of a turtle or a pocket computer (by its '
        + 'device name or module slot); it goes back into the inventory.',
    positionals: [{ name: 'device', placeholder: 'left | right | device | slot', complete: 'device' }],
    examples: ['unequip left', 'unequip modem_0', 'unequip 1'],
});

export function main(argv: string[]): void {
    let which: string | undefined = command.parse(argv).positionals.device;

    let device = currentDevice();
    if (device === undefined) return fail('unequip', 'requires a turtle or a pocket computer');

    if (device.kind === 'turtle' && (which === 'left' || which === 'right')) {
        let turtle = device.turtle;
        let held = turtle.getHand(which);
        try {
            if (!turtle.unequip(which)) return fail('unequip', `The ${which} hand is empty`);
        } catch (e) {
            return actionFailed('unequip', e);
        }
        if (held !== null) console.log(`Took ${held.displayName} out of the ${which} hand`);
        return;
    }

    let carrier = device.kind === 'pocket' ? device.pocket : device.turtle;
    let modules = carrier.getModules();
    if (which === undefined) {
        if (modules.length === 0) return fail('unequip', 'Nothing to unequip');
        return command.fail(`Which module? ${modules.map((m) => m.name ?? m.slot).join(', ')}`);
    }
    let slot = /^\d+$/.test(which) ? Number(which) : undefined;
    let module = modules.find((m) => slot === undefined ? m.name === which : m.slot === slot);
    if (module === undefined) return fail('unequip', `${which}: No such module`);
    try {
        carrier.unequipModule(module.slot);
    } catch (e) {
        return actionFailed('unequip', e);
    }
    console.log(`Took out ${module.item.displayName}${module.name === null ? '' : ` (${module.name})`}`);
}
