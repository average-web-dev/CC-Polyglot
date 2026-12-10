// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A one-shot turtle program: a typed command line, the turtle and the devices around it.
import turtle from 'turtle';
import peripheral from 'peripheral';
import { defineCommand } from 'util';

export const command = defineCommand({
    name: 'tunnel',
    description: 'Dig a tunnel.',
    options: { torches: { short: 't', description: 'Place torches' } },
    positionals: [{ name: 'length', required: true, type: 'integer', min: 1 }],
});

export function main(argv: string[]): void {
    let args = command.parse(argv);
    let length: number = args.positionals.length;
    for (let i = 0; i < length; i++) {
        if (!turtle.dig()) console.log('nothing to dig');
        try {
            turtle.forward();
        } catch (e) {
            // A failed action throws (D9), with a code such as ERR_TURTLE_OBSTRUCTED.
            console.error((e as { code?: string }).code);
            return;
        }
    }
    if (args.get('torches')) turtle.select(16);

    let chests = peripheral.find('inventory');
    for (let chest of chests) console.log(chest.id, chest.size());
    let monitor = peripheral.wrap('/dev/monitor0');
    monitor?.setTextScale(2);
}
