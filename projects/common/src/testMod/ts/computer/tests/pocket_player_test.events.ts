// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Player events (#104 P6): the test does things as the player and with the player, this program writes down what it
// gets, and the test's last action key press (2) asks it to compare. Action 1 tells the test it is listening.
import pocket from 'pocket';
import system from 'system';

let log: string[] = [];
let target = (t: PlayerTarget | null | undefined): string => {
    if (!t) return 'null';
    let length = Math.hypot(t.vector.x, t.vector.y, t.vector.z);
    let name = t.kind === 'block' ? `${t.block!.name} ${t.face}` : t.entity!.name;
    return `${t.kind} ${name} ${Math.abs(length - t.distance) < 1e-9 ? 'vector' : `vector ${length} != ${t.distance}`}`;
};

system.on('player_use', (hand, slot, item, sneaking, t) => log.push(`use ${hand} ${slot} ${item} ${sneaking} ${target(t)}`));
system.on('player_attack', (slot, item, sneaking, t) => log.push(`attack ${slot} ${item} ${sneaking} ${target(t)}`));
system.on('player_inventory', (slots) => log.push(`inventory ${slots.join(',')}`));
system.on('player_burning', (burning) => log.push(`burning ${burning}`));
system.on('player_effect', (name, change, amplifier) => log.push(`effect ${name} ${change} ${amplifier}`));
system.on('player_damage', (amount, source, attacker) => log.push(`damage ${amount} ${source} ${attacker}`));

let done = new Promise<void>((resolve) => system.on('pocket_action', (action) => {
    if (action === 2) resolve();
}));
pocket.registerAction(1, 'Ready');
pocket.registerAction(2, 'Done');
await done;

test.eq([
    'use main 1 null false block minecraft:lever up vector',
    'attack 1 null false null',
    'inventory 5',
    'inventory 6,7',
    'burning true',
    'burning false',
    'effect minecraft:speed added 0',
    'effect minecraft:speed removed 0',
    'damage 2 minecraft:generic null',
].join('\n'), log.join('\n'));

export {};
