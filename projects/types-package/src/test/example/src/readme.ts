// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// The examples of the package's README.md, so they stay correct.
import fs from 'fs';
import { readFile } from 'fs/promises';
import turtle from 'turtle';
import system from 'system';

export async function main(args: string[]): Promise<void> {
    let text = fs.readFileSync('/etc/hostname', 'utf8');
    turtle.forward();
    system.on('redstone', () => console.log('changed'));
    let data = await fetch('https://example.com').then((r) => r.text());
    console.log(args, text, data, await readFile('/x'));
}

export function optionalTurtle(): void {
    let turtle: typeof import('turtle') | undefined;
    try {
        turtle = require('turtle');
    } catch {
        turtle = undefined;
    }
    turtle?.forward();
}
