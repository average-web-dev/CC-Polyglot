// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// /rom/games/hello.ts — greets the world (or whoever is named), in colour on a colour terminal.
//
//   hello [name…]

import system from 'system';

/** ANSI colours 1-6 (red, green, brown, blue, purple, cyan); a terminal without colour ignores them. */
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
    let out = [...text].map((ch, i) => `\x1b[${30 + RAINBOW[i % RAINBOW.length]}m${ch}`).join('') + '\x1b[0m';
    console.log(out);
    let label = system.getComputerLabel();
    console.log(`This is computer #${system.getComputerID()}${label != null ? ` (${label})` : ''}.`);
}
