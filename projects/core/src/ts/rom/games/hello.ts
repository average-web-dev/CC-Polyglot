// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/games/hello.ts — greets the world (or whoever is named), in colour on a colour terminal.
//
//   hello [name…]

import system from 'system';
import { CSI } from '/rom/lib/tty';

/** Terminal colours 1-6 (red, brown, green, cyan, blue, purple). */
const RAINBOW = [1, 3, 2, 6, 4, 5];

export function main(args: string[]): void {
    if (args[0] === '--help' || args[0] === '-h') {
        console.log('Usage: hello [name…]\nGreets the world, or the named people.');
        return;
    }
    if (args[0] !== undefined && args[0].startsWith('-')) {
        console.error(`hello: unknown option '${args[0]}'`);
        console.error('Usage: hello [name…]');
        process.exitCode = 2;
        return;
    }
    let text = `Hello, ${args.length > 0 ? args.join(' ') : 'world'}!`;
    let out = [...text].map((ch, i) => `${CSI.color(RAINBOW[i % RAINBOW.length])}${ch}`).join('') + CSI.reset;
    console.log(out);
    let label = system.getComputerLabel();
    console.log(`This is computer #${system.getComputerID()}${label != null ? ` (${label})` : ''}.`);
}
