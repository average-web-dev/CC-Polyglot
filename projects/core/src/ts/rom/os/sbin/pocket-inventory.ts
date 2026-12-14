// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// pocket-inventory — the program of the service `pocket-inventory` (unit /rom/services/pocket-inventory.json, pocket
// computers only, enabled): while a shulker box is equipped, it holds the action key "Pocket Action 1" as a fallback
// ("Open inventory") and opens the box when the player presses it. A program registering that key takes it over
// meanwhile (pocket.registerAction); the service has it again once the program gives it up.

import peripheral from 'peripheral';
import pocket from 'pocket';
import system from 'system';
import { defineCommand } from 'util';
import { keepAlive } from '/rom/lib/internal/program';

export const command = defineCommand({
    name: 'pocket-inventory',
    description: 'The program of the service pocket-inventory: open an equipped shulker box with the action key '
        + '"Pocket Action 1". It runs on pocket computers as the service pocket-inventory.',
});

/** The action key the service offers. */
const ACTION = 1;
const LABEL = 'Open inventory';
/** The type every equipped shulker box has, whatever its colour. */
const SHULKER_BOX = 'minecraft:shulker_box';

function box(): PocketEquipmentDevice | undefined {
    let [device] = peripheral.find('pocket_equipment', (d) => d.types.includes(SHULKER_BOX));
    return device;
}

let registered = false;

/** Hold the key while a box is equipped, give it up when none is. */
function update(): void {
    let equipped = box() !== undefined;
    if (equipped === registered) return;
    if (equipped) pocket.registerAction(ACTION, LABEL, { fallback: true });
    else pocket.unregisterAction(ACTION);
    registered = equipped;
}

function open(): void {
    let holder = pocket.getActions().find((a) => a.action === ACTION && a.active);
    if (holder?.pid !== process.pid) return;
    try {
        box()?.openInventory!();
    } catch (error: any) {
        console.error(`pocket-inventory: ${error?.message ?? error}`);
    }
}

export function main(argv: string[]): void {
    command.parse(argv);
    keepAlive();
    update();
    peripheral.on('attach', update);
    peripheral.on('detach', update);
    system.on('pocket_action', (action) => {
        if (action === ACTION) open();
    });
}
