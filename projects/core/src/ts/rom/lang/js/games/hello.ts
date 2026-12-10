// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/lang/js/games/hello.ts — greets the world (or whoever is named), in colour on a colour terminal.
//
//   hello [name…]

import system from 'system';
import { CSI } from '/rom/lang/js/lib/tty';
import { ColorIndex } from '/rom/lang/js/lib/term';
import { defineCommand } from 'util';

const RAINBOW = [
    ColorIndex.RED, ColorIndex.BROWN, ColorIndex.GREEN, ColorIndex.CYAN, ColorIndex.BLUE, ColorIndex.PURPLE,
];

export const command = defineCommand({
    name: 'hello',
    description: 'Greets the world, or the named people.',
    positionals: [{ name: 'name', variadic: true, complete: () => [] }],
    examples: ['hello', 'hello Steve'],
});

export function main(argv: string[]): void {
    let args: string[] = command.parse(argv).positionals.name;
    let text = `Hello, ${args.length > 0 ? args.join(' ') : 'world'}!`;
    let out = [...text].map((ch, i) => `${CSI.color(RAINBOW[i % RAINBOW.length])}${ch}`).join('') + CSI.reset;
    console.log(out);
    let label = system.getComputerLabel();
    console.log(`This is computer #${system.getComputerID()}${label != null ? ` (${label})` : ''}.`);
}
