// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// equip — plug an item into a turtle or a pocket computer as a module:
//
//   equip [module] [slot]         turtle: the item in <slot> (default: the selected one) into the first free module slot
//                                 pocket computer: the first module in your inventory into module slot <slot> (default:
//                                 the first free one)

import { currentDevice } from '/rom/lib/internal/equip';
import { defineCommand } from 'util';
import { actionFailed, fail } from '/rom/lib/internal/program';
import { SLOTS } from '/rom/lib/internal/turtle_work';

const PLACES = ['module'];
// Places other carriers have: named, so the message says what this one takes.
const OTHER_PLACES = ['top', 'bottom', 'left', 'right'];

export const command = defineCommand({
    name: 'equip',
    description: 'Plug an item in as a module: on a turtle the item in the slot (default the selected one), into the '
        + 'first free module slot; on a pocket computer the first module in your inventory (from the selected slot '
        + 'on, then the offhand), into the given module slot or the first free one. A module already in that slot '
        + 'goes back into the inventory.',
    // Place and slot may come in either order.
    positionals: [
        { name: 'place', placeholder: 'module', complete: (partial: string) => PLACES.filter((p) => p.startsWith(partial)) },
        { name: 'slot', description: 'Turtle: the inventory slot, 0-15; pocket computer: the module slot' },
    ],
    examples: ['equip', 'equip module 3', 'equip module 1'],
});

export function main(argv: string[]): void {
    let { place: first, slot: second } = command.parse(argv).positionals;
    let slot: number | undefined;
    let place: string | undefined;
    for (let arg of [first, second]) {
        if (arg === undefined) continue;
        if (/^\d+$/.test(arg) && slot === undefined) slot = Number(arg);
        else if ((PLACES.includes(arg) || OTHER_PLACES.includes(arg)) && place === undefined) place = arg;
        else return command.fail(`${arg}: Not a slot or module`);
    }

    let device = currentDevice();
    if (device === undefined) return fail('equip', 'requires a turtle or a pocket computer');

    if (place !== undefined && place !== 'module') {
        return fail('equip', `${place}: A ${device.kind === 'pocket' ? 'pocket computer' : 'turtle'} takes modules`);
    }

    if (device.kind === 'pocket') {
        let pocket = device.pocket;
        let name: string | null;
        try {
            name = pocket.equipModule(slot);
        } catch (e) {
            return actionFailed('equip', e);
        }
        let module = pocket.getModules().find((m) => slot === undefined ? m.name === name : m.slot === slot);
        let what = module === undefined ? 'a module' : module.item.displayName;
        console.log(`Plugged in ${what}${name === null ? '' : ` as ${name}`}${module === undefined ? '' : ` (module slot ${module.slot})`}`);
        return;
    }

    let turtle = device.turtle;
    let selected = turtle.getSelectedSlot();
    let target = slot ?? selected;
    if (target >= SLOTS) return fail('equip', `${target}: No such slot`);
    let item = turtle.getItemDetail(target);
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
