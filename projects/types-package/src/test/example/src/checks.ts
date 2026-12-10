// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// Mistakes the types must catch: each line below fails to compile, or tsc reports the unused directive.
import fs from 'fs';
import turtle from 'turtle';
import system from 'system';

// @ts-expect-error fs.readFileSync takes a path
fs.readFileSync(42);
// @ts-expect-error a slot is a number
turtle.select('one');
// @ts-expect-error the event's arguments are typed from EventMap
let timerId: EventMap['timer'][0] = 'one';
// @ts-expect-error reboot takes no arguments
system.reboot(true);
// @ts-expect-error no Node Buffer
let buffer: Buffer | undefined;
// @ts-expect-error no DOM
document.title = 'x';
// @ts-expect-error no global sleep (use system.sleep)
sleep(1);
// @ts-expect-error unknown module
import('no-such-module');

export { buffer, timerId };
