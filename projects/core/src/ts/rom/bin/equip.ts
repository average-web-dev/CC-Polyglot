// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip — give a turtle's hand an item, plug an item into a turtle as a module, or put one on a pocket computer as its
// upgrade:
//
//   equip left|right [slot]       turtle: the stack in <slot> (default: the selected one) into that hand; what the hand
//                                 held goes into the slot
//   equip [module] [slot]         turtle: the item in <slot> (default: the selected one) into the first free module slot
//   equip [top|bottom]            pocket computer: the first other upgrade in your inventory (default: top)

import { currentDevice } from '/rom/lib/internal/equip';
import { defineCommand } from 'util';
import { actionFailed, fail } from '/rom/lib/internal/program';
import { SLOTS } from '/rom/lib/internal/turtle_work';

const PLACES = ['left', 'right', 'module', 'top', 'bottom'];

export const command = defineCommand({
    name: 'equip',
    description: 'Give a turtle\'s left or right hand the stack in a slot (default the selected one), plug an item '
        + 'into a turtle as a module (into the first free module slot) or put one on a pocket computer (the first other '
        + 'upgrade in your inventory, in its top slot or the bottom one). What was there goes back into the inventory.',
    // Place and slot may come in either order.
    positionals: [
        { name: 'place', placeholder: 'left | right | module | top | bottom', complete: (partial: string) => PLACES.filter((p) => p.startsWith(partial)) },
        { name: 'slot', description: 'Turtle: the inventory slot, 0-15' },
    ],
    examples: ['equip right 0', 'equip', 'equip module 3', 'equip bottom'],
});

export function main(argv: string[]): void {
    let { place: first, slot: second } = command.parse(argv).positionals;
    let slot: number | undefined;
    let place: string | undefined;
    for (let arg of [first, second]) {
        if (arg === undefined) continue;
        if (/^\d+$/.test(arg) && slot === undefined) slot = Number(arg);
        else if (PLACES.includes(arg) && place === undefined) place = arg;
        else return command.fail(`${arg}: Not a slot, left, right, module, top or bottom`);
    }

    let device = currentDevice();
    if (device === undefined) return fail('equip', 'requires a turtle or a pocket computer');

    if (device.kind === 'pocket') {
        if (slot !== undefined) return fail('equip', 'a pocket computer takes no slot');
        if (place !== undefined && place !== 'top' && place !== 'bottom') return fail('equip', 'A pocket computer has a top and a bottom slot');
        let at = (place ?? 'top') as 'top' | 'bottom';
        try {
            device.pocket.equip(at);
        } catch (e) {
            return actionFailed('equip', e);
        }
        console.log(`Equipped the ${at}`);
        return;
    }

    let turtle = device.turtle;
    if (place === 'top' || place === 'bottom') return fail('equip', `${place}: A turtle takes modules or items in its hands`);
    let selected = turtle.getSelectedSlot();
    let target = slot ?? selected;
    if (target >= SLOTS) return fail('equip', `${target}: No such slot`);
    let item = turtle.getItemDetail(target);

    if (place === 'left' || place === 'right') {
        let held = turtle.getHand(place);
        if (item === null && held === null) return fail('equip', `slot ${target} and the ${place} hand are empty`);
        try {
            turtle.equip(place, target);
        } catch (e) {
            return actionFailed('equip', e);
        }
        if (item !== null) console.log(`The ${place} hand holds ${describe(item)}`);
        if (held !== null) console.log(`${describe(held)} went into slot ${target}`);
        return;
    }

    if (item === null) return fail('equip', `slot ${target} is empty`);
    turtle.select(target);
    let name: string;
    try {
        name = turtle.equipModule();
    } catch (e) {
        return actionFailed('equip', e);
    } finally {
        turtle.select(selected);
    }
    let module = turtle.getModules().find((m) => m.name === name);
    console.log(`Plugged in ${item.displayName} as ${name}${module === undefined ? '' : ` (module slot ${module.slot})`}`);
}

function describe(item: ItemDetail): string {
    return item.count > 1 ? `${item.count} × ${item.displayName}` : item.displayName;
}
