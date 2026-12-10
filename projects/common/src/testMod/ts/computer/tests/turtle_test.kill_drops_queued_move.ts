// SPDX-FileCopyrightText: 2026 average-web-dev
//
// SPDX-License-Identifier: MPL-2.0

// A child process moves once, then queues a second move behind the first move's animation and is killed with SIGKILL:
// the queued move is dropped with it, so the turtle ends one block forward.
import fs from 'fs';
import { spawn } from 'child_process';
import systemPromises from 'system/promises';

// Test computers share id 0 and with it their files: a name no other test uses.
fs.writeFileSync('/kill_mover.js', [
    "const turtle = require('turtle/promises');",
    "turtle.forward().then((first) => {",
    "    if (!first.success) process.exit(3);",
    "    turtle.forward().then(() => process.exit(4));",
    "    console.log('queued');",
    "});",
].join('\n'));
let child = spawn('/kill_mover.js', [], { stdio: 'pipe' });
let exited = new Promise<string | null>((resolve) => child.on('exit', (_code: number | null, signal: string | null) => resolve(signal)));
let out = '';
child.stdout!.on('data', (data: string) => { out += data; });
for (let ticks = 0; ticks < 200 && !out.includes('queued'); ticks++) await systemPromises.sleep(1);
test.eq('queued\n', out, 'The first move ran and the second is queued');
child.kill('SIGKILL');
test.eq('SIGKILL', await exited, 'the program ended by the signal');

// Longer than the first move's animation: a queued move left behind would have run by now.
await systemPromises.sleep(20);

export {};
